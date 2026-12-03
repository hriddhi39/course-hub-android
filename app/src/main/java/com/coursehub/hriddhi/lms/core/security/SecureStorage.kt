package com.coursehub.hriddhi.lms.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureStorage @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs().getOrElse {
            runCatching { context.deleteSharedPreferences("coursehub_secure_vault") }
            createEncryptedPrefs().getOrElse {
                context.getSharedPreferences("coursehub_secure_vault_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    private fun createEncryptedPrefs(): Result<SharedPreferences> = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "coursehub_secure_vault",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun getString(key: String): String? = prefs.getString(key, null)

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }
}

class KeystoreSessionManager(
    private val secureStorage: SecureStorage,
    private val json: Json
) : SessionManager {

    private companion object {
        const val KEY_SESSION = "supabase_encrypted_session"
    }

    override suspend fun saveSession(session: UserSession) {
        secureStorage.putString(KEY_SESSION, json.encodeToString(session))
    }

    override suspend fun loadSession(): UserSession? {
        val raw = secureStorage.getString(KEY_SESSION) ?: return null
        return runCatching { json.decodeFromString<UserSession>(raw) }.getOrNull()
    }

    override suspend fun deleteSession() {
        secureStorage.remove(KEY_SESSION)
    }
}
