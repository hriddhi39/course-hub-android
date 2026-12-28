package com.coursehub.hriddhi.lms.core.network

import com.coursehub.hriddhi.lms.BuildConfig
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.security.KeystoreSessionManager
import com.coursehub.hriddhi.lms.core.security.SecureStorage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    const val KEY_DEVICE_SESSION_ID = "ch_device_session_id"

    @OptIn(ExperimentalSerializationApi::class)
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideSupabaseClient(
        secureStorage: SecureStorage,
        json: Json
    ): SupabaseClient {
        val safeUrl = AppConfig.supabaseUrl.ifBlank { "https://placeholder.supabase.co" }
        val safeKey = AppConfig.supabaseAnonKey.ifBlank { "placeholder-anon-key" }
        return createSupabaseClient(
            supabaseUrl = safeUrl,
            supabaseKey = safeKey
        ) {
            install(Auth) {
                sessionManager = KeystoreSessionManager(secureStorage, json)
                autoLoadFromStorage = true
                alwaysAutoRefresh = true
            }
            install(Postgrest)
            install(Realtime)
            install(Storage)
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        supabase: SupabaseClient,
        secureStorage: SecureStorage
    ): OkHttpClient {
        val apiHost = AppConfig.apiBaseUrl.toHttpUrlOrNull()?.host

        val authInterceptor = Interceptor { chain ->
            val request = chain.request()
            val isBackendApi = !apiHost.isNullOrBlank() &&
                request.url.host.equals(apiHost, ignoreCase = true)

            val reqBuilder = request.newBuilder()
                .header("User-Agent", "CourseHub-Android/${AppConfig.versionName}")
                .header("X-Client-Platform", "android-native")
                .header("X-App-Version", AppConfig.versionName)
                .header("X-App-Build", BuildConfig.VERSION_CODE.toString())

            if (isBackendApi) {
                reqBuilder.header("Accept", "application/json")
                val token = runCatching { supabase.auth.currentAccessTokenOrNull() }.getOrNull()
                if (!token.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                val deviceSessionId = runCatching {
                    secureStorage.getString(KEY_DEVICE_SESSION_ID)
                }.getOrNull()
                if (!deviceSessionId.isNullOrBlank()) {
                    reqBuilder.header("X-Device-Session", deviceSessionId)
                }
            }
            chain.proceed(reqBuilder.build())
        }

        val builder = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("Authorization")
                    redactHeader("Cookie")
                    redactHeader("X-Device-Session")
                }
            )
        }

        return builder.build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(AppConfig.apiBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideCourseHubApi(retrofit: Retrofit): CourseHubApi =
        retrofit.create(CourseHubApi::class.java)
}
