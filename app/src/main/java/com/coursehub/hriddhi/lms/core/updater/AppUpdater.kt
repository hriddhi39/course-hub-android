package com.coursehub.hriddhi.lms.core.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.coursehub.hriddhi.lms.BuildConfig
import com.coursehub.hriddhi.lms.core.config.AppConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val sha256Checksum: String? = null,
    val isMandatory: Boolean = false,
    val mandatoryReason: String? = null,
    val publishedAt: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class ServerReleaseDto(
    val id: String = "",
    val platform: String = "android",
    @SerialName("version_number") val versionNumber: String = "",
    @SerialName("build_number") val buildNumber: Int = 0,
    @SerialName("release_title") val releaseTitle: String = "",
    @SerialName("release_notes") val releaseNotes: String = "",
    @SerialName("apk_download_url") val apkDownloadUrl: String? = null,
    @SerialName("sha256_checksum") val sha256Checksum: String? = null,
    @SerialName("release_date") val releaseDate: String = "",
    @SerialName("update_mode") val updateMode: String = "normal",
    @SerialName("mandatory_reason") val mandatoryReason: String? = null,
    @SerialName("minimum_supported_version") val minimumSupportedVersion: String? = null
)

@Serializable
private data class ServerUpdateCheckResponse(
    val updateAvailable: Boolean = false,
    val isMandatory: Boolean = false,
    val mandatoryReason: String? = null,
    val release: ServerReleaseDto? = null
)

@Serializable
private data class UpdateEventReportDto(
    val platform: String = "android",
    val event: String,
    val installedVersion: String,
    val installedBuild: Int,
    val error: String? = null
)

sealed interface UpdateDownloadState {
    data class Downloading(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState
    data object Verifying : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

object UpdateVersionComparator {
    fun isNewer(
        installedVersionCode: Int,
        installedVersionName: String,
        remoteVersionCode: Int,
        remoteVersionName: String
    ): Boolean {
        if (remoteVersionCode > installedVersionCode) return true
        val localParts = parseSemVer(installedVersionName)
        val remoteParts = parseSemVer(remoteVersionName)
        for (i in 0 until maxOf(localParts.size, remoteParts.size)) {
            val l = localParts.getOrElse(i) { 0 }
            val r = remoteParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    fun parseSemVer(version: String): List<Int> =
        version.removePrefix("v")
            .substringBefore("-")
            .split(".")
            .mapNotNull { it.toIntOrNull() }
}

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val supabase: SupabaseClient
) {
    // Dedicated clean client so Supabase Bearer tokens are NEVER sent to GitHub API
    private val publicHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Suppress("DEPRECATION")
    fun getVerifiedInstalledVersion(): Pair<Int, String> {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                info.versionCode
            }
            val name = info.versionName ?: AppConfig.versionName
            code to name
        }.getOrElse { AppConfig.versionCode to AppConfig.versionName }
    }

    suspend fun reportUpdateEvent(
        event: String,
        errorDetail: String? = null
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val base = AppConfig.apiBaseUrl
            if (!base.startsWith("https://")) return@runCatching
            val (installedCode, installedName) = getVerifiedInstalledVersion()
            val payload = json.encodeToString(
                UpdateEventReportDto(
                    platform = "android",
                    event = event,
                    installedVersion = installedName,
                    installedBuild = installedCode,
                    error = errorDetail?.takeIf { it.isNotBlank() }
                )
            )
            val token = runCatching { supabase.auth.currentAccessTokenOrNull() }.getOrNull()
            val reqBuilder = Request.Builder()
                .url("${base}api/updates/check")
                .header("User-Agent", "CourseHub-Android/$installedName")
                .header("X-App-Version", installedName)
                .header("X-App-Build", installedCode.toString())
                .post(payload.toRequestBody("application/json".toMediaType()))
            if (!token.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }
            val req = reqBuilder.build()
            publicHttpClient.newCall(req).execute().close()
        }
    }

    private sealed interface ServerCheckOutcome {
        data class UpdateAvailable(val info: AppUpdateInfo) : ServerCheckOutcome
        data object UpToDate : ServerCheckOutcome
        data object Unavailable : ServerCheckOutcome
    }

    private fun fetchFromBackendServer(installedCode: Int, installedName: String): ServerCheckOutcome {
        val base = AppConfig.apiBaseUrl
        if (!base.startsWith("https://")) return ServerCheckOutcome.Unavailable
        val url = "${base}api/updates/check?platform=android&currentVersion=${Uri.encode(installedName)}&currentBuild=$installedCode"
        val token = runCatching { supabase.auth.currentAccessTokenOrNull() }.getOrNull()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "CourseHub-Android/$installedName")
            .header("X-App-Version", installedName)
            .header("X-App-Build", installedCode.toString())
            .get()
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        val req = reqBuilder.build()
        return runCatching {
            publicHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use ServerCheckOutcome.Unavailable
                val raw = res.body?.string() ?: return@use ServerCheckOutcome.Unavailable
                val parsed = json.decodeFromString<ServerUpdateCheckResponse>(raw)
                // Server responded authoritatively: app is already up-to-date -> NEVER fall back to private GitHub API (avoids HTTP 403)
                if (!parsed.updateAvailable || parsed.release == null) {
                    return@use ServerCheckOutcome.UpToDate
                }
                val rel = parsed.release
                val dlUrl = rel.apkDownloadUrl?.trim().orEmpty()
                if (!dlUrl.startsWith("https://")) {
                    return@use ServerCheckOutcome.UpToDate
                }
                ServerCheckOutcome.UpdateAvailable(
                    AppUpdateInfo(
                        versionCode = rel.buildNumber,
                        versionName = rel.versionNumber,
                        releaseNotes = buildString {
                            if (rel.releaseTitle.isNotBlank()) appendLine(rel.releaseTitle)
                            if (rel.releaseNotes.isNotBlank()) append(rel.releaseNotes)
                        }.ifBlank { "Security, performance, and feature improvements." },
                        apkDownloadUrl = dlUrl,
                        sha256Checksum = rel.sha256Checksum?.takeIf { it.isNotBlank() },
                        isMandatory = parsed.isMandatory || rel.updateMode.equals("mandatory", ignoreCase = true),
                        mandatoryReason = parsed.mandatoryReason ?: rel.mandatoryReason,
                        publishedAt = rel.releaseDate
                    )
                )
            }
        }.getOrDefault(ServerCheckOutcome.Unavailable)
    }

    suspend fun checkForUpdate(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            if (AppConfig.isPlayStoreBuild) return@runCatching null

            val (installedCode, installedName) = getVerifiedInstalledVersion()

            // 1. Authoritative Course Hub server release metadata first
            val updateInfo = when (val serverOutcome = fetchFromBackendServer(installedCode, installedName)) {
                is ServerCheckOutcome.UpdateAvailable -> serverOutcome.info
                is ServerCheckOutcome.UpToDate -> return@runCatching null
                is ServerCheckOutcome.Unavailable -> when {
                    AppConfig.updateManifestUrl.startsWith("https://") ->
                        fetchFromCustomManifest(AppConfig.updateManifestUrl)
                    AppConfig.updateRepoOwner.isNotBlank() && AppConfig.updateRepoName.isNotBlank() ->
                        fetchFromGitHubReleases(AppConfig.updateRepoOwner, AppConfig.updateRepoName)
                    else -> null
                }
            } ?: return@runCatching null

            val newer = UpdateVersionComparator.isNewer(
                installedVersionCode = installedCode,
                installedVersionName = installedName,
                remoteVersionCode = updateInfo.versionCode,
                remoteVersionName = updateInfo.versionName
            )
            if (newer) updateInfo else null
        }
    }

    private fun fetchFromCustomManifest(url: String): AppUpdateInfo? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "CourseHub-Android/${AppConfig.versionName}")
            .get()
            .build()
        publicHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("Update manifest returned HTTP ${res.code}.")
            val body = res.body?.string() ?: return null
            return json.decodeFromString<AppUpdateInfo>(body)
        }
    }

    private fun fetchFromGitHubReleases(owner: String, repo: String): AppUpdateInfo? {
        val latestUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val latestReq = Request.Builder()
            .url(latestUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "CourseHub-Android/${AppConfig.versionName}")
            .get()
            .build()

        var release: GitHubReleaseDto? = null
        publicHttpClient.newCall(latestReq).execute().use { res ->
            if (res.isSuccessful) {
                val raw = res.body?.string()
                if (!raw.isNullOrBlank()) {
                    release = json.decodeFromString<GitHubReleaseDto>(raw)
                }
            }
        }

        if (release == null) {
            val listUrl = "https://api.github.com/repos/$owner/$repo/releases?per_page=1"
            val listReq = Request.Builder()
                .url(listUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CourseHub-Android/${AppConfig.versionName}")
                .get()
                .build()
            publicHttpClient.newCall(listReq).execute().use { res ->
                when {
                    res.code == 404 -> error("No public GitHub Release found for $owner/$repo. Make sure the repo is Public and a Release with .apk is published.")
                    !res.isSuccessful -> error("GitHub Releases API returned HTTP ${res.code}.")
                    else -> {
                        val raw = res.body?.string().orEmpty()
                        val list = runCatching { json.decodeFromString<List<GitHubReleaseDto>>(raw) }.getOrDefault(emptyList())
                        release = list.firstOrNull()
                            ?: error("No GitHub Release published yet. Create a Release (e.g. tag v2.3.0) with your .apk attached.")
                    }
                }
            }
        }

        val resolved = release ?: return null
        val apkAsset = resolved.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true)
        } ?: resolved.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: error("Latest release (${resolved.tagName}) does not have an .apk file attached.")

        val shaAsset = resolved.assets.firstOrNull { it.name.endsWith(".sha256", ignoreCase = true) }
        val checksum = shaAsset?.let { fetchSha256Text(it.browserDownloadUrl) }
            ?: Regex("""SHA256:\s*([a-fA-F0-9]{64})""").find(resolved.body)?.groupValues?.get(1)

        val bodyVersionName = Regex("""VERSION_NAME:\s*([0-9]+\.[0-9]+(?:\.[0-9]+)?)""")
            .find(resolved.body)?.groupValues?.get(1)
        val parsedTagVersion = bodyVersionName
            ?: resolved.tagName.removePrefix("v").ifBlank { resolved.name }
        val explicitVersionCode = Regex("""VERSION_CODE:\s*(\d+)""")
            .find(resolved.body)?.groupValues?.get(1)?.toIntOrNull()
        if (explicitVersionCode != null && explicitVersionCode <= AppConfig.versionCode) {
            return null
        }
        val versionCode = explicitVersionCode
            ?: if (UpdateVersionComparator.isNewer(AppConfig.versionCode, AppConfig.versionName, AppConfig.versionCode, parsedTagVersion)) {
                AppConfig.versionCode + 1
            } else {
                AppConfig.versionCode
            }
        val isMandatory = resolved.body.contains("[MANDATORY]", ignoreCase = true)

        return AppUpdateInfo(
            versionCode = versionCode,
            versionName = parsedTagVersion,
            releaseNotes = resolved.body.ifBlank { "Performance, liquid glass UI, and security improvements." },
            apkDownloadUrl = apkAsset.browserDownloadUrl,
            sha256Checksum = checksum,
            isMandatory = isMandatory,
            mandatoryReason = if (isMandatory) "This update contains critical security or compatibility fixes." else null,
            publishedAt = resolved.publishedAt
        )
    }

    private fun fetchSha256Text(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "CourseHub-Android/${AppConfig.versionName}")
            .get()
            .build()
        publicHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching null
            res.body?.string()?.trim()?.split(Regex("""\s+"""))?.firstOrNull()?.takeIf { it.length == 64 }
        }
    }.getOrNull()

    fun downloadAndVerifyApk(update: AppUpdateInfo): Flow<UpdateDownloadState> = flow {
        if (!update.apkDownloadUrl.startsWith("https://")) {
            emit(UpdateDownloadState.Error("Blocked insecure update URL. HTTPS is required."))
            return@flow
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetApk = File(updatesDir, "coursehub-v${update.versionName}.apk")
        if (targetApk.exists()) targetApk.delete()

        val req = Request.Builder()
            .url(update.apkDownloadUrl)
            .header("User-Agent", "CourseHub-Android/${AppConfig.versionName}")
            .get()
            .build()
        try {
            publicHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    emit(UpdateDownloadState.Error("Download failed (HTTP ${res.code})."))
                    return@flow
                }
                val body = res.body ?: run {
                    emit(UpdateDownloadState.Error("Empty APK download response."))
                    return@flow
                }
                val total = body.contentLength().coerceAtLeast(1L)
                var downloaded = 0L
                val digest = MessageDigest.getInstance("SHA-256")

                body.byteStream().use { input ->
                    FileOutputStream(targetApk).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            emit(UpdateDownloadState.Downloading(pct, downloaded, total))
                        }
                    }
                }

                emit(UpdateDownloadState.Verifying)

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedSha = update.sha256Checksum?.trim()?.lowercase()
                if (!expectedSha.isNullOrBlank() && actualSha != expectedSha) {
                    targetApk.delete()
                    emit(UpdateDownloadState.Error("Security verification failed: APK SHA-256 checksum mismatch."))
                    return@flow
                }

                if (!BuildConfig.DEBUG && !verifyApkMatchesInstalledSigner(targetApk)) {
                    targetApk.delete()
                    emit(UpdateDownloadState.Error("Security verification failed: APK signing certificate does not match."))
                    return@flow
                }

                val apkVersionCode = extractApkVersionCode(targetApk)
                if (apkVersionCode != null && apkVersionCode <= AppConfig.versionCode) {
                    targetApk.delete()
                    emit(
                        UpdateDownloadState.Error(
                            "Downloaded APK (code $apkVersionCode) is not newer than installed app (v${AppConfig.versionName}, code ${AppConfig.versionCode}). Update app/build.gradle.kts on main before releasing."
                        )
                    )
                    return@flow
                }

                emit(UpdateDownloadState.ReadyToInstall(targetApk))
            }
        } catch (e: Exception) {
            targetApk.delete()
            emit(UpdateDownloadState.Error(e.message ?: "Update download failed."))
        }
    }.flowOn(Dispatchers.IO)

    @Suppress("DEPRECATION")
    private fun verifyApkMatchesInstalledSigner(apkFile: File): Boolean {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val installedInfo = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return false
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false

        if (archiveInfo.packageName != context.packageName) return false

        val installedDigests = extractSignerDigests(installedInfo)
        val archiveDigests = extractSignerDigests(archiveInfo)
        if (installedDigests.isEmpty() || archiveDigests.isEmpty()) return false

        return installedDigests.any { it in archiveDigests }
    }

    @Suppress("DEPRECATION")
    private fun extractApkVersionCode(apkFile: File): Long? {
        val archiveInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0) ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                (if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory).orEmpty()
            } else {
                info.signatures.orEmpty()
            }
        } else {
            info.signatures.orEmpty()
        }
        return sigs.map { sig ->
            MessageDigest.getInstance("SHA-256")
                .digest(sig.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun createInstallPermissionIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createInstallApkIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
