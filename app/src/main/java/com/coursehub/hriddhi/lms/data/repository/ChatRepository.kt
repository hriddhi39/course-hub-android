package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.net.Uri
import com.coursehub.hriddhi.lms.core.database.*
import com.coursehub.hriddhi.lms.core.network.ConnectivityMonitor
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.sync.OfflineSyncWorker
import com.coursehub.hriddhi.lms.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

object ChatDeduplicator {
    fun mergeWithoutDuplicates(
        existing: List<CachedMessageEntity>,
        incoming: CachedMessageEntity
    ): List<CachedMessageEntity> {
        val filtered = existing.filterNot { item ->
            item.id == incoming.id || (
                (item.deliveryState == "SENDING" || item.deliveryState == "QUEUED") &&
                    item.senderId == incoming.senderId &&
                    item.body == incoming.body &&
                    item.conversationId == incoming.conversationId
            )
        }
        return (filtered + incoming).sortedBy { it.createdAt }
    }
}

@Singleton
class ChatRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
    private val api: CourseHubApi,
    private val chatDao: ChatDao,
    private val pendingActionDao: PendingActionDao,
    private val connectivity: ConnectivityMonitor,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var subscribedConversationId: String? = null
    private var adminInboxSubscribed = false

    fun observeConversations(): Flow<List<CachedConversationEntity>> = chatDao.observeConversations()
    fun observeMessages(conversationId: String): Flow<List<CachedMessageEntity>> = chatDao.observeMessages(conversationId)

    suspend fun getOrCreateStudentConversation(studentId: String, studentName: String, studentEmail: String): Result<String> =
        runCatching {
            val existing = supabase.postgrest["direct_conversations"]
                .select { filter { eq("student_id", studentId) } }
                .decodeSingleOrNull<DirectConversationDto>()

            val conv = existing ?: supabase.postgrest["direct_conversations"]
                .insert(mapOf("student_id" to studentId, "subject" to "Direct Support & Enrollment")) {
                    select()
                }.decodeSingle<DirectConversationDto>()

            chatDao.upsertConversation(
                CachedConversationEntity(
                    id = conv.id,
                    studentId = conv.studentId,
                    studentName = studentName,
                    studentEmail = studentEmail,
                    subject = conv.subject,
                    lastMessagePreview = conv.lastMessagePreview,
                    lastMessageAt = conv.lastMessageAt,
                    unreadByAdmin = conv.unreadByAdmin,
                    unreadByStudent = conv.unreadByStudent
                )
            )
            conv.id
        }

    suspend fun refreshAdminConversations(): Result<Unit> = runCatching {
        val list = supabase.postgrest["direct_conversations"]
            .select(Columns.raw("*, profiles:student_id(id, full_name, email, status)")) {
                order("last_message_at", Order.DESCENDING)
            }.decodeList<DirectConversationDto>()

        chatDao.upsertConversations(
            list.map { c ->
                CachedConversationEntity(
                    id = c.id,
                    studentId = c.studentId,
                    studentName = c.profiles?.fullName?.ifBlank { c.profiles.email } ?: "Student",
                    studentEmail = c.profiles?.email ?: "",
                    subject = c.subject,
                    lastMessagePreview = c.lastMessagePreview,
                    lastMessageAt = c.lastMessageAt,
                    unreadByAdmin = c.unreadByAdmin,
                    unreadByStudent = c.unreadByStudent
                )
            }
        )
        Unit
    }

    suspend fun loadMessagesPage(conversationId: String, before: String? = null, limit: Int = 40): Result<Boolean> =
        runCatching {
            val res = api.getChatMessages(conversationId, before = before, limit = limit)
            chatDao.upsertMessages(
                res.messages.map { m ->
                    CachedMessageEntity(
                        id = m.id,
                        conversationId = m.conversationId,
                        senderId = m.senderId,
                        senderRole = m.senderRole,
                        body = m.body,
                        attachmentPath = m.attachmentPath,
                        signedAttachmentUrl = m.signedAttachmentUrl,
                        deliveryState = "SENT",
                        createdAt = m.createdAt
                    )
                }
            )
            res.hasMore
        }

    suspend fun sendMessageOptimistic(
        conversationId: String,
        senderId: String,
        senderRole: String,
        body: String?,
        attachmentPath: String? = null,
        attachmentMime: String? = null
    ): Result<Unit> {
        val tempId = "local_${UUID.randomUUID()}"
        val nowIso = Instant.now().toString()
        val localMsg = CachedMessageEntity(
            id = tempId,
            conversationId = conversationId,
            senderId = senderId,
            senderRole = senderRole,
            body = body,
            attachmentPath = attachmentPath,
            signedAttachmentUrl = null,
            deliveryState = "SENDING",
            createdAt = nowIso
        )
        chatDao.upsertMessage(localMsg)
        chatDao.clearDraft(conversationId)

        val request = SendMessageRequest(
            conversationId = conversationId,
            body = body,
            attachmentPath = attachmentPath,
            attachmentMime = attachmentMime
        )

        if (!connectivity.isOnline.value) {
            chatDao.upsertMessage(localMsg.copy(deliveryState = "QUEUED"))
            pendingActionDao.enqueue(
                PendingActionEntity(
                    id = tempId,
                    actionType = OfflineSyncWorker.ACTION_SEND_MESSAGE,
                    payloadJson = json.encodeToString(request),
                    createdAtMs = System.currentTimeMillis()
                )
            )
            OfflineSyncWorker.schedule(context)
            return Result.success(Unit)
        }

        return runCatching {
            val res = api.sendChatMessage(request)
            chatDao.deleteMessageById(tempId)
            val m = res.message
            chatDao.upsertMessage(
                CachedMessageEntity(
                    id = m.id,
                    conversationId = m.conversationId,
                    senderId = m.senderId,
                    senderRole = m.senderRole,
                    body = m.body,
                    attachmentPath = m.attachmentPath,
                    signedAttachmentUrl = m.signedAttachmentUrl,
                    deliveryState = "SENT",
                    createdAt = m.createdAt
                )
            )
            Unit
        }.onFailure {
            chatDao.upsertMessage(localMsg.copy(deliveryState = "FAILED"))
        }
    }

    suspend fun retryFailedMessage(failedMessage: CachedMessageEntity) {
        chatDao.deleteMessageById(failedMessage.id)
        sendMessageOptimistic(
            conversationId = failedMessage.conversationId,
            senderId = failedMessage.senderId,
            senderRole = failedMessage.senderRole,
            body = failedMessage.body,
            attachmentPath = failedMessage.attachmentPath
        )
    }

    suspend fun uploadImageAttachment(conversationId: String, uri: Uri): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: "image/jpeg"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected image.")
                require(bytes.size <= 5 * 1024 * 1024) { "Image must be under 5 MB." }

                val ext = mime.substringAfter("/", "jpg")
                val filePart = MultipartBody.Part.createFormData(
                    "file",
                    "upload_${System.currentTimeMillis()}.$ext",
                    bytes.toRequestBody(mime.toMediaTypeOrNull())
                )
                val convPart = conversationId.toRequestBody("text/plain".toMediaTypeOrNull())
                val res = api.uploadChatAttachment(filePart, convPart)
                res.path to mime
            }
        }

    suspend fun saveDraft(conversationId: String, text: String) {
        if (text.isBlank()) chatDao.clearDraft(conversationId)
        else chatDao.saveDraft(ChatDraftEntity(conversationId, text, System.currentTimeMillis()))
    }

    suspend fun getDraft(conversationId: String): String =
        chatDao.getDraft(conversationId)?.draftText ?: ""

    fun subscribeToConversation(conversationId: String) {
        if (subscribedConversationId == conversationId) return
        subscribedConversationId = conversationId

        scope.launch {
            runCatching {
                val channel = supabase.realtime.channel("chat_conv_$conversationId")
                val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                    table = "direct_messages"
                }
                channel.subscribe()
                inserts.collect { action ->
                    val dto = runCatching { action.decodeRecord<DirectMessageDto>() }.getOrNull() ?: return@collect
                    if (dto.conversationId != conversationId) return@collect
                    val incoming = CachedMessageEntity(
                        id = dto.id,
                        conversationId = dto.conversationId,
                        senderId = dto.senderId,
                        senderRole = dto.senderRole,
                        body = dto.body,
                        attachmentPath = dto.attachmentPath,
                        signedAttachmentUrl = dto.signedAttachmentUrl,
                        deliveryState = "SENT",
                        createdAt = dto.createdAt
                    )
                    val existing = chatDao.getMessagesSnapshot(conversationId)
                    val merged = ChatDeduplicator.mergeWithoutDuplicates(existing, incoming)
                    chatDao.clearMessagesForConversation(conversationId)
                    chatDao.upsertMessages(merged)
                }
            }
        }
    }

    fun subscribeToAdminInbox() {
        if (adminInboxSubscribed) return
        adminInboxSubscribed = true

        scope.launch {
            runCatching {
                val channel = supabase.realtime.channel("admin_inbox_live")
                val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "direct_conversations"
                }
                channel.subscribe()
                changes.collect {
                    refreshAdminConversations()
                }
            }
        }
    }

    suspend fun acknowledgeMessagesSeen(conversationId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        val nowIso = Instant.now().toString()
        val events = messageIds.distinct().take(40).map { mid ->
            ReceiptEventPayload(
                messageId = mid,
                conversationId = conversationId,
                eventType = "SEEN",
                eventTime = nowIso
            )
        }
        runCatching {
            api.sendChatReceipts(ChatReceiptsBatchRequest(events = events))
        }
    }

    suspend fun getConversationReceipts(conversationId: String): Result<List<MessageReceiptDto>> =
        runCatching {
            api.getChatReceipts(conversationId = conversationId).receipts
        }

    suspend fun softDeleteMessage(messageId: String): Result<Unit> = runCatching {
        api.performAdminChatModeration(
            AdminChatModerationRequest(action = "soft_delete_message", messageId = messageId)
        )
        Unit
    }

    suspend fun clearUnreadCounterForViewer(conversationId: String, isAdminViewer: Boolean) {
        if (isAdminViewer) {
            chatDao.clearAdminUnreadLocal(conversationId)
            runCatching {
                supabase.postgrest["direct_conversations"].update({
                    set("unread_by_admin", 0)
                }) {
                    filter { eq("id", conversationId) }
                }
            }
        } else {
            chatDao.clearStudentUnreadLocal(conversationId)
            runCatching {
                supabase.postgrest["direct_conversations"].update({
                    set("unread_by_student", 0)
                }) {
                    filter { eq("id", conversationId) }
                }
            }
        }
    }

    fun resetRealtimeSubscriptions() {
        subscribedConversationId = null
        adminInboxSubscribed = false
    }

    suspend fun archiveConversation(conversationId: String, archive: Boolean = true): Result<Unit> =
        runCatching {
            api.performAdminChatModeration(
                AdminChatModerationRequest(
                    action = if (archive) "archive_conversation" else "unarchive_conversation",
                    conversationId = conversationId
                )
            )
            Unit
        }
}
