package com.coursehub.hriddhi.lms.data.repository

import android.os.Build
import android.util.Log
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.database.CourseHubDatabase
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.network.NetworkModule
import com.coursehub.hriddhi.lms.core.network.toReadableApiMessage
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
import com.coursehub.hriddhi.lms.core.security.SecureStorage
import com.coursehub.hriddhi.lms.data.model.*
import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.HttpException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val api: CourseHubApi,
    private val db: CourseHubDatabase,
    private val preferences: UserPreferences,
    private val secureStorage: SecureStorage,
    private val studentRepository: StudentRepository,
    private val chatRepository: ChatRepository,
    private val presenceRepository: PresenceRepository,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionState = MutableStateFlow<UserSessionState?>(null)
    val sessionState: StateFlow<UserSessionState?> = _sessionState.asStateFlow()

    private val _isInitializing = MutableStateFlow(true)
    val isInitializing: StateFlow<Boolean> = _isInitializing.asStateFlow()

    private val _toastEvents = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<Pair<String, Boolean>> = _toastEvents.asSharedFlow()

    private val _displacedSessionNotice = MutableStateFlow<String?>(null)
    val displacedSessionNotice: StateFlow<String?> = _displacedSessionNotice.asStateFlow()

    private var realtimeStartedForUser: String? = null

    @Volatile
    private var isHandlingDisplacement: Boolean = false

    @Volatile
    private var isSyncingTelemetry: Boolean = false

    private companion object {
        const val TAG = "AuthRepository"
        const val KEY_CACHED_SESSION = "cached_user_session_envelope_v2"
        const val KEY_DEVICE_SESSION_ID = NetworkModule.KEY_DEVICE_SESSION_ID
        const val TELEMETRY_SYNC_INTERVAL_MS = 12L * 60L * 60L * 1000L
    }

    fun emitToast(message: String, isError: Boolean = false) {
        _toastEvents.tryEmit(message to isError)
    }

    fun clearDisplacedSessionNotice() {
        _displacedSessionNotice.value = null
    }

    private fun currentDeviceLabel(): String {
        val raw = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})".trim()
        return raw.ifBlank { "Android App" }.take(96)
    }

    private fun getLocalDeviceSessionId(): String? =
        secureStorage.getString(KEY_DEVICE_SESSION_ID)?.trim()?.takeIf { it.isNotBlank() }

    private fun saveLocalDeviceSessionId(sessionId: String) {
        secureStorage.putString(KEY_DEVICE_SESSION_ID, sessionId)
    }

    private fun clearLocalDeviceSessionId() {
        secureStorage.remove(KEY_DEVICE_SESSION_ID)
    }

    private fun saveCachedSession(state: UserSessionState) {
        runCatching {
            val env = CachedSessionEnvelope(
                userId = state.userId,
                profile = state.profile,
                roles = state.roles.map { it.wire },
                settings = state.settings
            )
            secureStorage.putString(KEY_CACHED_SESSION, json.encodeToString(env))
        }
    }

    private fun loadCachedSession(): UserSessionState? {
        val raw = secureStorage.getString(KEY_CACHED_SESSION) ?: return null
        return runCatching {
            val env = json.decodeFromString<CachedSessionEnvelope>(raw)
            UserSessionState(
                userId = env.userId,
                profile = env.profile,
                roles = env.roles.map { AppRole.fromWire(it) }.toSet().ifEmpty { setOf(AppRole.STUDENT) },
                settings = env.settings
            )
        }.getOrNull()
    }

    /**
     * Claims exclusive single-device ownership for non-admin accounts.
     * 1. Primary: Vercel POST /api/auth/session (updates profiles + revokes old user_sessions atomically).
     * 2. Fallback: Direct Supabase profiles update so enforcement works even before web deploy.
     */
    private suspend fun claimSingleDeviceSession(userId: String, state: UserSessionState) {
        if (state.isAdmin) return

        val candidateId = UUID.randomUUID().toString()
        saveLocalDeviceSessionId(candidateId)
        val deviceLabel = currentDeviceLabel()

        val apiOutcome = runCatching {
            api.claimDeviceSession(
                DeviceSessionRequest(
                    sessionId = candidateId,
                    deviceLabel = deviceLabel,
                    platform = "android",
                    appVersion = AppConfig.versionName,
                    appBuild = AppConfig.versionCode
                )
            )
        }
        val apiResult = apiOutcome.getOrNull()

        if (apiResult != null && apiResult.ok) {
            val canonicalId = apiResult.sessionId?.takeIf { it.length >= 16 } ?: candidateId
            saveLocalDeviceSessionId(canonicalId)
            return
        }

        apiOutcome.exceptionOrNull()?.let { err ->
            val httpCode = (err as? HttpException)?.code()
            Log.w(TAG, "claimDeviceSession API failed (http=$httpCode, err=${err.javaClass.simpleName}); falling back to direct profile update")
        }

        // Direct Supabase fallback if web /api/auth/session is unreachable
        runCatching {
            supabase.postgrest["profiles"].update({
                set("active_session_id", candidateId)
                set("active_device_label", deviceLabel)
            }) {
                filter { eq("id", userId) }
            }
        }.onFailure { err ->
            Log.w(TAG, "claimSingleDeviceSession fallback failed (err=${err.javaClass.simpleName})")
        }
    }

    /**
     * Verifies the loaded profile's active_session_id still belongs to this device.
     * Admins are exempt so they can operate Web + Android simultaneously.
     */
    private suspend fun enforceSingleDevicePolicy(state: UserSessionState): Boolean {
        if (state.isAdmin) return true

        val remoteSessionId = state.profile.activeSessionId?.trim()?.takeIf { it.isNotBlank() }
        val localSessionId = getLocalDeviceSessionId()

        // First-time rollout: neither DB nor device has a session ID yet -> claim this device cleanly
        if (remoteSessionId == null && localSessionId == null) {
            claimSingleDeviceSession(state.userId, state)
            return true
        }

        // Remote session exists and does NOT match this device -> immediate local kick-out
        if (remoteSessionId != null && (localSessionId == null || localSessionId != remoteSessionId)) {
            handleSessionDisplaced(state.profile.activeDeviceLabel)
            return false
        }

        return true
    }

    private suspend fun handleSessionDisplaced(otherDeviceLabel: String?) {
        if (isHandlingDisplacement) return
        isHandlingDisplacement = true
        try {
            val devicePart = otherDeviceLabel?.trim()?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            val notice = "You were signed out because your account was signed in on another device$devicePart. Only 1 active device is allowed at a time."
            _displacedSessionNotice.value = notice
            emitToast("Signed out: active login detected on another device", isError = true)
            // MUST use localOnly = true so the NEW device's refresh token is never revoked
            signOutInternal(localOnly = true, keepDisplacedNotice = true)
        } finally {
            isHandlingDisplacement = false
        }
    }

    /**
     * Backup verification invoked on app foreground (ON_RESUME) and periodic heartbeat.
     * Guarantees enforcement even if Realtime WebSocket paused in Android Doze mode.
     */
    suspend fun verifySingleDeviceSessionNow() {
        val current = _sessionState.value ?: return
        if (current.isAdmin) return

        val apiCheck = runCatching { api.checkDeviceSession() }
        apiCheck.onSuccess { res ->
            val displaced = !res.isEffectivelyValid && (res.reason == "SESSION_DISPLACED" || res.active == false)
            if (displaced) {
                handleSessionDisplaced(res.effectiveActiveDevice)
            }
            // Authoritative check succeeded — avoid redundant 3-table PostgREST refetch (saves Supabase egress)
            return
        }.onFailure { err ->
            val httpCode = (err as? HttpException)?.code()
            if (err is HttpException && httpCode == 401) {
                val body = runCatching { err.response()?.errorBody()?.string() }.getOrNull().orEmpty()
                if (body.contains("SESSION_DISPLACED", ignoreCase = true)) {
                    handleSessionDisplaced(null)
                    return
                }
            }
            Log.w(TAG, "verifySingleDeviceSessionNow API check failed (http=$httpCode, err=${err.javaClass.simpleName})")
        }

        // Only fall back to direct profile fetch if /api/auth/session could not be reached
        runCatching { refreshSessionProfile(current.userId) }
    }

    suspend fun bootstrapSession() {
        _isInitializing.value = true
        try {
            if (!AppConfig.isSupabaseConfigured) {
                _sessionState.value = null
                return
            }

            val cached = loadCachedSession()
            if (cached != null) {
                _sessionState.value = cached
            }

            runCatching { supabase.auth.awaitInitialization() }

            val activeSession = supabase.auth.currentSessionOrNull()
            val userId = activeSession?.user?.id
                ?: supabase.auth.currentUserOrNull()?.id
                ?: cached?.userId

            if (userId != null) {
                val refreshed = runCatching { refreshSessionProfile(userId) }.getOrNull()
                if (refreshed == null && _sessionState.value == null) {
                    _sessionState.value = null
                } else if (_sessionState.value != null) {
                    syncCurrentFcmToken()
                    startRealtimeSecurityWatchers(userId)
                }
            } else {
                _sessionState.value = null
            }
        } catch (_: Exception) {
            if (_sessionState.value == null) {
                _sessionState.value = loadCachedSession()
            }
        } finally {
            _isInitializing.value = false
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserSessionState> = runCatching {
        require(AppConfig.isSupabaseConfigured) {
            "Supabase URL and Anon Key are not configured."
        }
        clearDisplacedSessionNotice()
        supabase.auth.signInWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
        }
        val uid = supabase.auth.currentUserOrNull()?.id
            ?: supabase.auth.currentSessionOrNull()?.user?.id
            ?: error("Authentication succeeded but user session was unavailable.")

        val initialState = refreshSessionProfile(uid, enforceSingleDevice = false)
            ?: error("Account profile could not be loaded.")

        claimSingleDeviceSession(uid, initialState)
        recordVerifiedLoginTimestamp(uid, initialState.profile.email.ifBlank { email.trim().lowercase() })
        val syncedState = runCatching { refreshSessionProfile(uid, enforceSingleDevice = false) }.getOrNull()
            ?: initialState

        syncCurrentFcmToken()
        startRealtimeSecurityWatchers(uid)
        syncedState
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Sign in failed. Please check your credentials."), e)
    }

    suspend fun isRegistrationEnabled(): Boolean = runCatching {
        supabase.postgrest["platform_settings"]
            .select { filter { eq("id", 1) } }
            .decodeSingleOrNull<PlatformSettingsDto>()
            ?.registrationEnabled ?: true
    }.getOrDefault(true)

    private suspend fun recordVerifiedLoginTimestamp(userId: String, email: String) {
        val nowIso = Instant.now().toString()
        val apiOutcome = runCatching {
            api.recordLoginEvent(
                LoginEventRequest(
                    email = email.trim().lowercase(),
                    status = "success",
                    platform = "android",
                    deviceLabel = currentDeviceLabel(),
                    appVersion = AppConfig.versionName,
                    appBuild = AppConfig.versionCode
                )
            )
        }
        if (apiOutcome.isSuccess) {
            preferences.markTelemetrySynced(System.currentTimeMillis(), AppConfig.versionCode)
        } else {
            val err = apiOutcome.exceptionOrNull()
            val httpCode = (err as? HttpException)?.code()
            Log.w(TAG, "recordLoginEvent API failed (http=$httpCode, err=${err?.javaClass?.simpleName}); falling back to profile last_login_at")
            runCatching {
                supabase.postgrest["profiles"].update({
                    set("last_login_at", nowIso)
                }) {
                    filter { eq("id", userId) }
                }
            }.onFailure { fbErr ->
                Log.w(TAG, "recordVerifiedLoginTimestamp profile fallback failed (err=${fbErr.javaClass.simpleName})")
            }
        }
        runCatching { presenceRepository.recordVerifiedLogin(userId) }
            .onFailure { err -> Log.w(TAG, "recordVerifiedLogin presence failed (err=${err.javaClass.simpleName})") }
    }

    /**
     * Passive background telemetry sync for returning sessions (e.g. cold launch / foreground).
     * Runs at most once per 12 hours or immediately after an app versionCode upgrade.
     * Backend endpoint NEVER overwrites profiles.last_login_at.
     */
    suspend fun syncTelemetryIfNeeded(force: Boolean = false) {
        if (_sessionState.value == null) return
        if (isSyncingTelemetry) return
        val prefsState = runCatching { preferences.state.first() }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        val currentBuild = AppConfig.versionCode
        val buildChanged = prefsState.lastTelemetryAppBuild != currentBuild
        val intervalElapsed = (now - prefsState.lastTelemetrySyncMs) >= TELEMETRY_SYNC_INTERVAL_MS
        if (!force && !buildChanged && !intervalElapsed) return

        isSyncingTelemetry = true
        try {
            val outcome = runCatching {
                api.syncAuthTelemetry(
                    TelemetrySyncRequest(
                        deviceLabel = currentDeviceLabel(),
                        platform = "android",
                        appVersion = AppConfig.versionName,
                        appBuild = currentBuild
                    )
                )
            }
            if (outcome.isSuccess) {
                preferences.markTelemetrySynced(now, currentBuild)
            } else {
                val err = outcome.exceptionOrNull()
                val httpCode = (err as? HttpException)?.code()
                Log.w(TAG, "syncTelemetryIfNeeded failed (http=$httpCode, err=${err?.javaClass?.simpleName})")
            }
        } finally {
            isSyncingTelemetry = false
        }
    }

    suspend fun signUp(fullName: String, email: String, password: String): Result<UserSessionState?> = runCatching {
        require(AppConfig.isSupabaseConfigured) {
            "Supabase URL and Anon Key are not configured."
        }
        require(isRegistrationEnabled()) {
            "New student registration is currently closed by the administrator."
        }
        clearDisplacedSessionNotice()
        supabase.auth.signUpWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
            data = buildJsonObject {
                put("full_name", fullName.trim())
            }
        }
        val uid = supabase.auth.currentUserOrNull()?.id
        if (uid != null) {
            val state = refreshSessionProfile(uid, enforceSingleDevice = false)
            if (state != null) {
                claimSingleDeviceSession(uid, state)
                recordVerifiedLoginTimestamp(uid, state.profile.email.ifBlank { email.trim().lowercase() })
                syncCurrentFcmToken()
                startRealtimeSecurityWatchers(uid)
            }
            state
        } else {
            null
        }
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Registration failed."), e)
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> = runCatching {
        require(email.isNotBlank() && email.contains("@")) { "Enter a valid email address." }
        supabase.auth.resetPasswordForEmail(email.trim().lowercase())
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not send password reset email."), e)
    }

    suspend fun updatePasswordAndClearFlag(newPassword: String): Result<Unit> = runCatching {
        require(newPassword.length >= 8) { "Password must be at least 8 characters." }
        val uid = _sessionState.value?.userId ?: error("Not signed in.")
        supabase.auth.updateUser { password = newPassword }
        supabase.postgrest["profiles"].update({
            set("must_change_password", false)
        }) {
            filter { eq("id", uid) }
        }
        refreshSessionProfile(uid)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Failed to update password."), e)
    }

    suspend fun updateProfileDetails(fullName: String, phone: String?, bio: String?): Result<Unit> = runCatching {
        val uid = _sessionState.value?.userId ?: error("Not signed in.")
        supabase.postgrest["profiles"].update({
            set("full_name", fullName.trim())
            set("phone", phone?.trim()?.ifBlank { null })
            set("bio", bio?.trim()?.ifBlank { null })
        }) {
            filter { eq("id", uid) }
        }
        refreshSessionProfile(uid)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Failed to update profile."), e)
    }

    suspend fun refreshSessionProfile(
        userId: String,
        enforceSingleDevice: Boolean = true
    ): UserSessionState? {
        val profile = supabase.postgrest["profiles"]
            .select { filter { eq("id", userId) } }
            .decodeSingleOrNull<ProfileDto>() ?: return _sessionState.value

        val rolesList = runCatching {
            supabase.postgrest["user_roles"]
                .select { filter { eq("user_id", userId) } }
                .decodeList<UserRoleDto>()
                .map { AppRole.fromWire(it.role) }
                .toSet()
        }.getOrDefault(emptySet()).ifEmpty { setOf(AppRole.STUDENT) }

        val settings = runCatching {
            supabase.postgrest["platform_settings"]
                .select { filter { eq("id", 1) } }
                .decodeSingleOrNull<PlatformSettingsDto>()
        }.getOrNull() ?: _sessionState.value?.settings ?: PlatformSettingsDto()

        val state = UserSessionState(
            userId = userId,
            profile = profile,
            roles = rolesList,
            settings = settings
        )

        if (enforceSingleDevice && !enforceSingleDevicePolicy(state)) {
            return null
        }

        _sessionState.value = state
        saveCachedSession(state)
        return state
    }

    suspend fun registerFcmToken(token: String) {
        if (token.isBlank()) return
        preferences.setLastFcmToken(token)
        if (_sessionState.value == null) return
        runCatching {
            api.registerDeviceToken(
                DeviceTokenRequest(
                    token = token,
                    platform = "android",
                    deviceLabel = currentDeviceLabel(),
                    appVersion = AppConfig.versionName,
                    appBuild = AppConfig.versionCode
                )
            )
        }
    }

    suspend fun syncCurrentFcmToken() {
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            if (!token.isNullOrBlank()) {
                registerFcmToken(token)
            }
        }
    }

    suspend fun signOut() {
        signOutInternal(localOnly = true, keepDisplacedNotice = false, clearServerDeviceSession = true)
    }

    private suspend fun signOutInternal(
        localOnly: Boolean,
        keepDisplacedNotice: Boolean,
        clearServerDeviceSession: Boolean = false
    ) {
        val lastToken = preferences.state.first().lastKnownFcmToken
        if (lastToken.isNotBlank()) {
            runCatching { api.removeDeviceToken(DeviceTokenRequest(token = lastToken)) }
        }
        if (clearServerDeviceSession) {
            runCatching { api.clearDeviceSession() }
        }
        // In Supabase Kotlin SDK 3.0.2, clearSession() clears local tokens without revoking another device's session.
        runCatching {
            if (localOnly) {
                supabase.auth.clearSession()
            } else {
                supabase.auth.signOut()
            }
        }
        studentRepository.stopRealtimeCatalogSync()
        chatRepository.resetRealtimeSubscriptions()
        runCatching { supabase.realtime.removeAllChannels() }
        realtimeStartedForUser = null
        clearLocalDeviceSessionId()
        runCatching { preferences.clearTelemetrySyncState() }
        secureStorage.remove(KEY_CACHED_SESSION)
        if (!keepDisplacedNotice) {
            clearDisplacedSessionNotice()
        }
        db.courseDao().clearCourses()
        db.courseDao().clearLessons()
        db.bookmarkDao().clearBookmarks()
        db.documentDao().clearDocuments()
        db.chatDao().clearConversations()
        db.chatDao().clearMessages()
        db.notificationDao().clearNotifications()
        db.pendingActionDao().clearAll()
        db.dailyStudyLogDao().clearLogs()
        _sessionState.value = null
    }

    private fun startRealtimeSecurityWatchers(userId: String) {
        // Egress optimization: do NOT open 7-table catalog Realtime channel in background.
        // Keep ONLY critical security (session kickout/revocation) + instant Notifications alerts always active!
        if (realtimeStartedForUser == userId) return
        realtimeStartedForUser = userId

        scope.launch {
            runCatching {
                val channel = supabase.realtime.channel("security_guard_$userId")
                val profileUpdates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                    table = "profiles"
                }
                val settingsUpdates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                    table = "platform_settings"
                }
                val notificationInserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                    table = "notifications"
                    filter("user_id", FilterOperator.EQ, userId)
                }
                val notificationUpdates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                    table = "notifications"
                    filter("user_id", FilterOperator.EQ, userId)
                }
                val notificationDeletes = channel.postgresChangeFlow<PostgresAction.Delete>(schema = "public") {
                    table = "notifications"
                    filter("user_id", FilterOperator.EQ, userId)
                }
                val sessionRevocations = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                    table = "user_sessions"
                }

                channel.subscribe()

                launch {
                    profileUpdates.collect { action ->
                        val rec = action.record
                        val updatedId = rec["id"]?.toString()?.trim('"')
                        if (updatedId == null || updatedId == userId) {
                            val nextSessionId = rec["active_session_id"]?.toString()?.trim('"')
                                ?.takeIf { it.isNotBlank() && it != "null" }
                            val nextDevice = rec["active_device_label"]?.toString()?.trim('"')
                                ?.takeIf { it.isNotBlank() && it != "null" }
                            val localId = getLocalDeviceSessionId()
                            val currentSession = _sessionState.value

                            if (
                                currentSession != null &&
                                !currentSession.isAdmin &&
                                nextSessionId != null &&
                                (localId == null || nextSessionId != localId)
                            ) {
                                handleSessionDisplaced(nextDevice)
                            } else {
                                runCatching { refreshSessionProfile(userId) }
                            }
                        }
                    }
                }
                launch {
                    sessionRevocations.collect { action ->
                        val rec = action.record
                        val targetUid = rec["user_id"]?.toString()?.trim('"')
                        val isRevoked = rec["is_revoked"]?.toString()?.trim('"')?.equals("true", ignoreCase = true) == true
                        val currentSession = _sessionState.value
                        if (targetUid == userId && isRevoked && currentSession != null && !currentSession.isAdmin) {
                            _displacedSessionNotice.value = "Your session was terminated by an administrator. Please sign in again."
                            emitToast("Session terminated by administrator", isError = true)
                            signOutInternal(localOnly = true, keepDisplacedNotice = true)
                        }
                    }
                }
                launch {
                    settingsUpdates.collect {
                        runCatching { refreshSessionProfile(userId) }
                    }
                }
                launch {
                    notificationInserts.collect { action ->
                        val rec = action.record
                        val targetUid = rec["user_id"]?.toString()?.trim('"')
                        val title = rec["title"]?.toString()?.trim('"') ?: "New Update"
                        if (targetUid == userId) {
                            emitToast(title, isError = false)
                            studentRepository.refreshNotificationsOnly(userId)
                        }
                    }
                }
                launch {
                    notificationUpdates.collect { action ->
                        val rec = action.record
                        val targetUid = rec["user_id"]?.toString()?.trim('"')
                        if (targetUid == null || targetUid == userId) {
                            studentRepository.refreshNotificationsOnly(userId)
                        }
                    }
                }
                launch {
                    notificationDeletes.collect { action ->
                        val oldUid = action.oldRecord["user_id"]?.toString()?.trim('"')
                        if (oldUid == null || oldUid == userId) {
                            studentRepository.refreshNotificationsOnly(userId)
                        }
                    }
                }
            }
        }
    }
}
