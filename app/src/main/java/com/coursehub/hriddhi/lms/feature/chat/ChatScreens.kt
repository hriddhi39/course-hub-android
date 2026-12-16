package com.coursehub.hriddhi.lms.feature.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.coursehub.hriddhi.lms.core.database.CachedMessageEntity
import com.coursehub.hriddhi.lms.data.model.MessageReceiptDto
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.ChatRepository
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val studentRepository: StudentRepository
) : ViewModel() {

    val session = authRepository.sessionState

    private val _conversationId = MutableStateFlow<String?>(null)
    val conversationId: StateFlow<String?> = _conversationId.asStateFlow()

    private val _hasMoreOlder = MutableStateFlow(false)
    val hasMoreOlder: StateFlow<Boolean> = _hasMoreOlder.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<CachedMessageEntity>> = _conversationId
        .filterNotNull()
        .flatMapLatest { chatRepository.observeMessages(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun openConversation(explicitConversationId: String?) {
        viewModelScope.launch {
            val s = session.value ?: return@launch
            val convId = explicitConversationId ?: chatRepository
                .getOrCreateStudentConversation(s.userId, s.profile.fullName, s.profile.email)
                .getOrElse {
                    _error.value = it.message ?: "Could not open chat."
                    return@launch
                }

            _conversationId.value = convId
            _draft.value = chatRepository.getDraft(convId)
            chatRepository.subscribeToConversation(convId)
            // Auto-read matching chat notifications & clear Android status-bar push alerts immediately
            launch {
                chatRepository.clearUnreadCounterForViewer(convId, isAdminViewer = s.isAdmin)
                studentRepository.markConversationNotificationsRead(
                    userId = s.userId,
                    conversationId = convId,
                    isStudentSingleInbox = !s.isAdmin
                )
            }
            chatRepository.loadMessagesPage(convId)
                .onSuccess { _hasMoreOlder.value = it }
                .onFailure { _error.value = it.message }
        }
    }

    fun loadOlderMessages() {
        val convId = _conversationId.value ?: return
        val oldest = messages.value.firstOrNull()?.createdAt ?: return
        viewModelScope.launch {
            chatRepository.loadMessagesPage(convId, before = oldest)
                .onSuccess { _hasMoreOlder.value = it }
        }
    }

    fun updateDraft(text: String) {
        _draft.value = text
        val convId = _conversationId.value ?: return
        viewModelScope.launch { chatRepository.saveDraft(convId, text) }
    }

    fun sendText() {
        val convId = _conversationId.value ?: return
        val s = session.value ?: return
        val text = _draft.value.trim()
        if (text.isBlank()) return
        _draft.value = ""
        viewModelScope.launch {
            chatRepository.sendMessageOptimistic(
                conversationId = convId,
                senderId = s.userId,
                senderRole = if (s.isAdmin) "admin" else "student",
                body = text
            )
        }
    }

    fun sendImage(uri: Uri) {
        val convId = _conversationId.value ?: return
        val s = session.value ?: return
        viewModelScope.launch {
            _isUploading.value = true
            chatRepository.uploadImageAttachment(convId, uri)
                .onSuccess { (path, mime) ->
                    chatRepository.sendMessageOptimistic(
                        conversationId = convId,
                        senderId = s.userId,
                        senderRole = if (s.isAdmin) "admin" else "student",
                        body = _draft.value.trim().ifBlank { null },
                        attachmentPath = path,
                        attachmentMime = mime
                    )
                    _draft.value = ""
                }
                .onFailure { _error.value = it.message ?: "Image upload failed." }
            _isUploading.value = false
        }
    }

    fun refreshMessages() {
        val convId = _conversationId.value ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            chatRepository.loadMessagesPage(convId)
                .onSuccess {
                    _hasMoreOlder.value = it
                    authRepository.emitToast("Chat refreshed ✓")
                }
                .onFailure { _error.value = it.message }
            _isRefreshing.value = false
        }
    }

    private val _receipts = MutableStateFlow<List<MessageReceiptDto>>(emptyList())
    val receipts: StateFlow<List<MessageReceiptDto>> = _receipts.asStateFlow()

    private val _receiptsLoading = MutableStateFlow(false)
    val receiptsLoading: StateFlow<Boolean> = _receiptsLoading.asStateFlow()

    private val ackedIds = mutableSetOf<String>()

    fun acknowledgeIncomingMessages(list: List<CachedMessageEntity>) {
        val convId = _conversationId.value ?: return
        val s = session.value ?: return
        val myId = s.userId
        val newIncoming = list
            .filter { it.senderId != myId && !it.id.startsWith("local_") && it.id !in ackedIds }
            .map { it.id }
        if (newIncoming.isEmpty()) return
        ackedIds.addAll(newIncoming)
        viewModelScope.launch {
            chatRepository.acknowledgeMessagesSeen(convId, newIncoming)
            chatRepository.clearUnreadCounterForViewer(convId, isAdminViewer = s.isAdmin)
            studentRepository.markConversationNotificationsRead(
                userId = myId,
                conversationId = convId,
                isStudentSingleInbox = !s.isAdmin
            )
        }
    }

    fun loadReceiptsForAdmin() {
        val convId = _conversationId.value ?: return
        viewModelScope.launch {
            _receiptsLoading.value = true
            chatRepository.getConversationReceipts(convId)
                .onSuccess { _receipts.value = it }
                .onFailure { _error.value = it.message ?: "Read receipts restricted to Admin/Super Admin." }
            _receiptsLoading.value = false
        }
    }

    fun softDeleteMessage(messageId: String) {
        viewModelScope.launch {
            chatRepository.softDeleteMessage(messageId)
                .onSuccess {
                    authRepository.emitToast("Message moved to trash ✓")
                    refreshMessages()
                }
                .onFailure { _error.value = it.message ?: "Could not delete message." }
        }
    }

    fun archiveActiveConversation() {
        val convId = _conversationId.value ?: return
        viewModelScope.launch {
            chatRepository.archiveConversation(convId, archive = true)
                .onSuccess { authRepository.emitToast("Conversation archived ✓") }
                .onFailure { _error.value = it.message ?: "Archive failed." }
        }
    }

    fun retry(msg: CachedMessageEntity) {
        viewModelScope.launch { chatRepository.retryFailedMessage(msg) }
    }
}

@Composable
fun DirectChatScreen(
    explicitConversationId: String? = null,
    peerTitle: String = "Course Hub Support",
    onBack: (() -> Unit)? = null,
    viewModel: ChatViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsState()

    val messages by viewModel.messages.collectAsState()
    val hasMore by viewModel.hasMoreOlder.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val uploading by viewModel.isUploading.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val error by viewModel.error.collectAsState()
    val receipts by viewModel.receipts.collectAsState()
    val receiptsLoading by viewModel.receiptsLoading.collectAsState()
    val glass = LocalGlassColors.current
    val listState = rememberLazyListState()
    var showReceiptsSheet by remember { mutableStateOf(false) }
    var pendingDeleteMsg by remember { mutableStateOf<CachedMessageEntity?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.sendImage(uri)
    }

    LaunchedEffect(explicitConversationId) {
        viewModel.openConversation(explicitConversationId)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
            viewModel.acknowledgeIncomingMessages(messages)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(bottom = if (onBack == null) 88.dp else 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (onBack != null) {
                SageRoundIconButton(
                    icon = LucideIcons.ChevronLeft,
                    contentDescription = "Back",
                    onClick = onBack,
                    size = 44.dp,
                    iconSize = 20.dp
                )
                Spacer(Modifier.width(10.dp))
            }
            SageInitialsAvatar(initials = peerTitle, size = 40.dp, cornerRadius = 12.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(peerTitle, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Text("Real-time encrypted channel", fontSize = 11.5.sp, color = CourseHubPalette.SageSoft)
            }
            if (session?.isFullAdmin == true) {
                IconButton(
                    onClick = {
                        showReceiptsSheet = true
                        viewModel.loadReceiptsForAdmin()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = "Read Receipts",
                        tint = glass.accentPrimary
                    )
                }
                IconButton(onClick = { viewModel.archiveActiveConversation() }) {
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = "Archive Chat",
                        tint = glass.textSecondary
                    )
                }
            }
            AnimatedRefreshButton(
                isRefreshing = refreshing,
                onClick = { viewModel.refreshMessages() }
            )
        }

        error?.let {
            Text(
                text = it,
                color = CourseHubPalette.AuroraCoral,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (hasMore) {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { viewModel.loadOlderMessages() }) {
                            Text("Load older messages", color = CourseHubPalette.AuroraAqua)
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == session?.userId
                Row(
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp,
                                    bottomStart = if (isMine) 20.dp else 6.dp,
                                    bottomEnd = if (isMine) 6.dp else 20.dp
                                )
                            )
                            .background(
                                if (isMine) {
                                    if (glass.isDark) CourseHubPalette.SageSurface else glass.accentPrimary.copy(alpha = 0.16f)
                                } else {
                                    if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface
                                }
                            )
                            .border(
                                1.dp,
                                if (isMine) CourseHubPalette.SageSoft.copy(alpha = 0.35f)
                                else glass.glassBorder,
                                RoundedCornerShape(20.dp)
                            )
                            .padding(12.dp)
                    ) {
                        if (!msg.signedAttachmentUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = msg.signedAttachmentUrl,
                                contentDescription = "Shared attachment",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            if (!msg.body.isNullOrBlank()) Spacer(Modifier.height(6.dp))
                        }
                        msg.body?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyLarge, color = glass.textPrimary)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when (msg.deliveryState) {
                                    "SENDING" -> "Sending..."
                                    "QUEUED" -> "Queued • Sends when online"
                                    "FAILED" -> "Failed • Tap to retry"
                                    else -> "Sent ✓"
                                },
                                fontSize = 10.sp,
                                color = when (msg.deliveryState) {
                                    "FAILED" -> CourseHubPalette.AuroraCoral
                                    "SENDING", "QUEUED" -> CourseHubPalette.AuroraAmber
                                    else -> glass.textSecondary
                                },
                                modifier = if (msg.deliveryState == "FAILED") {
                                    Modifier.clickable { viewModel.retry(msg) }
                                } else Modifier
                            )
                            if (session?.isFullAdmin == true && !msg.id.startsWith("local_")) {
                                Text(
                                    text = "Delete",
                                    fontSize = 10.sp,
                                    color = CourseHubPalette.AuroraCoral,
                                    modifier = Modifier.clickable { pendingDeleteMsg = msg }
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (session?.settings?.featureToggles?.chatImageSharing != false) {
                IconButton(
                    enabled = !uploading,
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    if (uploading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(LucideIcons.ImageIcon, contentDescription = "Attach image", tint = glass.textPrimary, modifier = Modifier.size(21.dp))
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = draft,
                    onValueChange = viewModel::updateDraft,
                    label = "Write a message...",
                    singleLine = false,
                    maxLines = 3
                )
            }
            IconButton(
                onClick = { viewModel.sendText() },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CourseHubPalette.SageSoft)
            ) {
                Icon(LucideIcons.Send, contentDescription = "Send", tint = CourseHubPalette.SageBg, modifier = Modifier.size(20.dp))
            }
        }
    }

    if (showReceiptsSheet) {
        AlertDialog(
            onDismissRequest = { showReceiptsSheet = false },
            title = { Text("Read Receipts Inspector", color = glass.textPrimary) },
            text = {
                if (receiptsLoading) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = glass.accentPrimary)
                    }
                } else if (receipts.isEmpty()) {
                    Text("No delivery or seen receipts recorded for this conversation yet.", color = glass.textSecondary)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        items(receipts.take(40), key = { it.id.ifBlank { "${it.messageId}_${it.recipientId}" } }) { rec ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(glass.elevatedSurface)
                                    .padding(10.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Msg #${rec.messageId.take(8)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.textPrimary
                                    )
                                    GlassBadge(
                                        text = rec.status,
                                        color = when (rec.status.uppercase()) {
                                            "SEEN" -> CourseHubPalette.AuroraLime
                                            "DELIVERED" -> CourseHubPalette.AuroraAqua
                                            else -> glass.textSecondary
                                        }
                                    )
                                }
                                rec.seenAt?.let {
                                    Text("Seen: ${it.take(19).replace("T", " ")}", fontSize = 11.sp, color = glass.textSecondary)
                                }
                                rec.deliveredAt?.let {
                                    Text("Delivered: ${it.take(19).replace("T", " ")}", fontSize = 11.sp, color = glass.textSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReceiptsSheet = false }) {
                    Text("Close", color = glass.accentPrimary)
                }
            },
            containerColor = glass.baseBg
        )
    }

    pendingDeleteMsg?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMsg = null },
            title = { Text("Move Message to Trash?", color = glass.textPrimary) },
            text = { Text("This soft-deletes the message from active view and logs the moderation action.", color = glass.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteMsg = null
                        viewModel.softDeleteMessage(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CourseHubPalette.AuroraCoral)
                ) { Text("Soft Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMsg = null }) {
                    Text("Cancel", color = glass.textSecondary)
                }
            },
            containerColor = glass.baseBg
        )
    }
}
