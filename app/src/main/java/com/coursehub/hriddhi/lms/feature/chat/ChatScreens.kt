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
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository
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
            _error.value = null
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
        _error.value = null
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
            _error.value = null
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
            _error.value = null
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

    fun retry(msg: CachedMessageEntity) {
        _error.value = null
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
    val glass = LocalGlassColors.current
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.sendImage(uri)
    }

    LaunchedEffect(explicitConversationId) {
        viewModel.openConversation(explicitConversationId)
    }

    val newestMessageId = messages.lastOrNull()?.id
    LaunchedEffect(newestMessageId) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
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
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            }
            PrismaticAvatarRing(initials = peerTitle, size = 38.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(peerTitle, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Text("Real-time encrypted channel", fontSize = 11.sp, color = CourseHubPalette.AuroraLime)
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
                val bubbleShape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (isMine) 20.dp else 6.dp,
                    bottomEnd = if (isMine) 6.dp else 20.dp
                )
                Row(
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(bubbleShape)
                            .background(
                                if (isMine) CourseHubPalette.AuroraIndigo.copy(alpha = 0.34f)
                                else glass.elevatedSurface
                            )
                            .border(
                                1.dp,
                                if (isMine) CourseHubPalette.AuroraAqua.copy(alpha = 0.45f)
                                else glass.glassBorder,
                                bubbleShape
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
                        Text(
                            text = when (msg.deliveryState) {
                                "SENDING" -> "Sending..."
                                "FAILED" -> "Failed • Tap to retry"
                                else -> "Sent ✓"
                            },
                            fontSize = 10.sp,
                            color = when (msg.deliveryState) {
                                "FAILED" -> CourseHubPalette.AuroraCoral
                                "SENDING" -> CourseHubPalette.AuroraAmber
                                else -> glass.textSecondary
                            },
                            modifier = if (msg.deliveryState == "FAILED") {
                                Modifier.clickable { viewModel.retry(msg) }
                            } else Modifier
                        )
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
                        Icon(Icons.Rounded.Image, contentDescription = "Attach image", tint = CourseHubPalette.AuroraAqua)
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
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CourseHubPalette.AuroraAqua)
            ) {
                Icon(Icons.Rounded.Send, contentDescription = "Send", tint = CourseHubPalette.Obsidian950)
            }
        }
    }
}
