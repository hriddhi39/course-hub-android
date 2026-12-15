package com.coursehub.hriddhi.lms.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.model.*
import com.coursehub.hriddhi.lms.data.repository.AdminRepository
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.PresenceTimeFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EnterpriseAdminUiState(
    val isLoadingUpdates: Boolean = false,
    val isLoadingRbac: Boolean = false,
    val isLoadingStaffActivity: Boolean = false,
    val isLoadingAnnouncements: Boolean = false,
    val isMutating: Boolean = false,
    val updatesData: AdminUpdatesResponse? = null,
    val rbacData: AdminRbacResponse? = null,
    val staffActivityData: AdminStaffActivityResponse? = null,
    val announcementsData: AdminAnnouncementsListResponse? = null,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class EnterpriseAdminViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(EnterpriseAdminUiState())
    val uiState: StateFlow<EnterpriseAdminUiState> = _uiState.asStateFlow()

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    // --- 1-Click App Updates ---
    fun loadUpdates(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingUpdates = true, errorMessage = null) }
            adminRepository.getAdminUpdates()
                .onSuccess { res ->
                    _uiState.update { it.copy(isLoadingUpdates = false, updatesData = res) }
                    if (showToast) authRepository.emitToast("App Updates synced ✓")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoadingUpdates = false, errorMessage = e.message) }
                }
        }
    }

    fun syncGithubRelease(mandatoryReason: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.syncGithubAndroidRelease(mandatoryReason)
                .onSuccess { res ->
                    val ver = res.release?.versionNumber ?: "latest"
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Synced Android v$ver from GitHub Releases ✓") }
                    authRepository.emitToast("Synced v$ver from GitHub ✓")
                    loadUpdates()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun switchAndroidUpdateMode(mode: String, mandatoryReason: String?) {
        val hasActive = _uiState.value.updatesData?.activeAndroidRelease != null
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.setQuickAndroidUpdateMode(
                mode = mode,
                mandatoryReason = if (mode == "mandatory") mandatoryReason else null,
                syncGithubIfMissing = !hasActive
            )
                .onSuccess { res ->
                    val ver = res.release?.versionNumber ?: "current"
                    val msg = "Android update mode set to ${mode.uppercase()} (v$ver)."
                    _uiState.update { it.copy(isMutating = false, bannerMessage = msg) }
                    authRepository.emitToast(msg)
                    loadUpdates()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun changeReleaseStatus(releaseId: String, status: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.setReleaseStatus(releaseId, status)
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Release marked as $status.") }
                    loadUpdates()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun rollbackRelease(releaseId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.rollbackRelease(releaseId)
                .onSuccess { res ->
                    val restored = res.restored?.versionNumber
                    val msg = if (restored != null) "Rolled back to v$restored ✓" else "Release disabled ✓"
                    _uiState.update { it.copy(isMutating = false, bannerMessage = msg) }
                    authRepository.emitToast(msg)
                    loadUpdates()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    // --- Live Staff Activity & Resource Assignments ---
    fun loadStaffActivity(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStaffActivity = true, errorMessage = null) }
            adminRepository.getAdminStaffActivity()
                .onSuccess { res ->
                    _uiState.update { it.copy(isLoadingStaffActivity = false, staffActivityData = res) }
                    if (showToast) authRepository.emitToast("Staff activity refreshed ✓")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoadingStaffActivity = false, errorMessage = e.message) }
                }
        }
    }

    fun assignStaffResource(userId: String, resourceType: String, resourceId: String, notes: String?) {
        if (userId.isBlank() || resourceId.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Select both a staff member and a target resource.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.assignStaffResource(userId, resourceType, resourceId, notes)
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Resource assigned to staff ✓") }
                    authRepository.emitToast("Resource assigned ✓")
                    loadStaffActivity()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun revokeStaffResource(assignmentId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.revokeStaffResource(assignmentId)
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Assignment revoked ✓") }
                    loadStaffActivity()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    // --- Custom RBAC Roles ---
    fun loadRbac(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRbac = true, errorMessage = null) }
            adminRepository.getAdminRbac()
                .onSuccess { res ->
                    _uiState.update { it.copy(isLoadingRbac = false, rbacData = res) }
                    if (showToast) authRepository.emitToast("RBAC roles refreshed ✓")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoadingRbac = false, errorMessage = e.message) }
                }
        }
    }

    fun createCustomRole(
        roleKey: String,
        displayName: String,
        description: String,
        permissions: List<String>,
        onDone: () -> Unit
    ) {
        val cleanKey = roleKey.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_")
        if (cleanKey.length < 3 || displayName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Role key (min 3 chars) and display name are required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.createCustomRole(cleanKey, displayName.trim(), description.trim(), permissions)
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Custom role '$displayName' created ✓") }
                    authRepository.emitToast("Custom role created ✓")
                    onDone()
                    loadRbac()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun deleteCustomRole(roleKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.deleteCustomRole(roleKey)
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Custom role '$roleKey' deleted.") }
                    loadRbac()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun assignOrRevokeCustomRole(userId: String, roleKey: String, assign: Boolean) {
        if (userId.isBlank() || roleKey.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Select a user and a custom role.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.assignOrRevokeCustomRole(userId, roleKey, assign)
                .onSuccess {
                    val verb = if (assign) "assigned" else "revoked"
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Role '$roleKey' $verb ✓") }
                    authRepository.emitToast("Role $verb ✓")
                    loadRbac()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    // --- Enterprise Announcements ---
    fun loadAnnouncements(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAnnouncements = true, errorMessage = null) }
            adminRepository.getAdminAnnouncements()
                .onSuccess { res ->
                    _uiState.update { it.copy(isLoadingAnnouncements = false, announcementsData = res) }
                    if (showToast) authRepository.emitToast("Announcements synced ✓")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoadingAnnouncements = false, errorMessage = e.message) }
                }
        }
    }

    fun publishAdvancedAnnouncement(
        title: String,
        content: String,
        targetScope: String,
        courseId: String?,
        priority: String,
        durationPreset: String,
        isPinned: Boolean,
        onDone: () -> Unit
    ) {
        if (title.isBlank() || content.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title and message content are required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.publishAnnouncement(
                title = title.trim(),
                content = content.trim(),
                targetScope = targetScope,
                courseId = courseId,
                priority = priority,
                durationPreset = durationPreset,
                isPinned = isPinned
            )
                .onSuccess { count ->
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "Announcement published • Notified $count user(s) ✓") }
                    authRepository.emitToast("Broadcast sent ✓")
                    onDone()
                    loadAnnouncements()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }

    fun performAnnouncementAction(action: String, id: String, label: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            adminRepository.performAnnouncementAction(action, id)
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false, bannerMessage = "$label ✓") }
                    authRepository.emitToast("$label ✓")
                    loadAnnouncements()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isMutating = false, errorMessage = e.message) }
                }
        }
    }
}

// ============================================================================
// 1. 1-CLICK APP UPDATES CONTROL TAB (Super Admin)
// ============================================================================
fun LazyListScope.adminUpdatesControlSection(
    state: EnterpriseAdminUiState,
    viewModel: EnterpriseAdminViewModel,
    glass: GlassColors
) {
    item {
        LaunchedEffect(Unit) {
            if (state.updatesData == null && !state.isLoadingUpdates) {
                viewModel.loadUpdates()
            }
        }
        val data = state.updatesData
        val gh = data?.githubStatus
        val activeAndroid = data?.activeAndroidRelease
        val activeMode = activeAndroid?.updateMode ?: if (gh?.release?.hasMandatoryTag == true) "mandatory" else "normal"
        var reasonText by remember(activeAndroid?.mandatoryReason) {
            mutableStateOf(activeAndroid?.mandatoryReason.orEmpty())
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.bannerMessage?.let { GlassBadge(it, CourseHubPalette.AuroraLime) }
            state.errorMessage?.let { GlassBadge(it, CourseHubPalette.AuroraCoral) }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("1-Click Android Update Control", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text(
                                if (gh?.configured == true) "Private GitHub Connected (${gh.repo})"
                                else "Set GITHUB_TOKEN in Vercel to enable auto-sync",
                                fontSize = 11.sp,
                                color = if (gh?.configured == true) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraAmber
                            )
                        }
                        AnimatedRefreshButton(
                            isRefreshing = state.isLoadingUpdates,
                            onClick = { viewModel.loadUpdates(showToast = true) }
                        )
                    }

                    gh?.release?.let { rel ->
                        Text(
                            "GitHub Latest: ${rel.tagName} • ${rel.assetName ?: "No APK"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        val isNormal = activeMode == "normal"
                        LiquidGlassCard(
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(12.dp),
                            onClick = { if (!state.isMutating) viewModel.switchAndroidUpdateMode("normal", null) },
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (isNormal) Modifier.border(1.5.dp, CourseHubPalette.AuroraMint, RoundedCornerShape(16.dp))
                                    else Modifier
                                )
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Normal Update", fontWeight = FontWeight.Bold, color = if (isNormal) CourseHubPalette.AuroraMint else glass.textPrimary)
                                Text(if (isNormal) "ACTIVE" else "Tap to enable", fontSize = 11.sp, color = glass.textSecondary)
                            }
                        }

                        val isMandatory = activeMode == "mandatory"
                        LiquidGlassCard(
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(12.dp),
                            onClick = { if (!state.isMutating) viewModel.switchAndroidUpdateMode("mandatory", reasonText) },
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (isMandatory) Modifier.border(1.5.dp, CourseHubPalette.AuroraCoral, RoundedCornerShape(16.dp))
                                    else Modifier
                                )
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Mandatory", fontWeight = FontWeight.Bold, color = if (isMandatory) CourseHubPalette.AuroraCoral else glass.textPrimary)
                                Text(if (isMandatory) "ACTIVE (FORCED)" else "Tap to force", fontSize = 11.sp, color = glass.textSecondary)
                            }
                        }
                    }

                    GlassTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = "Mandatory Reason Message (optional)"
                    )

                    PearlPrimaryButton(
                        text = "Sync Latest Release from GitHub",
                        loading = state.isMutating,
                        icon = Icons.Rounded.Sync,
                        onClick = { viewModel.syncGithubRelease(reasonText) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    data?.adoptionSummary?.let { stats ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GlassBadge("Verified: ${stats.verified}", CourseHubPalette.AuroraLime)
                            GlassBadge("Pending: ${stats.pending}", CourseHubPalette.AuroraAmber)
                            GlassBadge("Failed: ${stats.failed}", CourseHubPalette.AuroraCoral)
                        }
                    }
                }
            }
        }
    }

    val releases = state.updatesData?.releases.orEmpty()
    items(releases, key = { it.id }) { rel ->
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${rel.platform.uppercase()} v${rel.versionNumber} (Build ${rel.buildNumber})",
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                    GlassBadge(
                        text = "${rel.status.uppercase()} • ${rel.updateMode.uppercase()}",
                        color = if (rel.updateMode == "mandatory") CourseHubPalette.AuroraCoral else glass.accentPrimary
                    )
                }
                Text(rel.releaseTitle, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rel.status != "published") {
                        TextButton(onClick = { viewModel.changeReleaseStatus(rel.id, "published") }) {
                            Text("Publish", color = CourseHubPalette.AuroraLime)
                        }
                    } else {
                        TextButton(onClick = { viewModel.changeReleaseStatus(rel.id, "disabled") }) {
                            Text("Disable", color = CourseHubPalette.AuroraAmber)
                        }
                        TextButton(onClick = { viewModel.rollbackRelease(rel.id) }) {
                            Text("Rollback", color = CourseHubPalette.AuroraCoral)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. LIVE STAFF ACTIVITY & RESOURCE ASSIGNMENTS TAB
// ============================================================================
fun LazyListScope.adminStaffActivitySection(
    state: EnterpriseAdminUiState,
    viewModel: EnterpriseAdminViewModel,
    glass: GlassColors
) {
    item {
        LaunchedEffect(Unit) {
            if (state.staffActivityData == null && !state.isLoadingStaffActivity) {
                viewModel.loadStaffActivity()
            }
        }
        val staffList = state.staffActivityData?.staff.orEmpty()
        val courses = state.staffActivityData?.courses.orEmpty()
        var selectedStaff by remember(staffList) { mutableStateOf(staffList.firstOrNull()) }
        var selectedCourse by remember(courses) { mutableStateOf(courses.firstOrNull()) }
        var assignmentNote by remember { mutableStateOf("") }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.bannerMessage?.let { GlassBadge(it, CourseHubPalette.AuroraLime) }
            state.errorMessage?.let { GlassBadge(it, CourseHubPalette.AuroraCoral) }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text("Live Staff Activity & Presence", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        val online = staffList.count { it.presenceStatus == "online" }
                        val idle = staffList.count { it.presenceStatus == "idle" }
                        Text("$online Online • $idle Idle • ${staffList.size} Total Staff", fontSize = 12.sp, color = glass.textSecondary)
                    }
                    AnimatedRefreshButton(
                        isRefreshing = state.isLoadingStaffActivity,
                        onClick = { viewModel.loadStaffActivity(showToast = true) }
                    )
                }
            }

            if (staffList.isNotEmpty() && courses.isNotEmpty()) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Assign Course Scope to Staff", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        GlassDropdownSelector(
                            label = "Staff Member",
                            items = staffList,
                            selectedItem = selectedStaff,
                            itemLabel = { "${it.fullName.ifBlank { it.email }} (${it.presenceStatus.uppercase()})" },
                            onSelect = { selectedStaff = it }
                        )
                        GlassDropdownSelector(
                            label = "Target Course",
                            items = courses,
                            selectedItem = selectedCourse,
                            itemLabel = { it.title },
                            onSelect = { selectedCourse = it }
                        )
                        GlassTextField(assignmentNote, { assignmentNote = it }, "Scope Note (optional)")
                        PearlPrimaryButton(
                            text = "Assign Course to Staff",
                            loading = state.isMutating,
                            icon = Icons.Rounded.AssignmentInd,
                            onClick = {
                                viewModel.assignStaffResource(
                                    userId = selectedStaff?.id.orEmpty(),
                                    resourceType = "course",
                                    resourceId = selectedCourse?.id.orEmpty(),
                                    notes = assignmentNote
                                )
                                assignmentNote = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    val staffMembers = state.staffActivityData?.staff.orEmpty()
    items(staffMembers, key = { it.id }) { member ->
        val statusColor = when (member.presenceStatus) {
            "online" -> CourseHubPalette.AuroraLime
            "idle" -> CourseHubPalette.AuroraAmber
            else -> glass.textSecondary
        }
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(member.fullName.ifBlank { member.email }, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    }
                    GlassBadge(member.presenceStatus.uppercase(), statusColor)
                }
                Text(
                    "${member.roles.joinToString(", ").ifBlank { "staff" }} • ${member.deviceLabel ?: "Unknown device"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
                Text(
                    "Active Route: ${member.activeRoute ?: "—"} • Last Active: ${PresenceTimeFormatter.formatRelativeTime(member.lastActiveAt)}",
                    fontSize = 11.sp,
                    color = glass.textSecondary
                )
            }
        }
    }

    val assignments = state.staffActivityData?.resourceAssignments.orEmpty()
    if (assignments.isNotEmpty()) {
        item {
            Text("Scoped Staff Assignments (${assignments.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
        }
        items(assignments, key = { it.id }) { asgn ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${asgn.resourceType.uppercase()} • ${asgn.resourceId.take(8)}", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                        asgn.notes?.let { Text(it, fontSize = 11.sp, color = glass.textSecondary) }
                    }
                    TextButton(onClick = { viewModel.revokeStaffResource(asgn.id) }) {
                        Text("Revoke", color = CourseHubPalette.AuroraCoral)
                    }
                }
            }
        }
    }
}

// ============================================================================
// 3. ADVANCED CUSTOM RBAC ROLES TAB
// ============================================================================
fun LazyListScope.adminCustomRolesSection(
    state: EnterpriseAdminUiState,
    viewModel: EnterpriseAdminViewModel,
    glass: GlassColors
) {
    item {
        LaunchedEffect(Unit) {
            if (state.rbacData == null && !state.isLoadingRbac) {
                viewModel.loadRbac()
            }
        }
        val rbac = state.rbacData
        var newRoleKey by remember { mutableStateOf("") }
        var newRoleName by remember { mutableStateOf("") }
        var newRoleDesc by remember { mutableStateOf("") }
        val selectedPerms = remember { mutableStateListOf<String>() }

        val customRoles = rbac?.roles?.filter { it.isCustom }.orEmpty()
        val users = rbac?.users.orEmpty()
        var assignUser by remember(users) { mutableStateOf(users.firstOrNull()) }
        var assignRole by remember(customRoles) { mutableStateOf(customRoles.firstOrNull()) }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.bannerMessage?.let { GlassBadge(it, CourseHubPalette.AuroraLime) }
            state.errorMessage?.let { GlassBadge(it, CourseHubPalette.AuroraCoral) }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create Custom RBAC Role", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        AnimatedRefreshButton(
                            isRefreshing = state.isLoadingRbac,
                            onClick = { viewModel.loadRbac(showToast = true) }
                        )
                    }
                    GlassTextField(newRoleKey, { newRoleKey = it }, "Role Key (e.g. content_reviewer)")
                    GlassTextField(newRoleName, { newRoleName = it }, "Display Name (e.g. Content Reviewer)")
                    GlassTextField(newRoleDesc, { newRoleDesc = it }, "Description")

                    val catalog = rbac?.catalog.orEmpty()
                    if (catalog.isNotEmpty()) {
                        Text("Tap Permissions (${selectedPerms.size} selected)", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(catalog.take(30), key = { it.key }) { perm ->
                                val picked = perm.key in selectedPerms
                                GlassBadge(
                                    text = if (picked) "✓ ${perm.label}" else perm.label,
                                    color = if (picked) glass.accentPrimary else glass.textSecondary,
                                    modifier = Modifier.clickable {
                                        if (picked) selectedPerms.remove(perm.key) else selectedPerms.add(perm.key)
                                    }
                                )
                            }
                        }
                    }

                    PearlPrimaryButton(
                        text = "Create Custom Role",
                        loading = state.isMutating,
                        icon = Icons.Rounded.Security,
                        onClick = {
                            viewModel.createCustomRole(newRoleKey, newRoleName, newRoleDesc, selectedPerms.toList()) {
                                newRoleKey = ""; newRoleName = ""; newRoleDesc = ""; selectedPerms.clear()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (customRoles.isNotEmpty() && users.isNotEmpty()) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Assign / Revoke Custom Role", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        GlassDropdownSelector(
                            label = "Select User",
                            items = users,
                            selectedItem = assignUser,
                            itemLabel = { "${it.fullName.ifBlank { it.email }} (${it.customRoles.joinToString(", ").ifBlank { "no custom role" }})" },
                            onSelect = { assignUser = it }
                        )
                        GlassDropdownSelector(
                            label = "Custom Role",
                            items = customRoles,
                            selectedItem = assignRole,
                            itemLabel = { "${it.displayName} (${it.roleKey})" },
                            onSelect = { assignRole = it }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PearlPrimaryButton(
                                text = "Assign",
                                loading = state.isMutating,
                                onClick = {
                                    viewModel.assignOrRevokeCustomRole(
                                        assignUser?.id.orEmpty(),
                                        assignRole?.roleKey.orEmpty(),
                                        assign = true
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    viewModel.assignOrRevokeCustomRole(
                                        assignUser?.id.orEmpty(),
                                        assignRole?.roleKey.orEmpty(),
                                        assign = false
                                    )
                                },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Text("Revoke", color = CourseHubPalette.AuroraCoral)
                            }
                        }
                    }
                }
            }
        }
    }

    val roles = state.rbacData?.roles.orEmpty()
    items(roles, key = { it.roleKey }) { role ->
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${role.displayName} (${role.roleKey})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    Text(
                        "${role.permissions.size} permissions • ${if (role.isCustom) "Custom Role" else "System Built-in"}",
                        fontSize = 11.sp,
                        color = glass.textSecondary
                    )
                }
                if (role.isCustom) {
                    TextButton(onClick = { viewModel.deleteCustomRole(role.roleKey) }) {
                        Text("Delete", color = CourseHubPalette.AuroraCoral)
                    }
                } else {
                    GlassBadge("SYSTEM", glass.accentPrimary)
                }
            }
        }
    }
}

// ============================================================================
// 4. ENTERPRISE ANNOUNCEMENTS LIFECYCLE & ANALYTICS TAB
// ============================================================================
fun LazyListScope.adminEnterpriseAnnouncementsSection(
    courses: List<CourseDto>,
    state: EnterpriseAdminUiState,
    viewModel: EnterpriseAdminViewModel,
    glass: GlassColors
) {
    item {
        LaunchedEffect(Unit) {
            if (state.announcementsData == null && !state.isLoadingAnnouncements) {
                viewModel.loadAnnouncements()
            }
        }
        var annTitle by remember { mutableStateOf("") }
        var annBody by remember { mutableStateOf("") }
        var targetCourse by remember { mutableStateOf<CourseDto?>(null) }
        var priority by remember { mutableStateOf("normal") }
        var durationPreset by remember { mutableStateOf("indefinite") }
        var isPinned by remember { mutableStateOf(false) }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.bannerMessage?.let { GlassBadge(it, CourseHubPalette.AuroraLime) }
            state.errorMessage?.let { GlassBadge(it, CourseHubPalette.AuroraCoral) }

            state.announcementsData?.analytics?.let { stats ->
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Announcement Analytics", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                            Text(
                                "Active: ${stats.active} • Views: ${stats.totalViews} • Readers: ${stats.totalUniqueReaders}",
                                fontSize = 12.sp,
                                color = glass.textSecondary
                            )
                        }
                        AnimatedRefreshButton(
                            isRefreshing = state.isLoadingAnnouncements,
                            onClick = { viewModel.loadAnnouncements(showToast = true) }
                        )
                    }
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Publish Enterprise Announcement", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    GlassDropdownSelector(
                        label = "Target Audience",
                        items = listOf<CourseDto?>(null) + courses,
                        selectedItem = targetCourse,
                        itemLabel = { it?.title ?: "All Active Users (Global)" },
                        onSelect = { targetCourse = it }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("normal", "important", "urgent").forEach { p ->
                            val picked = priority == p
                            GlassBadge(
                                text = p.uppercase(),
                                color = when {
                                    !picked -> glass.textSecondary
                                    p == "urgent" -> CourseHubPalette.AuroraCoral
                                    p == "important" -> CourseHubPalette.AuroraAmber
                                    else -> glass.accentPrimary
                                },
                                modifier = Modifier.clickable { priority = p }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(
                                "indefinite" to "No Expiry",
                                "6h" to "6 Hours",
                                "24h" to "24 Hours",
                                "3d" to "3 Days",
                                "7d" to "7 Days"
                            )
                        ) { (wire, label) ->
                            GlassBadge(
                                text = label,
                                color = if (durationPreset == wire) glass.accentPrimary else glass.textSecondary,
                                modifier = Modifier.clickable { durationPreset = wire }
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pin to Top of Student Dashboard", style = MaterialTheme.typography.bodyMedium, color = glass.textPrimary)
                        LiquidDropletSwitch(checked = isPinned, onCheckedChange = { isPinned = it })
                    }
                    GlassTextField(annTitle, { annTitle = it }, "Announcement Title")
                    GlassTextField(annBody, { annBody = it }, "Message Content", singleLine = false)
                    PearlPrimaryButton(
                        text = "Broadcast Announcement",
                        loading = state.isMutating,
                        icon = Icons.Rounded.Campaign,
                        onClick = {
                            viewModel.publishAdvancedAnnouncement(
                                title = annTitle,
                                content = annBody,
                                targetScope = if (targetCourse == null) "all" else "course",
                                courseId = targetCourse?.id,
                                priority = priority,
                                durationPreset = durationPreset,
                                isPinned = isPinned
                            ) {
                                annTitle = ""; annBody = ""; isPinned = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    val list = state.announcementsData?.announcements.orEmpty()
    items(list, key = { it.id }) { ann ->
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = (if (ann.isPinned) "📌 " else "") + ann.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    GlassBadge(
                        text = "${ann.priority.uppercase()} • ${ann.status.uppercase()}",
                        color = if (ann.priority == "urgent") CourseHubPalette.AuroraCoral else glass.accentPrimary
                    )
                }
                Text(ann.content, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text("Views: ${ann.viewCount} • Unique Readers: ${ann.uniqueReaderCount}", fontSize = 11.sp, color = glass.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.performAnnouncementAction("toggle_pin", ann.id, if (ann.isPinned) "Unpinned" else "Pinned") }) {
                        Text(if (ann.isPinned) "Unpin" else "Pin", color = glass.accentPrimary)
                    }
                    if (ann.status != "active") {
                        TextButton(onClick = { viewModel.performAnnouncementAction("publish_now", ann.id, "Published live") }) {
                            Text("Publish", color = CourseHubPalette.AuroraLime)
                        }
                    } else {
                        TextButton(onClick = { viewModel.performAnnouncementAction("archive", ann.id, "Archived") }) {
                            Text("Archive", color = CourseHubPalette.AuroraAmber)
                        }
                    }
                    TextButton(onClick = { viewModel.performAnnouncementAction("delete", ann.id, "Deleted") }) {
                        Text("Delete", color = CourseHubPalette.AuroraCoral)
                    }
                }
            }
        }
    }
}
