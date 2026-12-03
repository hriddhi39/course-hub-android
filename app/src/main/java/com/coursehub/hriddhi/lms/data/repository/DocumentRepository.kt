package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.util.Xml
import com.coursehub.hriddhi.lms.core.database.CachedDocumentEntity
import com.coursehub.hriddhi.lms.core.database.DocumentDao
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.network.toReadableApiMessage
import com.coursehub.hriddhi.lms.data.model.DocumentDto
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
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

        val remoteIds = docs.map { it.id }.toSet()
        val existingDocs = documentDao.getAllDocumentsSnapshot()
        existingDocs.filter { it.id !in remoteIds }.forEach { stale ->
            stale.localFilePath?.let { path -> runCatching { File(path).delete() } }
        }

        val existingMap = existingDocs.associateBy { it.id }
        val entities = docs.map { d ->
            val existing = existingMap[d.id]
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
        documentDao.replaceAllDocuments(entities)
        Unit
    }

    suspend fun fetchDocumentForViewing(docId: String, saveForOffline: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cached = documentDao.getDocument(docId)
                if (cached?.localFilePath != null) {
                    val file = File(cached.localFilePath)
                    if (file.exists() && file.length() > 0L) return@runCatching file
                }

                val access = runCatching {
                    api.getDocumentSignedAccess(docId)
                }.getOrElse {
                    val remoteDoc = supabase.postgrest["documents"]
                        .select { filter { eq("id", docId) } }
                        .decodeSingleOrNull<DocumentDto>()
                        ?: error("Document record not found.")
                    val signedUrl = supabase.storage
                        .from("course-documents")
                        .createSignedUrl(remoteDoc.storagePath, 1.hours)
                    com.coursehub.hriddhi.lms.data.model.DocumentAccessResponse(
                        signedUrl = signedUrl,
                        allowDownload = remoteDoc.allowDownload,
                        fileType = remoteDoc.fileType
                    )
                }
                val persist = saveForOffline && access.allowDownload
                val targetDir = if (persist) {
                    File(context.filesDir, "documents").apply { mkdirs() }
                } else {
                    File(context.cacheDir, "protected_preview").apply { mkdirs() }
                }
                val ext = access.fileType.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "pdf" }
                val targetFile = File(targetDir, "$docId.$ext")
                val tempFile = File(targetDir, "$docId.$ext.tmp")
                if (tempFile.exists()) tempFile.delete()

                try {
                    val req = Request.Builder().url(access.signedUrl).get().build()
                    okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) error("Could not download authorized document (HTTP ${res.code}).")
                        val body = res.body ?: error("Empty document stream.")
                        val total = body.contentLength()
                        var readTotal = 0L
                        var lastPct = -1

                        body.byteStream().use { input ->
                            FileOutputStream(tempFile).use { output ->
                                val buf = ByteArray(16 * 1024)
                                var n: Int
                                while (input.read(buf).also { n = it } != -1) {
                                    output.write(buf, 0, n)
                                    readTotal += n
                                    if (persist) {
                                        val pct = if (total > 0L) {
                                            ((readTotal * 100) / total).toInt().coerceIn(1, 99)
                                        } else {
                                            50
                                        }
                                        if (pct != lastPct) {
                                            lastPct = pct
                                            documentDao.updateDownloadStatus(docId, null, pct)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                } catch (e: Exception) {
                    tempFile.delete()
                    if (persist) documentDao.updateDownloadStatus(docId, null, 0)
                    throw e
                }

                if (persist) {
                    documentDao.updateDownloadStatus(docId, targetFile.absolutePath, 100)
                }
                targetFile
            }.recoverCatching { e ->
                throw IllegalStateException(e.toReadableApiMessage("Unable to open document."), e)
            }
        }

    suspend fun removeOfflineDownload(docId: String) = withContext(Dispatchers.IO) {
        val doc = documentDao.getDocument(docId)
        doc?.localFilePath?.let { runCatching { File(it).delete() } }
        documentDao.updateDownloadStatus(docId, null, 0)
    }

    /**
     * Native in-app DOCX XML extractor (parses word/document.xml cleanly with zero external app export).
     */
    suspend fun extractDocxParagraphs(file: File): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val paragraphs = mutableListOf<String>()
            ZipInputStream(FileInputStream(file)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val parser = Xml.newPullParser()
                        parser.setInput(zis, "UTF-8")
                        var event = parser.eventType
                        val currentPara = StringBuilder()
                        while (event != XmlPullParser.END_DOCUMENT) {
                            when (event) {
                                XmlPullParser.START_TAG -> {
                                    if (parser.name == "t" || parser.name.endsWith(":t")) {
                                        val txt = parser.nextText()
                                        currentPara.append(txt)
                                    } else if (parser.name == "br" || parser.name.endsWith(":br")) {
                                        currentPara.append("\n")
                                    }
                                }
                                XmlPullParser.END_TAG -> {
                                    if (parser.name == "p" || parser.name.endsWith(":p")) {
                                        val line = currentPara.toString().trim()
                                        if (line.isNotEmpty()) paragraphs.add(line)
                                        currentPara.clear()
                                    }
                                }
                            }
                            event = parser.next()
                        }
                        break
                    }
                    entry = zis.nextEntry
                }
            }
            paragraphs
        }.getOrDefault(emptyList())
    }

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        val previewBytes = File(context.cacheDir, "protected_preview").walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        val offlineBytes = File(context.filesDir, "documents").walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        previewBytes + offlineBytes
    }

    suspend fun clearAllLocalCaches() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "protected_preview").deleteRecursively()
        File(context.filesDir, "documents").deleteRecursively()
        documentDao.clearDocuments()
    }
}
