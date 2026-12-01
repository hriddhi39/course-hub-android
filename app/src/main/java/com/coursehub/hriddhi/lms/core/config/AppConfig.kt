package com.coursehub.hriddhi.lms.core.config

import com.coursehub.hriddhi.lms.BuildConfig

object AppConfig {
    val supabaseUrl: String get() = BuildConfig.SUPABASE_URL.trim()
    val supabaseAnonKey: String get() = BuildConfig.SUPABASE_ANON_KEY.trim()
    val apiBaseUrl: String get() = BuildConfig.API_BASE_URL.trim().trimEnd('/') + "/"
    val updateRepoOwner: String get() = BuildConfig.UPDATE_REPO_OWNER.trim()
    val updateRepoName: String get() = BuildConfig.UPDATE_REPO_NAME.trim()
    val updateManifestUrl: String get() = BuildConfig.UPDATE_MANIFEST_URL.trim()
    val versionCode: Int get() = BuildConfig.VERSION_CODE
    val versionName: String get() = BuildConfig.VERSION_NAME
    val isPlayStoreBuild: Boolean get() = BuildConfig.IS_PLAY_STORE_BUILD

    val isSupabaseConfigured: Boolean
        get() = supabaseUrl.startsWith("https://") && supabaseAnonKey.length > 20
}
