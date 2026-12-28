package com.coursehub.hriddhi.lms.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.database.CachedAnnouncementEntity
import com.coursehub.hriddhi.lms.core.database.CachedNotificationEntity
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val studentRepository: StudentRepository
) : ViewModel() {
    val notifications: StateFlow<List<CachedNotificationEntity>> =
        studentRepository.observeNotifications()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val announcements: StateFlow<List<CachedAnnouncementEntity>> =
        studentRepository.observeAnnouncements()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isMarkingAllRead = MutableStateFlow(false)
    val isMarkingAllRead: StateFlow<Boolean> = _isMarkingAllRead.asStateFlow()

    fun syncOnOpen() {
        val uid = authRepository.sessionState.value?.userId ?: return
        viewModelScope.launch {
            studentRepository.refreshNotificationsOnly(uid)
        }
    }

    fun refresh() {
        val uid = authRepository.sessionState.value?.userId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            studentRepository.refreshDashboardData(uid)
                .onSuccess { authRepository.emitToast("Notifications refreshed ✓") }
                .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            _isRefreshing.value = false
        }
    }

    fun markRead(id: String) {
        val uid = authRepository.sessionState.value?.userId
        viewModelScope.launch { studentRepository.markNotificationRead(id, uid) }
    }

    fun markAllRead() {
        val uid = authRepository.sessionState.value?.userId ?: return
        if (_isMarkingAllRead.value) return
        viewModelScope.launch {
            _isMarkingAllRead.value = true
            studentRepository.markAllNotificationsRead(uid)
                .onSuccess { authRepository.emitToast("All notifications marked as read ✓") }
                .onFailure {
                    studentRepository.refreshNotificationsOnly(uid)
                    authRepository.emitToast("Could not mark all read. Please try again.", isError = true)
                }
            _isMarkingAllRead.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onNotificationClick: (CachedNotificationEntity) -> Unit,
    viewModel: NotificationsViewModel = hiltViewModel()
) {
    val itemsList by viewModel.notifications.collectAsState()
    val announcementsList by viewModel.announcements.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val isMarkingAllRead by viewModel.isMarkingAllRead.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    var activeTab by remember { mutableStateOf("Alerts") }

    LaunchedEffect(Unit) {
        viewModel.syncOnOpen()
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                SageSubScreenHeader(
                    title = "Notifications",
                    onBack = onBack,
                    trailing = {
                        if (activeTab == "Alerts" && itemsList.any { !it.isRead }) {
                            TextButton(
                                onClick = { viewModel.markAllRead() },
                                enabled = !isMarkingAllRead
                            ) {
                                Text(
                                    text = if (isMarkingAllRead) "Marking..." else "Mark all read",
                                    color = CourseHubPalette.SageSoft,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                )
            }

            // Segmented tabs: Alerts | Announcements (keeps Announcements cleanly available)
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    val unread = itemsList.count { !it.isRead }
                    listOf(
                        "Alerts" to if (unread > 0) "Alerts ($unread)" else "Alerts",
                        "Announcements" to if (announcementsList.isNotEmpty()) "Announcements (${announcementsList.size})" else "Announcements"
                    ).forEach { (key, label) ->
                        val selected = activeTab == key
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) CourseHubPalette.SageSoft else if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                                .border(1.dp, if (selected) Color.Transparent else glass.glassBorder, RoundedCornerShape(999.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    activeTab = key
                                }
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) CourseHubPalette.SageBg else glass.textPrimary
                            )
                        }
                    }
                }
            }

            if (activeTab == "Alerts") {
                if (itemsList.isEmpty()) {
                    item {
                        SageGroupedCard {
                            Text(
                                text = "You are all caught up!",
                                color = glass.textSecondary,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(itemsList, key = { it.id }) { n ->
                        SageGroupedCard(cornerRadius = 22.dp) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.markRead(n.id)
                                        onNotificationClick(n)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (!n.isRead) CourseHubPalette.SageSoft.copy(alpha = 0.22f) else Color(0x18EEF5F0))
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Bell,
                                        contentDescription = null,
                                        tint = if (!n.isRead) CourseHubPalette.SageSoft else glass.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = n.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = glass.textPrimary,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!n.isRead) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(CourseHubPalette.SageSoft)
                                            )
                                        }
                                    }
                                    Text(
                                        text = n.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = LucideIcons.ChevronRight,
                                    contentDescription = "Open",
                                    tint = glass.textSecondary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                if (announcementsList.isEmpty()) {
                    item {
                        SageGroupedCard {
                            Text(
                                text = "No active announcements right now.",
                                color = glass.textSecondary,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(announcementsList, key = { "ann_${it.id}" }) { ann ->
                        SageGroupedCard(cornerRadius = 22.dp) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(CourseHubPalette.SageSoft.copy(alpha = 0.22f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (ann.isPinned) "PINNED" else ann.targetScope.uppercase(),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CourseHubPalette.SageSoft
                                        )
                                    }
                                    Text(
                                        text = ann.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = glass.textPrimary
                                    )
                                }
                                Text(
                                    text = ann.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
