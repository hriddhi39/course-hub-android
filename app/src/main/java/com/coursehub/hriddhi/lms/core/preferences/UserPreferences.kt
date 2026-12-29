package com.coursehub.hriddhi.lms.core.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "coursehub_preferences")

enum class GlassAccentTint(val wire: String, val label: String) {
    AURORA_AQUA("aqua", "Aurora Aqua"),
    ROYAL_VIOLET("violet", "Royal Violet"),
    EMERALD_MINT("emerald", "Emerald Mint");

    companion object {
        fun fromWire(wire: String?): GlassAccentTint =
            entries.firstOrNull { it.wire.equals(wire, ignoreCase = true) } ?: AURORA_AQUA
    }
}

enum class GlassUiStyle(val wire: String, val label: String, val subtitle: String) {
    SAGE_FROSTED(
        "sage_frosted",
        "Sage Frosted Glass",
        "Default • Calm iPhone Frosted Glass & Soft Sage"
    ),
    EMERALD_AURORA(
        "emerald_aurora",
        "Emerald Aurora Glass",
        "Dark Emerald, Cyan-Green & Champagne Gold Frosted Glass"
    ),
    DARK_LIQUID_FLUID(
        "dark_liquid_fluid",
        "Dark Liquid Fluid Glass",
        "Double-Layer Frosted Glass + Fluid Sunset Glow"
    ),
    WATER_RIPPLE(
        "water_ripple",
        "Water Ripple UI",
        "Apple Liquid Glass + Realistic Water Physics"
    ),
    CLASSIC(
        "classic",
        "Classic Liquid Glass",
        "Original Aurora Glassmorphism (Dark / Light)"
    );

    companion object {
        fun fromWire(wire: String?): GlassUiStyle =
            entries.firstOrNull { it.wire.equals(wire, ignoreCase = true) } ?: SAGE_FROSTED
    }
}

data class AppPreferencesState(
    val darkTheme: Boolean = true,
    val reducedMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val privacyBlurEnabled: Boolean = false,
    val accentTint: String = GlassAccentTint.AURORA_AQUA.wire,
    val uiStyle: String = GlassUiStyle.SAGE_FROSTED.wire,
    val waterQuality: String = "auto",
    val pushMessagesEnabled: Boolean = true,
    val pushAnnouncementsEnabled: Boolean = true,
    val lastKnownFcmToken: String = "",
    val lastTelemetrySyncMs: Long = 0L,
    val lastTelemetryAppBuild: Int = 0
)

@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val PRIVACY_BLUR = booleanPreferencesKey("privacy_blur")
        val ACCENT_TINT = stringPreferencesKey("accent_tint")
        val UI_STYLE = stringPreferencesKey("ui_style")
        val WATER_QUALITY = stringPreferencesKey("water_quality")
        val PUSH_MESSAGES = booleanPreferencesKey("push_messages")
        val PUSH_ANNOUNCEMENTS = booleanPreferencesKey("push_announcements")
        val LAST_FCM_TOKEN = stringPreferencesKey("last_fcm_token")
        val LAST_TELEMETRY_SYNC_MS = longPreferencesKey("last_telemetry_sync_ms")
        val LAST_TELEMETRY_APP_BUILD = intPreferencesKey("last_telemetry_app_build")
    }

    val state: Flow<AppPreferencesState> = context.dataStore.data.map { prefs ->
        // Safely resolve any legacy removed theme wire (e.g. obsidian_clear) back to Dark Liquid Fluid.
        val savedStyle = prefs[Keys.UI_STYLE]
        val resolvedStyleWire = GlassUiStyle.fromWire(savedStyle).wire
        AppPreferencesState(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            privacyBlurEnabled = prefs[Keys.PRIVACY_BLUR] ?: false,
            accentTint = prefs[Keys.ACCENT_TINT] ?: GlassAccentTint.AURORA_AQUA.wire,
            uiStyle = resolvedStyleWire,
            waterQuality = prefs[Keys.WATER_QUALITY] ?: "auto",
            pushMessagesEnabled = prefs[Keys.PUSH_MESSAGES] ?: true,
            pushAnnouncementsEnabled = prefs[Keys.PUSH_ANNOUNCEMENTS] ?: true,
            lastKnownFcmToken = prefs[Keys.LAST_FCM_TOKEN] ?: "",
            lastTelemetrySyncMs = prefs[Keys.LAST_TELEMETRY_SYNC_MS] ?: 0L,
            lastTelemetryAppBuild = prefs[Keys.LAST_TELEMETRY_APP_BUILD] ?: 0
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit {
            it[Keys.DARK_THEME] = enabled
            if (!enabled) {
                // Dark-only glass themes ignore light mode; switch cleanly to Classic Light Glass
                val current = GlassUiStyle.fromWire(it[Keys.UI_STYLE])
                if (current != GlassUiStyle.CLASSIC) {
                    it[Keys.UI_STYLE] = GlassUiStyle.CLASSIC.wire
                }
            }
        }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setPrivacyBlurEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRIVACY_BLUR] = enabled }
    }

    suspend fun setAccentTint(tintWire: String) {
        context.dataStore.edit { it[Keys.ACCENT_TINT] = GlassAccentTint.fromWire(tintWire).wire }
    }

    suspend fun setUiStyle(styleWire: String) {
        val resolved = GlassUiStyle.fromWire(styleWire)
        context.dataStore.edit {
            it[Keys.UI_STYLE] = resolved.wire
            if (resolved != GlassUiStyle.CLASSIC) {
                it[Keys.DARK_THEME] = true
            }
        }
    }

    suspend fun setWaterQuality(qualityWire: String) {
        val normalized = when (qualityWire.lowercase()) {
            "high", "medium", "low", "auto" -> qualityWire.lowercase()
            else -> "auto"
        }
        context.dataStore.edit { it[Keys.WATER_QUALITY] = normalized }
    }

    suspend fun setPushMessagesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PUSH_MESSAGES] = enabled }
    }

    suspend fun setPushAnnouncementsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PUSH_ANNOUNCEMENTS] = enabled }
    }

    suspend fun setLastFcmToken(token: String) {
        context.dataStore.edit { it[Keys.LAST_FCM_TOKEN] = token }
    }

    suspend fun markTelemetrySynced(timestampMs: Long, appBuild: Int) {
        context.dataStore.edit {
            it[Keys.LAST_TELEMETRY_SYNC_MS] = timestampMs
            it[Keys.LAST_TELEMETRY_APP_BUILD] = appBuild
        }
    }

    suspend fun clearTelemetrySyncState() {
        context.dataStore.edit {
            it[Keys.LAST_TELEMETRY_SYNC_MS] = 0L
            it[Keys.LAST_TELEMETRY_APP_BUILD] = 0
        }
    }
}
