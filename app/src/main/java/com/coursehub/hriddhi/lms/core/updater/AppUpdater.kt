package com.coursehub.hriddhi.lms.core.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.coursehub.hriddhi.lms.core.config.AppConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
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
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    /**
     * Checks either a configurable custom JSON manifest endpoint OR GitHub Releases API.
     * For future Google Play Store builds (AppConfig.isPlayStoreBuild), defers to Play In-App Updates.
     */
    suspend fun checkForUpdate(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            if (AppConfig.isPlayStoreBuild) {
                return@runCatching null
            }

            val updateInfo = when {
                AppConfig.updateManifestUrl.startsWith("https://") -> fetchFromCustomManifest(AppConfig.updateManifestUrl)
                AppConfig.updateRepoOwner.isNotBlank() && AppConfig.updateRepoName.isNotBlank() ->
                    fetchFromGitHubReleases(AppConfig.updateRepoOwner, AppConfig.updateRepoName)
                else -> null
            } ?: return@runCatching null

            val newer = UpdateVersionComparator.isNewer(
                installedVersionCode = AppConfig.versionCode,
                installedVersionName = AppConfig.versionName,
                remoteVersionCode = updateInfo.versionCode,
                remoteVersionName = updateInfo.versionName
            )
            if (newer) updateInfo else null
        }
    }

    private fun fetchFromCustomManifest(url: String): AppUpdateInfo? {
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.string() ?: return null
            return json.decodeFromString<AppUpdateInfo>(body)
        }
    }

    private fun fetchFromGitHubReleases(owner: String, repo: String): AppUpdateInfo? {
        val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val raw = res.body?.string() ?: return null
            val release = json.decodeFromString<GitHubReleaseDto>(raw)
            val apkAsset = release.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true)
            } ?: release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: return null

            val shaAsset = release.assets.firstOrNull { it.name.endsWith(".sha256", ignoreCase = true) }
            val checksum = shaAsset?.let { fetchSha256Text(it.browserDownloadUrl) }
                ?: Regex("SHA256:\\s*([a-fA-F0-9]{64})").find(release.body)?.groupValues?.get(1)

            val versionCode = Regex("VERSION_CODE:\\s*(\\d+)").find(release.body)?.groupValues?.get(1)?.toIntOrNull()
                ?: (AppConfig.versionCode + 1)
            val isMandatory = release.body.contains("[MANDATORY]", ignoreCase = true)

            return AppUpdateInfo(
                versionCode = versionCode,
                versionName = release.tagName.removePrefix("v").ifBlank { release.name },
                releaseNotes = release.body.ifBlank { "Performance, security, and UI enhancements." },
                apkDownloadUrl = apkAsset.browserDownloadUrl,
                sha256Checksum = checksum,
                isMandatory = isMandatory,
                mandatoryReason = if (isMandatory) "This update contains critical security or compatibility fixes." else null,
                publishedAt = release.publishedAt
            )
        }
    }

    private fun fetchSha256Text(url: String): String? = runCatching {
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching null
            res.body?.string()?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.length == 64 }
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

        val req = Request.Builder().url(update.apkDownloadUrl).get().build()
        try {
            okHttpClient.newCall(req).execute().use { res ->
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

                // 1. Verify SHA-256 checksum if provided
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedSha = update.sha256Checksum?.trim()?.lowercase()
                if (!expectedSha.isNullOrBlank() && actualSha != expectedSha) {
                    targetApk.delete()
                    emit(UpdateDownloadState.Error("Security verification failed: APK SHA-256 checksum mismatch."))
                    return@flow
                }

                // 2. Verify APK package ID & signing certificate match the currently installed app
                if (!verifyApkMatchesInstalledSigner(targetApk)) {
                    targetApk.delete()
                    emit(UpdateDownloadState.Error("Security verification failed: APK signing certificate does not match this Course Hub installation."))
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
            PackageManager.GET_SIGNING_CERTIFICATES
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
    private fun extractSignerDigests(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            (if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory).orEmpty()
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
