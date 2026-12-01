package com.coursehub.hriddhi.lms.feature.superadmin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.security.SecureScreenEffect
import com.coursehub.hriddhi.lms.data.model.*
import com.coursehub.hriddhi.lms.data.repository.AdminRepository
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SuperAdminUiState(
    val auditLogs: List<AdminAuditLogDto> = emptyList(),
    val securityEvents: List<SecurityEventDto> = emptyList(),
    val message: String? = null,
    val error: String? = null
)

@HiltViewModel
class SuperAdminViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val adminRepository: AdminRepository
) : ViewModel() {

    val session = authRepository.sessionState
    private val _uiState = MutableStateFlow(SuperAdminUiState())
    val uiState: StateFlow<SuperAdminUiState> = _uiState.asStateFlow()

    init {
        loadLogs()
    }

    fun loadLogs() {
        viewModelScope.launch {
            adminRepository.getAuditLogs()
                .onSuccess { res ->
                    _uiState.update { it.copy(auditLogs = res.logs, securityEvents = res.securityEvents) }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun updateRole(userId: String, role: String, mode: String) {
        viewModelScope.launch {
            adminRepository.updateUserRole(userId.trim(), role, mode)
                .onSuccess {
                    _uiState.update { it.copy(message = "Role '$role' ${if (mode == "add") "assigned" else "revoked"}.") }
                    loadLogs()
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun saveSettings(updated: PlatformSettingsDto) {
        viewModelScope.launch {
            adminRepository.updatePlatformSettings(updated)
                .onSuccess {
                    _uiState.update { it.copy(message = "Platform settings saved in real time.") }
                    session.value?.userId?.let { authRepository.refreshSessionProfile(it) }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }
}

@Composable
fun SuperAdminScreen(
    onBack: () -> Unit,
    viewModel: SuperAdminViewModel = hiltViewModel()
) {
    SecureScreenEffect(enabled = true)

    val session by viewModel.session.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val glass = LocalGlassColors.current

    if (session?.isSuperAdmin != true) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            LiquidGlassCard {
                Text("Super Admin verification failed.", color = CourseHubPalette.AuroraCoral)
            }
        }
        return
    }

    val currentSettings = session?.settings ?: PlatformSettingsDto()
    var maintenanceMode by remember(currentSettings) { mutableStateOf(currentSettings.maintenanceMode) }
    var registrationEnabled by remember(currentSettings) { mutableStateOf(currentSettings.registrationEnabled) }
    var contactEmail by remember(currentSettings) { mutableStateOf(currentSettings.contactEmail) }
    var whatsapp by remember(currentSettings) { mutableStateOf(currentSettings.whatsappNumber.orEmpty()) }
    var banner by remember(currentSettings) { mutableStateOf(currentSettings.announcementBanner.orEmpty()) }

    var roleUserId by remember { mutableStateOf("") }
    var roleName by remember { mutableStateOf("admin") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding()
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
                Text("Super Admin Controls", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
            }
        }

        state.message?.let { item { GlassBadge(it, CourseHubPalette.AuroraLime) } }
        state.error?.let { item { GlassBadge(it, CourseHubPalette.AuroraCoral) } }

        // Platform Settings Remote Control
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Live Platform Settings", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Maintenance Mode", color = glass.textPrimary)
                        Switch(checked = maintenanceMode, onCheckedChange = { maintenanceMode = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Student Registration", color = glass.textPrimary)
                        Switch(checked = registrationEnabled, onCheckedChange = { registrationEnabled = it })
                    }
                    GlassTextField(contactEmail, { contactEmail = it }, "Contact Email")
                    GlassTextField(whatsapp, { whatsapp = it }, "WhatsApp Number (optional)")
                    GlassTextField(banner, { banner = it }, "Global Announcement Banner")
                    PrismaticPillButton(
                        text = "Save Live Settings",
                        onClick = {
                            viewModel.saveSettings(
                                currentSettings.copy(
                                    maintenanceMode = maintenanceMode,
                                    registrationEnabled = registrationEnabled,
                                    contactEmail = contactEmail,
                                    whatsappNumber = whatsapp.ifBlank { null },
                                    announcementBanner = banner.ifBlank { null }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Role Assignment
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Role & Permission Management", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    GlassTextField(roleUserId, { roleUserId = it }, "Target User UUID")
                    GlassTextField(roleName, { roleName = it }, "Role (admin, course_manager, moderator, support_staff)")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PrismaticPillButton(
                            text = "Assign Role",
                            onClick = { viewModel.updateRole(roleUserId, roleName, "add") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { viewModel.updateRole(roleUserId, roleName, "remove") },
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text("Revoke", color = CourseHubPalette.AuroraCoral)
                        }
                    }
                }
            }
        }

        // Audit Logs
        item {
            Text("Immutable Admin Audit Logs (${state.auditLogs.size})", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
        }
        items(state.auditLogs.take(25), key = { it.id }) { log ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(log.action, style = MaterialTheme.typography.titleMedium, color = CourseHubPalette.AuroraAqua)
                        GlassBadge(log.result.uppercase(), CourseHubPalette.AuroraLime)
                    }
                    Text("${log.actorEmail ?: "System"} • ${log.targetType}", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
            }
        }

        // Security Events
        if (state.securityEvents.isNotEmpty()) {
            item {
                Text("Security Events (${state.securityEvents.size})", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            items(state.securityEvents.take(15), key = { it.id }) { ev ->
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(ev.eventType, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        GlassBadge(ev.severity.uppercase(), CourseHubPalette.AuroraCoral)
                    }
                }
            }
        }
    }
}
