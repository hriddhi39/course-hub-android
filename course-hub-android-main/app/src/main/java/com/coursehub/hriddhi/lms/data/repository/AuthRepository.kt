package com.coursehub.hriddhi.lms.data.repository

import android.os.Build
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.database.CourseHubDatabase
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
import com.coursehub.hriddhi.lms.core.security.SecureStorage
import com.coursehub.hriddhi.lms.data.model.*
import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.postgrest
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
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionState = MutableStateFlow<UserSessionState?>(null)
    val sessionState: StateFlow<UserSessionState?> = _sessionState.asStateFlow()

    private val _isInitializing = MutableStateFlow(true)
    val isInitializing: StateFlow<Boolean> = _isInitializing.asStateFlow()

    private val _toastEvents = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<Pair<String, Boolean>> = _toastEvents.asSharedFlow()

    private var realtimeStartedForUser: String? = null

    private companion object {
        const val KEY_CACHED_SESSION = "cached_user_session_envelope_v2"
    }

    fun emitToast(message: String, isError: Boolean = false) {
        _toastEvents.tryEmit(message to isError)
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
     * Persistent session bootstrap:
     * 1. Restores encrypted local session immediately so user is never randomly logged out.
     * 2. Properly awaits Supabase Auth storage initialization before reading active session.
     * 3. Refreshes profile/roles silently in the background; transient network failures NEVER log the user out.
     */
    suspend fun bootstrapSession() {
        _isInitializing.value = true
        try {
            if (!AppConfig.isSupabaseConfigured) {
                _sessionState.value = null
                return
            }

            // 1. Restore cached session immediately if present
            val cached = loadCachedSession()
            if (cached != null) {
                _sessionState.value = cached
            }

            // 2. Wait for Supabase Auth plugin to finish loading encrypted token from Keystore
            runCatching { supabase.auth.awaitInitialization() }

            val activeSession = supabase.auth.currentSessionOrNull()
            val userId = activeSession?.user?.id
                ?: supabase.auth.currentUserOrNull()?.id
                ?: cached?.userId

            if (userId != null) {
                // Attempt background refresh without clearing session on transient error
                val refreshed = runCatching { refreshSessionProfile(userId) }.getOrNull()
                if (refreshed == null && _sessionState.value == null) {
                    // Only if we have neither cached nor network profile
                    _sessionState.value = null
                } else {
                    syncCurrentFcmToken()
                    startRealtimeSecurityWatchers(userId)
                }
            } else {
                _sessionState.value = null
            }
        } catch (_: Exception) {
            // Preserve cached session if available instead of forcing logout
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
        supabase.auth.signInWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
        }
        val uid = supabase.auth.currentUserOrNull()?.id
            ?: supabase.auth.currentSessionOrNull()?.user?.id
            ?: error("Authentication succeeded but user session was unavailable.")
        val state = refreshSessionProfile(uid)
            ?: error("Account profile could not be loaded.")
        syncCurrentFcmToken()
        startRealtimeSecurityWatchers(uid)
        state
    }

    suspend fun signUp(fullName: String, email: String, password: String): Result<UserSessionState?> = runCatching {
        require(AppConfig.isSupabaseConfigured) {
            "Supabase URL and Anon Key are not configured."
        }
        supabase.auth.signUpWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
            data = buildJsonObject {
                put("full_name", fullName.trim())
            }
        }
        val uid = supabase.auth.currentUserOrNull()?.id
        if (uid != null) {
            val state = refreshSessionProfile(uid)
            if (state != null) {
                syncCurrentFcmToken()
                startRealtimeSecurityWatchers(uid)
            }
            state
        } else {
            null // Email confirmation required
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> = runCatching {
        require(email.isNotBlank() && email.contains("@")) { "Enter a valid email address." }
        supabase.auth.resetPasswordForEmail(email.trim().lowercase())
        Unit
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
    }

    suspend fun refreshSessionProfile(userId: String): UserSessionState? {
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
                    deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}",
                    appVersion = AppConfig.versionName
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
        val lastToken = preferences.state.first().lastKnownFcmToken
        if (lastToken.isNotBlank()) {
            runCatching { api.removeDeviceToken(DeviceTokenRequest(token = lastToken)) }
        }
        runCatching { supabase.auth.signOut() }
        studentRepository.stopRealtimeCatalogSync()
        runCatching { supabase.realtime.removeAllChannels() }
        realtimeStartedForUser = null
        secureStorage.remove(KEY_CACHED_SESSION)
        db.courseDao().clearCourses()
        db.courseDao().clearLessons()
        db.bookmarkDao().clearBookmarks()
        db.documentDao().clearDocuments()
        db.chatDao().clearConversations()
        db.chatDao().clearMessages()
        db.notificationDao().clearNotifications()
        db.pendingActionDao().clearAll()
        _sessionState.value = null
    }

    private fun startRealtimeSecurityWatchers(userId: String) {
        studentRepository.startRealtimeCatalogSync(userId)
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
                }

                channel.subscribe()

                launch {
                    profileUpdates.collect {
                        runCatching { refreshSessionProfile(userId) }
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
                        }
                    }
                }
            }
        }
    }
}
