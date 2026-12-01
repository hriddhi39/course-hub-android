package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import com.coursehub.hriddhi.lms.core.database.CachedDocumentEntity
import com.coursehub.hriddhi.lms.core.database.DocumentDao
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.data.model.DocumentDto
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
    private val api: CourseHubApi,
    private val okHttpClient: OkHttpClient,
    private val documentDao: DocumentDao
) {
    fun observeAllDocuments(): Flow<List<CachedDocumentEntity>> = documentDao.observeAllDocuments()
    fun observeCourseDocuments(courseId: String): Flow<List<CachedDocumentEntity>> = documentDao.observeCourseDocuments(courseId)
    fun observeDownloadedDocuments(): Flow<List<CachedDocumentEntity>> = documentDao.observeDownloadedDocuments()

    suspend fun refreshDocuments(): Result<Unit> = runCatching {
        val docs = supabase.postgrest["documents"]
            .select { order("created_at", Order.DESCENDING) }
            .decodeList<DocumentDto>()

        val entities = docs.map { d ->
            val existing = documentDao.getDocument(d.id)
            val validLocal = existing?.localFilePath?.takeIf { File(it).exists() }
            CachedDocumentEntity(
                id = d.id,
                courseId = d.courseId,
                title = d.title,
                category = d.category,
                fileType = d.fileType,
                fileSizeBytes = d.fileSizeBytes,
                allowDownload = d.allowDownload,
                localFilePath = validLocal,
                downloadProgress = if (validLocal != null) 100 else 0,
                createdAt = d.createdAt
            )
        }
        documentDao.upsertDocuments(entities)
    }

    /**
     * Fetches a backend-authorized short-lived signed URL (5 min) and streams the file into
     * app-private storage. Respects allow_download for persistent offline caching vs temp viewing.
     */
    suspend fun fetchDocumentForViewing(docId: String, saveForOffline: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cached = documentDao.getDocument(docId)
                if (cached?.localFilePath != null) {
                    val file = File(cached.localFilePath)
                    if (file.exists() && file.length() > 0L) return@runCatching file
                }

                val access = api.getDocumentSignedAccess(docId)
                val persist = saveForOffline && access.allowDownload
                val targetDir = if (persist) {
                    File(context.filesDir, "documents").apply { mkdirs() }
                } else {
                    File(context.cacheDir, "protected_preview").apply { mkdirs() }
                }
                val ext = access.fileType.lowercase().ifBlank { "pdf" }
                val targetFile = File(targetDir, "$docId.$ext")

                val req = Request.Builder().url(access.signedUrl).get().build()
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("Could not download authorized document (HTTP ${res.code}).")
                    val body = res.body ?: error("Empty document stream.")
                    val total = body.contentLength().coerceAtLeast(1L)
                    var readTotal = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var n: Int
                            while (input.read(buf).also { n = it } != -1) {
                                output.write(buf, 0, n)
                                readTotal += n
                                if (persist) {
                                    val pct = ((readTotal * 100) / total).toInt().coerceIn(1, 99)
                                    documentDao.updateDownloadStatus(docId, null, pct)
                                }
                            }
                        }
                    }
                }

                if (persist) {
                    documentDao.updateDownloadStatus(docId, targetFile.absolutePath, 100)
                }
                targetFile
            }
        }

    suspend fun removeOfflineDownload(docId: String) = withContext(Dispatchers.IO) {
        val doc = documentDao.getDocument(docId)
        doc?.localFilePath?.let { runCatching { File(it).delete() } }
        documentDao.updateDownloadStatus(docId, null, 0)
    }
}
