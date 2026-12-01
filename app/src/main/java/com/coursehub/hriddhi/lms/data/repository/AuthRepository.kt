package com.coursehub.hriddhi.lms.data.repository

import android.os.Build
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.database.CourseHubDatabase
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val api: CourseHubApi,
    private val db: CourseHubDatabase,
    private val preferences: UserPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionState = MutableStateFlow<UserSessionState?>(null)
    val sessionState: StateFlow<UserSessionState?> = _sessionState.asStateFlow()

    private val _isInitializing = MutableStateFlow(true)
    val isInitializing: StateFlow<Boolean> = _isInitializing.asStateFlow()

    private var realtimeStartedForUser: String? = null

    suspend fun bootstrapSession() {
        _isInitializing.value = true
        try {
            if (!AppConfig.isSupabaseConfigured) {
                _sessionState.value = null
                return
            }
            val currentUser = supabase.auth.currentUserOrNull()
                ?: runCatching { supabase.auth.retrieveUserForCurrentSession(updateSession = true) }.getOrNull()

            if (currentUser != null) {
                refreshSessionProfile(currentUser.id)
                syncCurrentFcmToken()
                startRealtimeSecurityWatchers(currentUser.id)
            } else {
                _sessionState.value = null
            }
        } catch (_: Exception) {
            _sessionState.value = null
        } finally {
            _isInitializing.value = false
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserSessionState> = runCatching {
        require(AppConfig.isSupabaseConfigured) {
            "Supabase URL and Anon Key are not configured in local.properties."
        }
        supabase.auth.signInWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
        }
        val uid = supabase.auth.currentUserOrNull()?.id
            ?: error("Authentication succeeded but user session was unavailable.")
        val state = refreshSessionProfile(uid)
            ?: error("Account profile could not be loaded.")
        syncCurrentFcmToken()
        startRealtimeSecurityWatchers(uid)
        state
    }

    suspend fun signUp(fullName: String, email: String, password: String): Result<UserSessionState> = runCatching {
        require(AppConfig.isSupabaseConfigured) {
            "Supabase URL and Anon Key are not configured in local.properties."
        }
        supabase.auth.signUpWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
            data = buildJsonObject {
                put("full_name", fullName.trim())
            }
        }
        val uid = supabase.auth.currentUserOrNull()?.id
            ?: error("Registration succeeded. Please verify your email or sign in.")
        val state = refreshSessionProfile(uid)
            ?: error("Profile initialized. Please sign in.")
        syncCurrentFcmToken()
        startRealtimeSecurityWatchers(uid)
        state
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
            .decodeSingleOrNull<ProfileDto>() ?: return null

        val rolesList = supabase.postgrest["user_roles"]
            .select { filter { eq("user_id", userId) } }
            .decodeList<UserRoleDto>()
            .map { AppRole.fromWire(it.role) }
            .toSet()
            .ifEmpty { setOf(AppRole.STUDENT) }

        val settings = runCatching {
            supabase.postgrest["platform_settings"]
                .select { filter { eq("id", 1) } }
                .decodeSingleOrNull<PlatformSettingsDto>()
        }.getOrNull() ?: PlatformSettingsDto()

        val state = UserSessionState(
            userId = userId,
            profile = profile,
            roles = rolesList,
            settings = settings
        )
        _sessionState.value = state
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
        runCatching { supabase.realtime.removeAllChannels() }
        realtimeStartedForUser = null
        db.courseDao().clearCourses()
        db.courseDao().clearLessons()
        db.documentDao().clearDocuments()
        db.chatDao().clearConversations()
        db.chatDao().clearMessages()
        db.notificationDao().clearNotifications()
        db.pendingActionDao().clearAll()
        _sessionState.value = null
    }

    /**
     * Subscribes to live profile suspension, forced session revocation, and maintenance mode changes.
     */
    private fun startRealtimeSecurityWatchers(userId: String) {
        if (realtimeStartedForUser == userId) return
        realtimeStartedForUser = userId

        scope.launch {
            runCatching {
                val channel = supabase.realtime.channel("security_guard_$userId")
                val profileUpdates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                    table = "profiles"
                }
                val sessionInserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                    table = "user_sessions"
                }
                val settingsUpdates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                    table = "platform_settings"
                }

                channel.subscribe()

                launch {
                    profileUpdates.collect {
                        refreshSessionProfile(userId)
                    }
                }
                launch {
                    sessionInserts.collect { action ->
                        val rec = action.record
                        val targetUid = rec["user_id"]?.toString()?.trim('"')
                        val revoked = rec["is_revoked"]?.toString() == "true"
                        if (targetUid == userId && revoked) {
                            signOut()
                        }
                    }
                }
                launch {
                    settingsUpdates.collect {
                        refreshSessionProfile(userId)
                    }
                }
            }
        }
    }
}
