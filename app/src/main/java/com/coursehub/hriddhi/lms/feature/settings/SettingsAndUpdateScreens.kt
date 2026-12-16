package com.coursehub.hriddhi.lms.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.designsystem.water.WaterQualityPreset
import com.coursehub.hriddhi.lms.core.preferences.AppPreferencesState
import com.coursehub.hriddhi.lms.core.preferences.GlassAccentTint
import com.coursehub.hriddhi.lms.core.preferences.GlassUiStyle
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
import com.coursehub.hriddhi.lms.core.updater.*
import com.coursehub.hriddhi.lms.data.model.AppRole
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val documentRepository: DocumentRepository,
    private val preferences: UserPreferences,
    val updateManager: AppUpdateManager
) : ViewModel() {

    val session = authRepository.sessionState
    val prefs: StateFlow<AppPreferencesState> = preferences.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState?>(null)
    val downloadState: StateFlow<UpdateDownloadState?> = _downloadState.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateMessage = MutableStateFlow<Pair<String, Boolean>?>(null)
    val updateMessage: StateFlow<Pair<String, Boolean>?> = _updateMessage.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _cacheSizeMb = MutableStateFlow("0.00 MB")
    val cacheSizeMb: StateFlow<String> = _cacheSizeMb.asStateFlow()

    @Volatile
    private var lastSilentUpdateCheckMs: Long = 0L

    init {
        refreshCacheSize()
    }

    fun emitCopiedToast(label: String) {
        authRepository.emitToast("$label copied ✓")
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = documentRepository.getCacheSizeBytes()
            val mb = bytes / (1024.0 * 1024.0)
            _cacheSizeMb.value = String.format("%.2f MB", mb)
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            documentRepository.clearAllLocalCaches()
            refreshCacheSize()
            _status.value = "Preview cache cleared."
            authRepository.emitToast("Preview cache cleared ✓")
        }
    }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { preferences.setDarkTheme(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setHapticsEnabled(enabled) }
    fun setReducedMotion(enabled: Boolean) = viewModelScope.launch { preferences.setReducedMotion(enabled) }
    fun setPrivacyBlur(enabled: Boolean) = viewModelScope.launch { preferences.setPrivacyBlurEnabled(enabled) }
    fun setAccentTint(wire: String) = viewModelScope.launch { preferences.setAccentTint(wire) }
    fun setUiStyle(wire: String) = viewModelScope.launch { preferences.setUiStyle(wire) }
    fun setWaterQuality(wire: String) = viewModelScope.launch { preferences.setWaterQuality(wire) }
    fun setPushMessages(enabled: Boolean) = viewModelScope.launch { preferences.setPushMessagesEnabled(enabled) }
    fun setPushAnnouncements(enabled: Boolean) = viewModelScope.launch { preferences.setPushAnnouncementsEnabled(enabled) }

    fun saveProfile(fullName: String, phone: String, bio: String, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            authRepository.updateProfileDetails(fullName, phone, bio)
                .onSuccess {
                    _status.value = "Profile updated."
                    authRepository.emitToast("Profile saved ✓")
                    onSaved()
                }
                .onFailure {
                    _status.value = it.message
                    authRepository.emitToast(it.message ?: "Update failed", isError = true)
                }
        }
    }

    fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        if (_isCheckingUpdate.value) return
        // Egress optimization: throttle silent background update checks to once every 30 minutes
        val now = System.currentTimeMillis()
        if (silentIfUpToDate && now - lastSilentUpdateCheckMs < 30 * 60_000L) return
        if (silentIfUpToDate) lastSilentUpdateCheckMs = now

        viewModelScope.launch {
            _isCheckingUpdate.value = true
            if (!silentIfUpToDate) {
                _updateMessage.value = "Checking for updates..." to false
            }
            updateManager.checkForUpdate()
                .onSuccess { info ->
                    _availableUpdate.value = info
                    if (info != null) {
                        _updateMessage.value = "Update v${info.versionName} found!" to false
                        if (info.isMandatory || !silentIfUpToDate) {
                            _showUpdateDialog.value = true
                        }
                    } else {
                        _showUpdateDialog.value = false
                        _downloadState.value = null
                        updateManager.reportUpdateEvent("verify_installed")
                        if (!silentIfUpToDate) {
                            val msg = "You are already on the latest version (v${AppConfig.versionName})."
                            _updateMessage.value = msg to false
                            authRepository.emitToast(msg)
                        }
                    }
                }
                .onFailure { e ->
                    if (!silentIfUpToDate) {
                        val msg = e.message ?: "Could not reach update server."
                        _updateMessage.value = msg to true
                        authRepository.emitToast(msg, isError = true)
                    }
                }
            _isCheckingUpdate.value = false
        }
    }

    fun openUpdateDialog() {
        if (_availableUpdate.value != null) {
            _showUpdateDialog.value = true
        }
    }

    fun startUpdateDownload(update: AppUpdateInfo) {
        viewModelScope.launch {
            updateManager.reportUpdateEvent("downloading")
            updateManager.downloadAndVerifyApk(update).collect { st ->
                _downloadState.value = st
                if (st is UpdateDownloadState.Error) {
                    updateManager.reportUpdateEvent("failed", st.message)
                }
            }
        }
    }

    fun dismissOptionalUpdate() {
        if (_availableUpdate.value?.isMandatory != true) {
            _showUpdateDialog.value = false
        }
    }

    fun signOut() = viewModelScope.launch { authRepository.signOut() }
}

private fun formatRolesDisplay(roles: Set<AppRole>): String {
    val ordered = listOf(
        AppRole.STUDENT to "Student",
        AppRole.SUPER_ADMIN to "Super Admin",
        AppRole.ADMIN to "Admin",
        AppRole.COURSE_MANAGER to "Course Manager",
        AppRole.MODERATOR to "Moderator",
        AppRole.SUPPORT_STAFF to "Support Staff"
    )
    val labels = ordered.filter { it.first in roles }.map { it.second }
    return labels.ifEmpty { listOf("Student") }.joinToString(", ")
}

/**
 * Main Settings Screen — iOS-style grouped list matching 70815.png.
 */
@Composable
fun SettingsScreen(
    onOpenProfile: () -> Unit = {},
    onOpenRoles: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val cacheSize by viewModel.cacheSizeMb.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val updateMessage by viewModel.updateMessage.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()

    val profile = session?.profile
    val displayName = profile?.fullName?.ifBlank { profile.email } ?: "Course Hub Learner"
    val displayEmail = profile?.email.orEmpty()
    val shortStudentId = (session?.userId ?: "").take(8).uppercase().ifBlank { "—" }
    val rolesSummary = remember(session?.roles) {
        formatRolesDisplay(session?.roles ?: setOf(AppRole.STUDENT))
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = glass.textPrimary,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        // Profile Card (Tap -> Profile edit screen)
        item {
            SageGroupedCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            onOpenProfile()
                        }
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    SageInitialsAvatar(initials = displayName, size = 54.dp, cornerRadius = 16.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = LucideIcons.ChevronRight,
                        contentDescription = "Edit profile",
                        tint = glass.textSecondary.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // ACCOUNT section
        item { SageSectionLabel("Account") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.IdCard,
                    title = "Student ID",
                    trailingText = shortStudentId,
                    onClick = {
                        runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Student ID", shortStudentId))
                            viewModel.emitCopiedToast("Student ID")
                        }
                    }
                )
                SageGroupDivider()
                SageSettingsRow(
                    icon = LucideIcons.BadgeCheck,
                    title = "Roles",
                    trailingText = rolesSummary,
                    showChevron = true,
                    onClick = onOpenRoles
                )
            }
        }

        // PREFERENCES section
        item { SageSectionLabel("Preferences") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.Layers,
                    title = "Appearance & Feedback",
                    subtitle = "Theme, haptics, motion, privacy blur",
                    showChevron = true,
                    onClick = onOpenAppearance
                )
            }
        }

        // NOTIFICATIONS section
        item { SageSectionLabel("Notifications") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.Bell,
                    title = "Message Push Notifications",
                    trailingContent = {
                        LiquidDropletSwitch(
                            checked = prefs.pushMessagesEnabled,
                            onCheckedChange = viewModel::setPushMessages
                        )
                    }
                )
                SageGroupDivider()
                SageSettingsRow(
                    icon = LucideIcons.Megaphone,
                    title = "Announcement Notifications",
                    trailingContent = {
                        LiquidDropletSwitch(
                            checked = prefs.pushAnnouncementsEnabled,
                            onCheckedChange = viewModel::setPushAnnouncements
                        )
                    }
                )
            }
        }

        // SUPPORT section
        item { SageSectionLabel("Support") }
        item {
            val email = session?.settings?.contactEmail ?: "accccssss09@gmail.com"
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.Headset,
                    title = "Support & Enrollment Desk",
                    subtitle = "Email Support Desk",
                    showChevron = true,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
                        }
                    }
                )
            }
        }

        // APP section
        item { SageSectionLabel("App") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.HardDrive,
                    title = "Protected Preview Cache",
                    subtitle = "Using $cacheSize in private storage",
                    trailingContent = {
                        Text(
                            text = "Clear Cache",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    viewModel.clearCache()
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                )
                SageGroupDivider()
                SageSettingsRow(
                    icon = LucideIcons.Download,
                    title = "Application Updates",
                    subtitle = "Installed: v${AppConfig.versionName} (Build ${AppConfig.versionCode})",
                    trailingContent = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (glass.isDark) Color(0x24B7CEC2) else glass.glassBorder.copy(alpha = 0.35f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Verified APK",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = glass.textPrimary
                            )
                        }
                    }
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
                ) {
                    Button(
                        onClick = {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            viewModel.checkForUpdates(silentIfUpToDate = false)
                        },
                        enabled = !isCheckingUpdate,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CourseHubPalette.SageSoft,
                            contentColor = CourseHubPalette.SageBg,
                            disabledContainerColor = CourseHubPalette.SageSoft.copy(alpha = 0.55f),
                            disabledContentColor = CourseHubPalette.SageBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CourseHubPalette.SageBg
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Checking...", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        } else {
                            Icon(
                                imageVector = LucideIcons.RotateCw,
                                contentDescription = null,
                                tint = CourseHubPalette.SageBg,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Check for Updates", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        }
                    }
                    updateMessage?.let { (msg, isError) ->
                        Text(
                            text = msg,
                            fontSize = 12.5.sp,
                            color = if (isError) CourseHubPalette.SageDangerSoft else CourseHubPalette.SageSoft,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        // Sign Out Securely button
        item {
            Spacer(Modifier.height(2.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                    .border(1.dp, glass.glassBorder, RoundedCornerShape(24.dp))
                    .clickable {
                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                        viewModel.signOut()
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.LogOut,
                        contentDescription = null,
                        tint = CourseHubPalette.SageDangerSoft,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "Sign Out Securely",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CourseHubPalette.SageDangerSoft
                    )
                }
            }
        }

        item {
            Text(
                text = "Developed by Hriddhi, owned by Lucifer.",
                fontSize = 12.sp,
                color = glass.textSecondary.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp)
            )
        }
    }
}

/**
 * Settings Sub-Screen 1: Profile (matches 70812.png)
 */
@Composable
fun ProfileEditScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    val profile = session?.profile

    var fullName by remember(profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var isSaving by remember { mutableStateOf(false) }

    val rolesSummary = remember(session?.roles) {
        formatRolesDisplay(session?.roles ?: setOf(AppRole.STUDENT))
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().imePadding()
    ) {
        item { SageSubScreenHeader(title = "Profile", onBack = onBack) }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) {
                SageInitialsAvatar(
                    initials = fullName.ifBlank { profile?.email ?: "CH" },
                    size = 68.dp,
                    cornerRadius = 20.dp
                )
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = profile?.email.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                    Text(
                        text = rolesSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }
        }

        item {
            SageLabeledField(
                label = "Full Name",
                value = fullName,
                onValueChange = { fullName = it },
                placeholder = "Full Name"
            )
        }
        item {
            SageLabeledField(
                label = "Phone Number",
                value = phone,
                onValueChange = { phone = it },
                placeholder = "Phone Number"
            )
        }
        item {
            SageLabeledField(
                label = "Bio",
                value = bio,
                onValueChange = { bio = it },
                placeholder = "Bio",
                singleLine = false,
                minLines = 3,
                maxLines = 5
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                    isSaving = true
                    viewModel.saveProfile(fullName, phone, bio) {
                        isSaving = false
                    }
                },
                enabled = !isSaving && fullName.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CourseHubPalette.SageText,
                    contentColor = CourseHubPalette.SageBg
                ),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text(
                    text = if (isSaving) "Saving..." else "Save Profile",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Settings Sub-Screen 2: Roles (matches 70813.png — includes Admin page row for admins only!)
 */
@Composable
fun RolesScreen(
    onBack: () -> Unit,
    onOpenAdminPage: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsState()
    val roles = session?.roles ?: setOf(AppRole.STUDENT)

    val orderedRoles = listOf(
        AppRole.STUDENT to ("Student" to LucideIcons.GraduationCap),
        AppRole.SUPER_ADMIN to ("Super Admin" to LucideIcons.ShieldUser),
        AppRole.ADMIN to ("Admin" to LucideIcons.ShieldUser),
        AppRole.COURSE_MANAGER to ("Course Manager" to LucideIcons.ShieldUser),
        AppRole.MODERATOR to ("Moderator" to LucideIcons.ShieldUser),
        AppRole.SUPPORT_STAFF to ("Support Staff" to LucideIcons.Headset)
    ).filter { it.first in roles }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { SageSubScreenHeader(title = "Roles", onBack = onBack) }

        item { SageSectionLabel("Your Roles") }
        item {
            SageGroupedCard {
                orderedRoles.forEachIndexed { idx, (_, meta) ->
                    val (label, icon) = meta
                    SageSettingsRow(
                        icon = icon,
                        title = label
                    )
                    if (idx < orderedRoles.lastIndex) {
                        SageGroupDivider()
                    }
                }
            }
        }

        if (session?.isAdmin == true) {
            item { SageSectionLabel("Admin") }
            item {
                SageGroupedCard {
                    SageSettingsRow(
                        icon = LucideIcons.ShieldUser,
                        title = "Admin page",
                        showChevron = true,
                        onClick = onOpenAdminPage
                    )
                }
            }
        }
    }
}

/**
 * Settings Sub-Screen 3: Appearance & Feedback (matches 70816.png)
 */
@Composable
fun AppearanceAndFeedbackScreen(
    onBack: () -> Unit,
    onOpenThemeStyle: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.prefs.collectAsState()
    val currentStyle = remember(prefs.uiStyle) { GlassUiStyle.fromWire(prefs.uiStyle) }
    val currentTint = remember(prefs.accentTint) { GlassAccentTint.fromWire(prefs.accentTint) }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { SageSubScreenHeader(title = "Appearance & Feedback", onBack = onBack) }

        item { SageSectionLabel("Appearance") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.Moon,
                    title = "Dark Liquid Glass Theme",
                    trailingContent = {
                        LiquidDropletSwitch(
                            checked = prefs.darkTheme,
                            onCheckedChange = viewModel::setDarkTheme
                        )
                    }
                )
                SageGroupDivider()
                SageSettingsRow(
                    icon = LucideIcons.Layers,
                    title = "Liquid Glass UI Theme Style",
                    subtitle = currentStyle.label,
                    showChevron = true,
                    onClick = onOpenThemeStyle
                )
                SageGroupDivider()
                SageSettingsRow(
                    icon = LucideIcons.Droplet,
                    title = "Liquid Glass Accent Tint",
                    subtitle = currentTint.label,
                    showChevron = true,
                    onClick = onOpenThemeStyle
                )
            }
        }

        item { SageSectionLabel("Motion & Feedback") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.Vibrate,
                    title = "Haptic Feedback",
                    trailingContent = {
                        LiquidDropletSwitch(
                            checked = prefs.hapticsEnabled,
                            onCheckedChange = viewModel::setHapticsEnabled
                        )
                    }
                )
                SageGroupDivider()
                SageSettingsRow(
                    icon = LucideIcons.AlignLeft,
                    title = "Reduced Motion",
                    trailingContent = {
                        LiquidDropletSwitch(
                            checked = prefs.reducedMotion,
                            onCheckedChange = viewModel::setReducedMotion
                        )
                    }
                )
            }
        }

        item { SageSectionLabel("Privacy") }
        item {
            SageGroupedCard {
                SageSettingsRow(
                    icon = LucideIcons.Eye,
                    title = "Privacy Blur",
                    subtitle = "Mask statistics",
                    trailingContent = {
                        LiquidDropletSwitch(
                            checked = prefs.privacyBlurEnabled,
                            onCheckedChange = viewModel::setPrivacyBlur
                        )
                    }
                )
            }
        }
    }
}

/**
 * Settings Sub-Screen 4: Glass UI Theme Style (matches 70817.png)
 */
@Composable
fun ThemeStylePickerScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.prefs.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    val selectedStyle = GlassUiStyle.fromWire(prefs.uiStyle)

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { SageSubScreenHeader(title = "Glass UI Theme Style", onBack = onBack) }

        items(GlassUiStyle.entries, key = { it.wire }) { styleOption ->
            val isSelected = selectedStyle == styleOption
            val swatchColors = when (styleOption) {
                GlassUiStyle.SAGE_FROSTED -> listOf(
                    CourseHubPalette.SageBg,
                    CourseHubPalette.SageSurface,
                    CourseHubPalette.SageSoft
                )
                GlassUiStyle.EMERALD_AURORA -> listOf(
                    CourseHubPalette.EmeraldTopLeft,
                    CourseHubPalette.EmeraldDeepBase,
                    CourseHubPalette.EmeraldChampagne
                )
                GlassUiStyle.DARK_LIQUID_FLUID -> listOf(
                    CourseHubPalette.FluidBackdropTop,
                    CourseHubPalette.FluidBaseDark,
                    CourseHubPalette.FluidSunsetAccent
                )
                GlassUiStyle.WATER_RIPPLE -> listOf(
                    CourseHubPalette.WaterCyan,
                    CourseHubPalette.DeepWater950,
                    CourseHubPalette.WaterViolet
                )
                GlassUiStyle.CLASSIC -> listOf(
                    CourseHubPalette.AuroraAqua,
                    CourseHubPalette.Obsidian950,
                    CourseHubPalette.AuroraViolet
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) CourseHubPalette.SageSoft.copy(alpha = 0.85f) else glass.glassBorder,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable {
                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                        viewModel.setUiStyle(styleOption.wire)
                    }
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(swatchColors))
                        .border(1.dp, glass.glassBorder, RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = styleOption.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                    Text(
                        text = styleOption.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.5.sp,
                        color = glass.textSecondary,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 74.dp, minHeight = 36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isSelected) CourseHubPalette.SageSoft
                            else if (glass.isDark) Color(0x22B7CEC2) else glass.glassBorder.copy(alpha = 0.35f)
                        )
                        .border(
                            1.dp,
                            if (isSelected) Color.Transparent else glass.glassBorder,
                            RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isSelected) "Active" else "Select",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) CourseHubPalette.SageBg else glass.textPrimary
                    )
                }
            }
        }

        if (selectedStyle == GlassUiStyle.WATER_RIPPLE) {
            item { SageSectionLabel("Water Physics Quality") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WaterQualityPreset.entries) { preset ->
                        val active = WaterQualityPreset.fromWire(prefs.waterQuality) == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) CourseHubPalette.SageSoft else if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                                .border(1.dp, if (active) Color.Transparent else glass.glassBorder, RoundedCornerShape(999.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    viewModel.setWaterQuality(preset.wire)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) CourseHubPalette.SageBg else glass.textPrimary
                            )
                        }
                    }
                }
            }
        }

        item { SageSectionLabel("Liquid Glass Accent Tint") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(GlassAccentTint.entries) { tintOption ->
                    val isSelected = prefs.accentTint.equals(tintOption.wire, ignoreCase = true)
                    val dotColor = when (tintOption) {
                        GlassAccentTint.AURORA_AQUA -> CourseHubPalette.SageSoft
                        GlassAccentTint.ROYAL_VIOLET -> CourseHubPalette.AuroraViolet
                        GlassAccentTint.EMERALD_MINT -> CourseHubPalette.AuroraMint
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) CourseHubPalette.SageSoft else glass.glassBorder,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                viewModel.setAccentTint(tintOption.wire)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = tintOption.label,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppUpdateDialog(
    update: AppUpdateInfo,
    downloadState: UpdateDownloadState?,
    updateManager: AppUpdateManager,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val glass = LocalGlassColors.current
    AlertDialog(
        onDismissRequest = { if (!update.isMandatory) onDismiss() },
        title = {
            Text(
                if (update.isMandatory) "Mandatory Update Required" else "Update Available • v${update.versionName}",
                color = glass.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Course Hub v${update.versionName} (Build ${update.versionCode})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                if (update.isMandatory && !update.mandatoryReason.isNullOrBlank()) {
                    Text(update.mandatoryReason, style = MaterialTheme.typography.bodyMedium, color = CourseHubPalette.SageDangerSoft)
                }
                Text(update.releaseNotes.ifBlank { "Performance, security, and UI improvements." }, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { downloadState.percent / 100f },
                            color = CourseHubPalette.SageSoft,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Downloading APK... ${downloadState.percent}%", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                    }
                    is UpdateDownloadState.Verifying -> Text("Verifying SHA-256 checksum & signature...", color = CourseHubPalette.SageSoft)
                    is UpdateDownloadState.ReadyToInstall -> Text("Verified ✓ Tap Install APK below.", color = CourseHubPalette.SageSoft)
                    is UpdateDownloadState.Error -> Text(downloadState.message, color = CourseHubPalette.SageDangerSoft)
                    null -> Unit
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is UpdateDownloadState.ReadyToInstall -> {
                    Button(
                        onClick = {
                            if (!updateManager.canInstallPackages()) {
                                context.startActivity(updateManager.createInstallPermissionIntent())
                            } else {
                                context.startActivity(updateManager.createInstallApkIntent(downloadState.apkFile))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CourseHubPalette.SageSoft, contentColor = CourseHubPalette.SageBg)
                    ) { Text("Install APK") }
                }
                is UpdateDownloadState.Downloading, is UpdateDownloadState.Verifying -> {
                    Button(onClick = {}, enabled = false) { Text("Working...") }
                }
                else -> {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = CourseHubPalette.SageSoft, contentColor = CourseHubPalette.SageBg)
                    ) { Text("Update Now") }
                }
            }
        },
        dismissButton = {
            if (!update.isMandatory) {
                TextButton(onClick = onDismiss) { Text("Later", color = glass.textSecondary) }
            }
        },
        containerColor = glass.baseBg
    )
}

@Composable
fun PersistentUpdateBar(
    update: AppUpdateInfo,
    onUpdateNowClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CourseHubPalette.SageSurface.copy(alpha = 0.94f))
            .border(1.dp, CourseHubPalette.SageCardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = LucideIcons.Download,
                contentDescription = null,
                tint = CourseHubPalette.SageSoft,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = "Update v${update.versionName} Available",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textPrimary
                )
                Text(
                    text = "Tap Update Now to install",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
            }
        }
        Button(
            onClick = onUpdateNowClick,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CourseHubPalette.SageSoft,
                contentColor = CourseHubPalette.SageBg
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text("Update", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }
    }
}

@Composable
fun MandatoryUpdateBlockingScreen(
    update: AppUpdateInfo,
    downloadState: UpdateDownloadState?,
    updateManager: AppUpdateManager,
    onDownload: () -> Unit,
    onRecheck: () -> Unit
) {
    val context = LocalContext.current
    val glass = LocalGlassColors.current

    LiquidAmbientBackground {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp)
        ) {
            SageGroupedCard(cornerRadius = 28.dp) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(22.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.Download,
                        contentDescription = null,
                        tint = CourseHubPalette.SageSoft,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Update Required • v${update.versionName}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = glass.textPrimary
                    )
                    Text(
                        text = update.mandatoryReason?.takeIf { it.isNotBlank() }
                            ?: "A mandatory update is required to continue using Course Hub.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CourseHubPalette.SageDangerSoft,
                        textAlign = TextAlign.Center
                    )
                    if (update.releaseNotes.isNotBlank()) {
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                    when (downloadState) {
                        is UpdateDownloadState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { downloadState.percent / 100f },
                                color = CourseHubPalette.SageSoft,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Downloading verified APK... ${downloadState.percent}%", color = glass.textPrimary)
                        }
                        is UpdateDownloadState.Verifying -> {
                            CircularProgressIndicator(color = CourseHubPalette.SageSoft)
                            Text("Verifying SHA-256 & signing certificate...", color = CourseHubPalette.SageSoft)
                        }
                        is UpdateDownloadState.ReadyToInstall -> {
                            Button(
                                onClick = {
                                    if (!updateManager.canInstallPackages()) {
                                        context.startActivity(updateManager.createInstallPermissionIntent())
                                    } else {
                                        context.startActivity(updateManager.createInstallApkIntent(downloadState.apkFile))
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CourseHubPalette.SageSoft, contentColor = CourseHubPalette.SageBg),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) { Text("Install Verified APK Now", fontWeight = FontWeight.Bold) }
                        }
                        is UpdateDownloadState.Error -> {
                            Text(downloadState.message, color = CourseHubPalette.SageDangerSoft)
                            Button(
                                onClick = onDownload,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CourseHubPalette.SageSoft, contentColor = CourseHubPalette.SageBg),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) { Text("Retry Update Download", fontWeight = FontWeight.Bold) }
                        }
                        null -> {
                            Button(
                                onClick = onDownload,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CourseHubPalette.SageSoft, contentColor = CourseHubPalette.SageBg),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) { Text("Update Now (v${update.versionName})", fontWeight = FontWeight.Bold) }
                        }
                    }
                    TextButton(onClick = onRecheck, modifier = Modifier.fillMaxWidth()) {
                        Text("Recheck Update Status", color = glass.textSecondary)
                    }
                }
            }
        }
    }
}
