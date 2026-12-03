package com.coursehub.hriddhi.lms.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.coursehub.hriddhi.lms.core.database.CachedMessageEntity
import com.coursehub.hriddhi.lms.core.database.ChatDao
import com.coursehub.hriddhi.lms.core.database.PendingActionDao
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.data.model.ProgressRequest
import com.coursehub.hriddhi.lms.data.model.SaveNoteRequest
import com.coursehub.hriddhi.lms.data.model.SendMessageRequest
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

@HiltWorker
class OfflineSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pendingActionDao: PendingActionDao,
    private val chatDao: ChatDao,
    private val api: CourseHubApi,
    private val json: Json
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val actions = pendingActionDao.getAllPending()
        if (actions.isEmpty()) return Result.success()

        var anyFailure = false
        for (action in actions) {
            if (action.retryCount >= 5) {
                pendingActionDao.delete(action.id)
                continue
            }
            val succeeded = runCatching {
                when (action.actionType) {
                    ACTION_SYNC_PROGRESS -> {
                        val req = json.decodeFromString<ProgressRequest>(action.payloadJson)
                        api.syncLessonProgress(req)
                    }
                    ACTION_SAVE_NOTE -> {
                        val req = json.decodeFromString<SaveNoteRequest>(action.payloadJson)
                        api.saveStudentNote(req)
                    }
                    ACTION_SEND_MESSAGE -> {
                        val req = json.decodeFromString<SendMessageRequest>(action.payloadJson)
                        val res = api.sendChatMessage(req)
                        chatDao.deleteMessageById(action.id)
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
                    }
                }
            }.isSuccess

            if (succeeded) {
                pendingActionDao.delete(action.id)
            } else {
                pendingActionDao.incrementRetry(action.id)
                anyFailure = true
            }
        }
        return if (anyFailure) Result.retry() else Result.success()
    }

    companion object {
        const val ACTION_SYNC_PROGRESS = "SYNC_PROGRESS"
        const val ACTION_SAVE_NOTE = "SAVE_NOTE"
        const val ACTION_SEND_MESSAGE = "SEND_MESSAGE"
        private const val UNIQUE_NAME = "coursehub_offline_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<OfflineSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
