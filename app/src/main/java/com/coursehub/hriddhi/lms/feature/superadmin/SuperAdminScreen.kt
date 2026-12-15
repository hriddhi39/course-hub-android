package com.coursehub.hriddhi.lms.feature.superadmin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.model.*
import com.coursehub.hriddhi.lms.data.repository.AdminRepository
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SuperAdminUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isResigning: Boolean = false,
    val activeSuperAdminCount: Int = 1,
    val students: List<AdminStudentDto> = emptyList(),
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
        loadAll()
    }

    fun loadAll(
        showToast: Boolean = false,
        auditQuery: String? = null,
        auditTargetType: String? = null,
        auditResult: String? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            coroutineScope {
                val usersDef = async { adminRepository.getStudents().getOrDefault(emptyList()) }
                val rbacDef = async { adminRepository.getAdminRbac().getOrNull() }
                val logsDef = async {
                    adminRepository.getAuditLogs(
                        q = auditQuery,
                        targetType = auditTargetType,
                        result = auditResult
                    )
                }
                val users = usersDef.await()
                val rbacSnap = rbacDef.await()
                val computedSuperAdminCount = rbacSnap?.activeSuperAdminCount
                    ?: users.count { u ->
                        u.status.equals("active", ignoreCase = true) &&
                            u.roles.any { it.equals("super_admin", ignoreCase = true) }
                    }.coerceAtLeast(1)

                logsDef.await()
                    .onSuccess { res ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                activeSuperAdminCount = computedSuperAdminCount,
                                students = users,
                                auditLogs = res.logs,
                                securityEvents = res.securityEvents
                            )
                        }
                        if (showToast) authRepository.emitToast("Audit & roles refreshed ✓")
                    }
                    .onFailure { e ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                activeSuperAdminCount = computedSuperAdminCount,
                                students = users,
                                error = e.message
                            )
                        }
                    }
            }
        }
    }

    fun updateRole(userId: String, role: String, mode: String) {
        if (userId.isBlank()) {
            _uiState.update { it.copy(error = "Select a user first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.updateUserRole(userId.trim(), role, mode)
                .onSuccess {
                    val msg = "Role '$role' ${if (mode == "add") "assigned" else "revoked"}."
                    _uiState.update { it.copy(isSaving = false, message = msg) }
                    authRepository.emitToast(msg)
                    loadAll()
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun saveSettings(updated: PlatformSettingsDto) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.updatePlatformSettings(updated)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, message = "Platform settings & toggles saved live.") }
                    authRepository.emitToast("Live settings saved ✓")
                    session.value?.userId?.let { authRepository.refreshSessionProfile(it) }
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun resignSuperAdminSelf(
        confirmText: String,
        reauthPassword: String,
        onSteppedDown: () -> Unit
    ) {
        if (_uiState.value.activeSuperAdminCount <= 1) {
            _uiState.update {
                it.copy(error = "Cannot step down: You are the last remaining active Super Admin. Promote another Super Admin first.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isResigning = true, error = null) }
            adminRepository.resignSuperAdminSelf(confirmText, reauthPassword)
                .onSuccess {
                    _uiState.update { it.copy(isResigning = false, message = "Stepped down from Super Admin to Admin ✓") }
                    authRepository.emitToast("Stepped down to standard Admin ✓")
                    session.value?.userId?.let { runCatching { authRepository.refreshSessionProfile(it) } }
                    onSteppedDown()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isResigning = false, error = e.message) }
                }
        }
    }
}

@Composable
fun SuperAdminScreen(
    onBack: () -> Unit,
    onOpenAdminTab: (String) -> Unit = {},
    viewModel: SuperAdminViewModel = hiltViewModel()
) {
    // Super Admins are allowed to take screenshots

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
    var brandName by remember(currentSettings) { mutableStateOf(currentSettings.brandName) }
    var maintenanceMode by remember(currentSettings) { mutableStateOf(currentSettings.maintenanceMode) }
    var registrationEnabled by remember(currentSettings) { mutableStateOf(currentSettings.registrationEnabled) }
    var contactEmail by remember(currentSettings) { mutableStateOf(currentSettings.contactEmail) }
    var whatsapp by remember(currentSettings) { mutableStateOf(currentSettings.whatsappNumber.orEmpty()) }
    var enrollInstructions by remember(currentSettings) { mutableStateOf(currentSettings.enrollInstructions) }
    var banner by remember(currentSettings) { mutableStateOf(currentSettings.announcementBanner.orEmpty()) }

    var toggleChat by remember(currentSettings) { mutableStateOf(currentSettings.featureToggles.directChat) }
    var toggleChatImg by remember(currentSettings) { mutableStateOf(currentSettings.featureToggles.chatImageSharing) }
    var toggleNotes by remember(currentSettings) { mutableStateOf(currentSettings.featureToggles.studentNotes) }
    var toggleBookmarks by remember(currentSettings) { mutableStateOf(currentSettings.featureToggles.lessonBookmarks) }
    var toggleCerts by remember(currentSettings) { mutableStateOf(currentSettings.featureToggles.certificates) }
    var toggleWatermark by remember(currentSettings) { mutableStateOf(currentSettings.featureToggles.dynamicWatermark) }

    var selectedUser by remember(state.students) { mutableStateOf(state.students.firstOrNull()) }
    var selectedRole by remember { mutableStateOf("admin") }
    val rolesList = listOf("admin", "course_manager", "moderator", "support_staff", "super_admin")
    var pendingRevoke by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (userId, userName, role)
    var showSelfResignDialog by remember { mutableStateOf(false) }
    var resignConfirmInput by remember { mutableStateOf("") }
    var resignPasswordInput by remember { mutableStateOf("") }
    var auditQuery by remember { mutableStateOf("") }
    var auditResultFilter by remember { mutableStateOf("all") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                    }
                    Text("Super Admin Controls", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                }
                AnimatedRefreshButton(
                    isRefreshing = state.isLoading,
                    onClick = { viewModel.loadAll(showToast = true) }
                )
            }
        }

        state.message?.let { item { GlassBadge(it, CourseHubPalette.AuroraLime) } }
        state.error?.let { item { GlassBadge(it, CourseHubPalette.AuroraCoral) } }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LiquidGlassCard(
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(12.dp),
                    onClick = { onOpenAdminTab("App Updates") },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("1-Click Updates", style = MaterialTheme.typography.titleSmall, color = glass.accentPrimary)
                        Text("Normal / Mandatory", fontSize = 11.sp, color = glass.textSecondary)
                    }
                }
                LiquidGlassCard(
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(12.dp),
                    onClick = { onOpenAdminTab("Custom Roles") },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Custom RBAC", style = MaterialTheme.typography.titleSmall, color = glass.accentSecondary)
                        Text("Roles & Permissions", fontSize = 11.sp, color = glass.textSecondary)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Live Platform Settings & Feature Toggles", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    GlassTextField(brandName, { brandName = it }, "Brand Name")
                    ToggleRow("Maintenance Mode", maintenanceMode) { maintenanceMode = it }
                    ToggleRow("Allow Student Registration", registrationEnabled) { registrationEnabled = it }
                    ToggleRow("Direct Chat Enabled", toggleChat) { toggleChat = it }
                    ToggleRow("Chat Image Sharing", toggleChatImg) { toggleChatImg = it }
                    ToggleRow("Student Timestamped Notes", toggleNotes) { toggleNotes = it }
                    ToggleRow("Lesson Bookmarks", toggleBookmarks) { toggleBookmarks = it }
                    ToggleRow("Completion Certificates", toggleCerts) { toggleCerts = it }
                    ToggleRow("Dynamic Watermark", toggleWatermark) { toggleWatermark = it }
                    GlassTextField(contactEmail, { contactEmail = it }, "Contact Email")
                    GlassTextField(whatsapp, { whatsapp = it }, "WhatsApp Number (optional)")
                    GlassTextField(enrollInstructions, { enrollInstructions = it }, "Manual Enrollment Instructions", singleLine = false)
                    GlassTextField(banner, { banner = it }, "Global Announcement Banner")
                    PearlPrimaryButton(
                        text = "Save Live Settings",
                        loading = state.isSaving,
                        onClick = {
                            viewModel.saveSettings(
                                currentSettings.copy(
                                    brandName = brandName.ifBlank { "Course Hub" },
                                    maintenanceMode = maintenanceMode,
                                    registrationEnabled = registrationEnabled,
                                    contactEmail = contactEmail,
                                    whatsappNumber = whatsapp.ifBlank { null },
                                    enrollInstructions = enrollInstructions,
                                    announcementBanner = banner.ifBlank { null },
                                    featureToggles = currentSettings.featureToggles.copy(
                                        directChat = toggleChat,
                                        chatImageSharing = toggleChatImg,
                                        studentNotes = toggleNotes,
                                        lessonBookmarks = toggleBookmarks,
                                        certificates = toggleCerts,
                                        dynamicWatermark = toggleWatermark
                                    )
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Admin Roles & Permissions", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    GlassDropdownSelector(
                        label = "Select User",
                        items = state.students,
                        selectedItem = selectedUser,
                        itemLabel = {
                            val roleTag = it.roles.joinToString(", ")
                            "${it.fullName.ifBlank { "User" }} • ID:${it.id.take(8).uppercase()} [$roleTag]"
                        },
                        onSelect = { selectedUser = it }
                    )
                    GlassDropdownSelector(
                        label = "Select Role",
                        items = rolesList,
                        selectedItem = selectedRole,
                        itemLabel = { it.replace("_", " ").uppercase() },
                        onSelect = { selectedRole = it }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PearlPrimaryButton(
                            text = "Assign Role",
                            loading = state.isSaving,
                            onClick = { viewModel.updateRole(selectedUser?.id.orEmpty(), selectedRole, "add") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            enabled = selectedRole != "super_admin",
                            onClick = {
                                val u = selectedUser
                                if (u != null && selectedRole != "super_admin") {
                                    pendingRevoke = Triple(u.id, u.fullName.ifBlank { u.email }, selectedRole)
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text("Revoke", color = CourseHubPalette.AuroraCoral)
                        }
                    }
                }
            }
        }

        item {
            val staffHolders = state.students.filter { st ->
                st.roles.any { it.lowercase() in rolesList }
            }
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Current Staff & Role Holders (${staffHolders.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                    Text(
                        "Tap the × icon on any role badge to remove that position.",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                    if (staffHolders.isEmpty()) {
                        Text("No staff role holders found.", color = glass.textSecondary)
                    } else {
                        staffHolders.forEach { st ->
                            val staffRoles = st.roles.filter { it.lowercase() in rolesList }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(glass.elevatedSurface)
                                    .border(1.dp, glass.glassBorder, RoundedCornerShape(16.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    st.fullName.ifBlank { st.email },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary
                                )
                                Text(
                                    "${st.email} • ID:${st.id.take(8).uppercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(staffRoles) { role ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    if (role.equals("super_admin", ignoreCase = true))
                                                        CourseHubPalette.AuroraAmber.copy(alpha = 0.20f)
                                                    else CourseHubPalette.AuroraViolet.copy(alpha = 0.22f)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (role.equals("super_admin", ignoreCase = true))
                                                        CourseHubPalette.AuroraAmber.copy(alpha = 0.5f)
                                                    else CourseHubPalette.AuroraViolet.copy(alpha = 0.5f),
                                                    RoundedCornerShape(999.dp)
                                                )
                                                .then(
                                                    if (!role.equals("super_admin", ignoreCase = true)) {
                                                        Modifier.clickable {
                                                            pendingRevoke = Triple(st.id, st.fullName.ifBlank { st.email }, role)
                                                        }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = if (role.equals("super_admin", ignoreCase = true))
                                                    "SUPER ADMIN (PROTECTED)"
                                                else role.replace("_", " ").uppercase(),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = glass.textPrimary
                                            )
                                            if (!role.equals("super_admin", ignoreCase = true)) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove $role",
                                                    tint = CourseHubPalette.AuroraCoral,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            val isLastSuperAdmin = state.activeSuperAdminCount <= 1
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Voluntary Super Admin Step-Down", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary, modifier = Modifier.weight(1f))
                        GlassBadge(
                            text = "${state.activeSuperAdminCount} Active",
                            color = if (isLastSuperAdmin) CourseHubPalette.AuroraAmber else CourseHubPalette.AuroraLime
                        )
                    }
                    Text(
                        text = if (isLastSuperAdmin) {
                            "Last-Super-Admin Safeguard Active: At least 1 active Super Admin must always exist. Promote another active Super Admin before stepping down."
                        } else {
                            "Other Super Admins can never remove you, but you may voluntarily resign from Super Admin on your own account. Your account will transition to standard Admin while ${state.activeSuperAdminCount - 1} other Super Admin(s) remain active."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isLastSuperAdmin) CourseHubPalette.AuroraAmber else glass.textSecondary
                    )
                    OutlinedButton(
                        enabled = !isLastSuperAdmin && !state.isResigning,
                        onClick = {
                            resignConfirmInput = ""
                            resignPasswordInput = ""
                            showSelfResignDialog = true
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text(
                            text = if (isLastSuperAdmin) "Locked • Last Remaining Super Admin" else "Step Down / Resign from Super Admin",
                            color = if (isLastSuperAdmin) glass.textSecondary else CourseHubPalette.AuroraCoral,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Immutable Admin Audit Logs (${state.auditLogs.size})", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                    GlassTextField(
                        value = auditQuery,
                        onValueChange = { auditQuery = it },
                        label = "Filter by action, email, or target..."
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("all", "success", "blocked", "error")) { rf ->
                            GlassBadge(
                                text = rf.uppercase(),
                                color = if (auditResultFilter == rf) glass.accentPrimary else glass.textSecondary,
                                modifier = Modifier.clickable {
                                    auditResultFilter = rf
                                    viewModel.loadAll(auditQuery = auditQuery, auditResult = rf)
                                }
                            )
                        }
                    }
                    PearlPrimaryButton(
                        text = "Apply Audit Filter",
                        loading = state.isLoading,
                        onClick = { viewModel.loadAll(showToast = true, auditQuery = auditQuery, auditResult = auditResultFilter) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        items(state.auditLogs.take(25), key = { it.id }) { log ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(log.action, style = MaterialTheme.typography.titleMedium, color = glass.accentPrimary)
                        GlassBadge(log.result.uppercase(), CourseHubPalette.AuroraLime)
                    }
                    Text("${log.actorEmail ?: "System"} • ${log.targetType}", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
            }
        }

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

        item {
            LiquidBrandingFooter(compact = true)
        }
    }

    if (showSelfResignDialog) {
        val canConfirm = state.activeSuperAdminCount > 1 &&
            resignConfirmInput.trim().equals("STEP DOWN", ignoreCase = true) &&
            resignPasswordInput.length >= 6 &&
            !state.isResigning

        AlertDialog(
            onDismissRequest = { if (!state.isResigning) showSelfResignDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = CourseHubPalette.AuroraCoral
                )
            },
            title = {
                Text(
                    text = "Step Down from Super Admin?",
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your account will voluntarily step down from Super Admin to standard Admin. ${state.activeSuperAdminCount - 1} other active Super Admin(s) will remain.",
                        color = glass.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    GlassTextField(
                        value = resignConfirmInput,
                        onValueChange = { resignConfirmInput = it },
                        label = "Type STEP DOWN to confirm"
                    )
                    GlassTextField(
                        value = resignPasswordInput,
                        onValueChange = { resignPasswordInput = it },
                        label = "Verify your account password",
                        isPassword = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = canConfirm,
                    onClick = {
                        viewModel.resignSuperAdminSelf(
                            confirmText = resignConfirmInput,
                            reauthPassword = resignPasswordInput
                        ) {
                            showSelfResignDialog = false
                            onBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CourseHubPalette.AuroraCoral,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (state.isResigning) "Stepping Down..." else "Confirm Step Down")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.isResigning,
                    onClick = { showSelfResignDialog = false }
                ) {
                    Text("Cancel", color = glass.textSecondary)
                }
            },
            containerColor = glass.baseBg
        )
    }

    pendingRevoke?.let { (userId, userName, role) ->
        AlertDialog(
            onDismissRequest = { pendingRevoke = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = CourseHubPalette.AuroraCoral
                )
            },
            title = {
                Text(
                    text = "Remove Staff Position?",
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to remove '${role.replace("_", " ").uppercase()}' from $userName?",
                    color = glass.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRevoke = null
                        viewModel.updateRole(userId, role, "remove")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CourseHubPalette.AuroraCoral,
                        contentColor = Color.White
                    )
                ) {
                    Text("Yes, Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) {
                    Text("Cancel", color = glass.textSecondary)
                }
            },
            containerColor = glass.baseBg
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, color = LocalGlassColors.current.textPrimary, modifier = Modifier.weight(1f))
        LiquidDropletSwitch(checked = checked, onCheckedChange = onChange)
    }
}
