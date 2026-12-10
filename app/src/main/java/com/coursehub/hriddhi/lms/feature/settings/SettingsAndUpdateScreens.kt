package com.coursehub.hriddhi.lms.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.preferences.AppPreferencesState
import com.coursehub.hriddhi.lms.core.preferences.GlassAccentTint
import com.coursehub.hriddhi.lms.core.designsystem.water.WaterQualityPreset
import com.coursehub.hriddhi.lms.core.preferences.GlassUiStyle
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
import com.coursehub.hriddhi.lms.core.updater.*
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

    private val _cacheSizeMb = MutableStateFlow("0.0 MB")
    val cacheSizeMb: StateFlow<String> = _cacheSizeMb.asStateFlow()

    init {
        refreshCacheSize()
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
            _status.value = "Offline cache cleared."
            authRepository.emitToast("Offline cache cleared ✓")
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

    fun saveProfile(fullName: String, phone: String, bio: String) {
        viewModelScope.launch {
            authRepository.updateProfileDetails(fullName, phone, bio)
                .onSuccess {
                    _status.value = "Profile updated."
                    authRepository.emitToast("Profile saved ✓")
                }
                .onFailure {
                    _status.value = it.message
                    authRepository.emitToast(it.message ?: "Update failed", isError = true)
                }
        }
    }

    fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            if (!silentIfUpToDate) {
                _updateMessage.value = "Checking GitHub Releases..." to false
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

    /**
     * In Normal Update mode, hides the modal dialog ONLY — NEVER clears `_availableUpdate`,
     * so the persistent Update Now notification bar remains visible across navigation until verified!
     */
    fun dismissOptionalUpdate() {
        if (_availableUpdate.value?.isMandatory != true) {
            _showUpdateDialog.value = false
        }
    }

    fun signOut() = viewModelScope.launch { authRepository.signOut() }
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val updateMessage by viewModel.updateMessage.collectAsState()
    val status by viewModel.status.collectAsState()
    val cacheSize by viewModel.cacheSizeMb.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    val profile = session?.profile

    var fullName by remember(profile) { mutableStateOf(profile?.fullName.orEmpty()) }
    var phone by remember(profile) { mutableStateOf(profile?.phone.orEmpty()) }
    var bio by remember(profile) { mutableStateOf(profile?.bio.orEmpty()) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().imePadding()
    ) {
        item {
            Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
        }

        status?.let {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(it, color = glass.accentPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PrismaticAvatarRing(initials = fullName.ifBlank { profile?.email ?: "CH" }, size = 54.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(profile?.email.orEmpty(), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text(
                                "Roles: ${session?.roles?.joinToString { it.wire } ?: "student"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.accentPrimary
                            )
                        }
                    }
                    GlassTextField(fullName, { fullName = it }, "Full Name")
                    GlassTextField(phone, { phone = it }, "Phone Number")
                    GlassTextField(bio, { bio = it }, "Bio", singleLine = false)
                    PearlPrimaryButton(
                        text = "Save Profile",
                        onClick = { viewModel.saveProfile(fullName, phone, bio) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Liquid Glass, Haptics & Motion", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    SettingSwitchRow("Dark Liquid Glass Theme", prefs.darkTheme, viewModel::setDarkTheme)
                    SettingSwitchRow("Haptic Feedback (Touch Vibrations)", prefs.hapticsEnabled, viewModel::setHapticsEnabled)
                    SettingSwitchRow("Reduced Motion (Disable All Animations)", prefs.reducedMotion, viewModel::setReducedMotion)
                    SettingSwitchRow("Privacy Blur (Mask Statistics)", prefs.privacyBlurEnabled, viewModel::setPrivacyBlur)

                    Spacer(Modifier.height(2.dp))
                    Text("Liquid Glass UI Theme Style", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlassUiStyle.entries.forEach { styleOption ->
                            val isSelected = GlassUiStyle.fromWire(prefs.uiStyle) == styleOption
                            LiquidGlassCard(
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                onClick = {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    viewModel.setUiStyle(styleOption.wire)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(glass.accentPrimary.copy(alpha = 0.09f))
                                                .border(
                                                    1.4.dp,
                                                    glass.accentPrimary.copy(alpha = 0.72f),
                                                    RoundedCornerShape(16.dp)
                                                )
                                        } else Modifier
                                    )
                            ) {
                                val swatchColors = when (styleOption) {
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
                                    GlassUiStyle.OBSIDIAN_LIQUID_CLEAR -> listOf(
                                        CourseHubPalette.LiquidSilver,
                                        CourseHubPalette.Graphite950,
                                        CourseHubPalette.LiquidCyan
                                    )
                                    GlassUiStyle.CLASSIC -> listOf(
                                        CourseHubPalette.AuroraAqua,
                                        CourseHubPalette.Obsidian950,
                                        CourseHubPalette.AuroraViolet
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Brush.linearGradient(swatchColors))
                                            .border(
                                                1.dp,
                                                swatchColors.last().copy(alpha = 0.70f),
                                                RoundedCornerShape(10.dp)
                                            )
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = styleOption.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isSelected) glass.accentPrimary else glass.textPrimary
                                        )
                                        Text(
                                            text = styleOption.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = glass.textSecondary
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    GlassBadge(
                                        text = if (isSelected) "✓ Active" else "Select",
                                        color = if (isSelected) glass.accentPrimary else glass.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    if (GlassUiStyle.fromWire(prefs.uiStyle) == GlassUiStyle.WATER_RIPPLE) {
                        Spacer(Modifier.height(2.dp))
                        Text("Water Physics Quality", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(WaterQualityPreset.entries) { preset ->
                                val isSelected = WaterQualityPreset.fromWire(prefs.waterQuality) == preset
                                GlassBadge(
                                    text = if (isSelected) "✓ ${preset.label}" else preset.label,
                                    color = if (isSelected) glass.accentPrimary else glass.textSecondary,
                                    modifier = Modifier.clickable {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        viewModel.setWaterQuality(preset.wire)
                                    }
                                )
                            }
                        }
                    }

                    if (GlassUiStyle.fromWire(prefs.uiStyle) != GlassUiStyle.EMERALD_AURORA) {
                        Spacer(Modifier.height(4.dp))
                        Text("Liquid Glass Accent Tint", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GlassAccentTint.entries) { tintOption ->
                                val isSelected = prefs.accentTint.equals(tintOption.wire, ignoreCase = true)
                                val badgeColor = when (tintOption) {
                                    GlassAccentTint.AURORA_AQUA -> CourseHubPalette.AuroraAqua
                                    GlassAccentTint.ROYAL_VIOLET -> CourseHubPalette.AuroraViolet
                                    GlassAccentTint.EMERALD_MINT -> CourseHubPalette.AuroraMint
                                }
                                GlassBadge(
                                    text = if (isSelected) "✓ ${tintOption.label}" else tintOption.label,
                                    color = if (isSelected) badgeColor else glass.textSecondary,
                                    modifier = Modifier.clickable {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        viewModel.setAccentTint(tintOption.wire)
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = glass.glassBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Notifications", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    SettingSwitchRow("Message Push Notifications", prefs.pushMessagesEnabled, viewModel::setPushMessages)
                    SettingSwitchRow("Announcement Notifications", prefs.pushAnnouncementsEnabled, viewModel::setPushAnnouncements)
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Support & Enrollment Desk", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    val email = session?.settings?.contactEmail ?: "accccssss09@gmail.com"
                    Text("Official Support: $email", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = glass.accentPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Email Support Desk", color = glass.accentPrimary)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text("Offline Document Cache", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        Text("Using $cacheSize in private storage", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                    }
                    TextButton(onClick = { viewModel.clearCache() }) {
                        Text("Clear Cache", color = CourseHubPalette.AuroraAmber)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text("Application Updates", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text(
                                "Installed: v${AppConfig.versionName} (Build ${AppConfig.versionCode})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                        GlassBadge("Verified APK", CourseHubPalette.AuroraLime)
                    }
                    PrismaticPillButton(
                        text = if (isCheckingUpdate) "Checking..." else "Check for Updates",
                        loading = isCheckingUpdate,
                        icon = Icons.Rounded.SystemUpdate,
                        onClick = { viewModel.checkForUpdates(silentIfUpToDate = false) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    updateMessage?.let { (msg, isError) ->
                        Text(
                            text = msg,
                            color = if (isError) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { viewModel.signOut() },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, tint = CourseHubPalette.AuroraCoral)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out Securely", color = CourseHubPalette.AuroraCoral)
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            LiquidBrandingFooter()
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, color = LocalGlassColors.current.textPrimary, modifier = Modifier.weight(1f))
        LiquidDropletSwitch(checked = checked, onCheckedChange = onCheckedChange)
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

    AlertDialog(
        onDismissRequest = { if (!update.isMandatory) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Update Available • v${update.versionName}")
                if (update.isMandatory) GlassBadge("Required", CourseHubPalette.AuroraCoral)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                update.mandatoryReason?.let { Text(it, color = CourseHubPalette.AuroraAmber) }
                Text(update.releaseNotes, style = MaterialTheme.typography.bodyMedium)

                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Text("Downloading securely... ${downloadState.percent}%")
                        LinearProgressIndicator(
                            progress = { downloadState.percent / 100f },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp))
                        )
                    }
                    UpdateDownloadState.Verifying -> {
                        Text("Verifying SHA-256 checksum & signing certificate...")
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        Text("Verified ✓ Ready to install.", color = CourseHubPalette.AuroraLime)
                    }
                    is UpdateDownloadState.Error -> {
                        Text(downloadState.message, color = CourseHubPalette.AuroraCoral)
                    }
                    null -> Unit
                }
            }
        },
        confirmButton = {
            when (val st = downloadState) {
                is UpdateDownloadState.ReadyToInstall -> {
                    Button(onClick = {
                        if (!updateManager.canInstallPackages()) {
                            context.startActivity(updateManager.createInstallPermissionIntent())
                        } else {
                            context.startActivity(updateManager.createInstallApkIntent(st.apkFile))
                        }
                    }) { Text("Install Update") }
                }
                is UpdateDownloadState.Downloading, UpdateDownloadState.Verifying -> {
                    Button(onClick = {}, enabled = false) { Text("Working...") }
                }
                else -> {
                    Button(onClick = onDownload) { Text("Update Now") }
                }
            }
        },
        dismissButton = {
            if (!update.isMandatory) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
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
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(glass.baseBg.copy(alpha = 0.94f))
            .border(1.dp, glass.accentPrimary.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .clickable { onUpdateNowClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = "Update available",
                tint = glass.accentPrimary
            )
            Column {
                Text(
                    text = "Update Available • v${update.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = glass.textPrimary
                )
                Text(
                    text = "Tap Update Now to download & verify",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
            }
        }
        Button(
            onClick = onUpdateNowClick,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text("Update Now")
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
            modifier = Modifier.fillMaxSize().padding(20.dp)
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = CourseHubPalette.AuroraCoral
                        )
                        Text(
                            text = "Mandatory Update • v${update.versionName}",
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary
                        )
                    }
                    GlassBadge("REQUIRED TO CONTINUE", CourseHubPalette.AuroraCoral)
                    Text(
                        text = update.mandatoryReason
                            ?: "A critical update is required before continuing to use Course Hub.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CourseHubPalette.AuroraAmber
                    )
                    Text(
                        text = "Installed: v${AppConfig.versionName} (Build ${AppConfig.versionCode}) → Required: v${update.versionName} (Build ${update.versionCode})",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                    Text(
                        text = update.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textPrimary
                    )

                    when (val st = downloadState) {
                        is UpdateDownloadState.Downloading -> {
                            Text("Downloading verified APK... ${st.percent}%", color = glass.accentPrimary)
                            LinearProgressIndicator(
                                progress = { st.percent / 100f },
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp))
                            )
                        }
                        UpdateDownloadState.Verifying -> {
                            Text("Verifying SHA-256 checksum & signing certificate...", color = glass.accentPrimary)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        is UpdateDownloadState.ReadyToInstall -> {
                            Text("Verified ✓ Tap Install Update below.", color = CourseHubPalette.AuroraLime)
                            PearlPrimaryButton(
                                text = "Install Update",
                                onClick = {
                                    if (!updateManager.canInstallPackages()) {
                                        context.startActivity(updateManager.createInstallPermissionIntent())
                                    } else {
                                        context.startActivity(updateManager.createInstallApkIntent(st.apkFile))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is UpdateDownloadState.Error -> {
                            Text(st.message, color = CourseHubPalette.AuroraCoral, style = MaterialTheme.typography.bodyMedium)
                            PearlPrimaryButton(
                                text = "Retry Download",
                                onClick = onDownload,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        null -> {
                            PearlPrimaryButton(
                                text = "Update Now",
                                onClick = onDownload,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onRecheck,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Check Connection / Verify Version", color = glass.textPrimary)
                    }
                }
            }
        }
    }
}
