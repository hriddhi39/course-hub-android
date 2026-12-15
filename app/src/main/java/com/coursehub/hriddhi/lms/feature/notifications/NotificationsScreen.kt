package com.coursehub.hriddhi.lms.feature.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CircleNotifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.database.CachedNotificationEntity
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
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

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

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
        viewModelScope.launch { studentRepository.markNotificationRead(id) }
    }

    fun markAllRead() {
        val uid = authRepository.sessionState.value?.userId ?: return
        viewModelScope.launch {
            studentRepository.markAllNotificationsRead(uid)
            authRepository.emitToast("All notifications marked as read ✓")
        }
    }
}

@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onNotificationClick: (CachedNotificationEntity) -> Unit,
    viewModel: NotificationsViewModel = hiltViewModel()
) {
    val itemsList by viewModel.notifications.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
                Text(
                    "Notifications",
                    style = MaterialTheme.typography.headlineMedium,
                    color = glass.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (itemsList.any { !it.isRead }) {
                    TextButton(onClick = { viewModel.markAllRead() }) {
                        Text("Mark all", color = glass.accentPrimary)
                    }
                }
                AnimatedRefreshButton(
                    isRefreshing = refreshing,
                    onClick = { viewModel.refresh() }
                )
            }
        }
        if (itemsList.isEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("You are all caught up!", color = glass.textSecondary)
                }
            }
        } else {
            items(itemsList, key = { it.id }) { n ->
                LiquidGlassCard(
                    onClick = {
                        viewModel.markRead(n.id)
                        onNotificationClick(n)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            Icons.Rounded.CircleNotifications,
                            contentDescription = null,
                            tint = if (n.isRead) glass.textSecondary else CourseHubPalette.AuroraAqua
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(n.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary, modifier = Modifier.weight(1f))
                                if (!n.isRead) GlassBadge("New", CourseHubPalette.AuroraLime)
                            }
                            Text(n.message, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Open", tint = glass.textSecondary)
                    }
                }
            }
        }
    }
}
