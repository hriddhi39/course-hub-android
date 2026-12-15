package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.util.Xml
import com.coursehub.hriddhi.lms.core.database.CachedDocumentEntity
import com.coursehub.hriddhi.lms.core.database.DocumentDao
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.data.model.AppRole
import com.coursehub.hriddhi.lms.data.model.CourseDto
import com.coursehub.hriddhi.lms.data.model.DocumentAccessResponse
import com.coursehub.hriddhi.lms.data.model.DocumentDto
import com.coursehub.hriddhi.lms.data.model.DocumentStudentAccessDto
import com.coursehub.hriddhi.lms.data.model.EnrollmentDto
import com.coursehub.hriddhi.lms.data.model.UserRoleDto
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.Instant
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

    private suspend fun resolveIsAdmin(userId: String?): Boolean {
        if (userId.isNullOrBlank()) return false
        return runCatching {
            supabase.postgrest["user_roles"]
                .select { filter { eq("user_id", userId) } }
                .decodeList<UserRoleDto>()
                .any { AppRole.fromWire(it.role) in AppRole.ADMIN_SET }
        }.getOrDefault(false)
    }

    suspend fun refreshDocuments(userId: String? = null, isAdminOverride: Boolean? = null): Result<Unit> = runCatching {
        val effectiveUid = userId ?: runCatching { supabase.auth.currentUserOrNull()?.id }.getOrNull()
        val isAdminUser = isAdminOverride ?: resolveIsAdmin(effectiveUid)

        val docs = supabase.postgrest["documents"]
            .select { order("created_at", Order.DESCENDING) }
            .decodeList<DocumentDto>()

        val visibleDocs = if (isAdminUser) {
            docs
        } else {
            val nowInstant = Instant.now()
            val (directDocIds, accessibleCourseIds) = coroutineScope {
                val directDef = async {
                    if (effectiveUid.isNullOrBlank()) emptySet()
                    else runCatching {
                        supabase.postgrest["document_student_access"]
                            .select { filter { eq("user_id", effectiveUid) } }
                            .decodeList<DocumentStudentAccessDto>()
                            .map { it.documentId }
                            .toSet()
                    }.getOrDefault(emptySet())
                }
                val enrollDef = async {
                    if (effectiveUid.isNullOrBlank()) emptySet()
                    else runCatching {
                        supabase.postgrest["enrollments"]
                            .select {
                                filter {
                                    eq("user_id", effectiveUid)
                                    eq("status", "active")
                                }
                            }.decodeList<EnrollmentDto>()
                            .filter { e ->
                                e.expiresAt.isNullOrBlank() || runCatching {
                                    Instant.parse(e.expiresAt).isAfter(nowInstant)
                                }.getOrDefault(true)
                            }
                            .map { it.courseId }
                            .toSet()
                    }.getOrDefault(emptySet())
                }
                val freeCoursesDef = async {
                    runCatching {
                        supabase.postgrest["courses"]
                            .select {
                                filter {
                                    eq("is_free", true)
                                    eq("publication_status", "published")
                                }
                            }.decodeList<CourseDto>()
                            .map { it.id }
                            .toSet()
                    }.getOrDefault(emptySet())
                }
                directDef.await() to (enrollDef.await() + freeCoursesDef.await())
            }

            docs.filter { d ->
                val notExpired = d.expiresAt.isNullOrBlank() || runCatching {
                    Instant.parse(d.expiresAt).isAfter(nowInstant)
                }.getOrDefault(true)
                if (d.isHidden || !notExpired) false
                else if (d.accessMode.equals("selected_students", ignoreCase = true)) d.id in directDocIds
                else d.courseId in accessibleCourseIds
            }
        }

        val remoteIds = visibleDocs.map { it.id }.toSet()
        val existingDocs = documentDao.getAllDocumentsSnapshot()
        existingDocs.filter { it.id !in remoteIds }.forEach { stale ->
            stale.localFilePath?.let { path -> runCatching { File(path).delete() } }
        }

        val entities = visibleDocs.map { d ->
            CachedDocumentEntity(
                id = d.id,
                courseId = d.courseId,
                title = d.title,
                category = d.category,
                fileType = d.fileType,
                fileSizeBytes = d.fileSizeBytes,
                allowDownload = false,
                isHidden = d.isHidden,
                accessMode = d.accessMode.ifBlank { "course_enrolled" },
                localFilePath = null,
                downloadProgress = 0,
                createdAt = d.createdAt
            )
        }
        documentDao.replaceAllDocuments(entities)
        Unit
    }

    /**
     * Fetches an authorized document strictly into private temporary preview cache (View-Only).
     * Never exports files externally or persists permanent user downloads.
     */
    suspend fun fetchDocumentForViewing(docId: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val access = runCatching {
                    api.getDocumentSignedAccess(docId)
                }.getOrElse {
                    val uid = runCatching { supabase.auth.currentUserOrNull()?.id }.getOrNull()
                    val isAdminUser = resolveIsAdmin(uid)
                    val remoteDoc = supabase.postgrest["documents"]
                        .select { filter { eq("id", docId) } }
                        .decodeSingleOrNull<DocumentDto>()
                        ?: error("Document record not found.")

                    if (!isAdminUser) {
                        if (remoteDoc.isHidden) error("This document is currently hidden by the administrator.")
                        val isExpired = !remoteDoc.expiresAt.isNullOrBlank() && runCatching {
                            Instant.parse(remoteDoc.expiresAt).isBefore(Instant.now())
                        }.getOrDefault(false)
                        if (isExpired) error("Document access has expired.")
                        if (remoteDoc.accessMode.equals("selected_students", ignoreCase = true)) {
                            val hasDirect = !uid.isNullOrBlank() && runCatching {
                                supabase.postgrest["document_student_access"]
                                    .select {
                                        filter {
                                            eq("document_id", docId)
                                            eq("user_id", uid)
                                        }
                                    }.decodeList<DocumentStudentAccessDto>()
                                    .isNotEmpty()
                            }.getOrDefault(false)
                            if (!hasDirect) error("You do not have direct student access to this document.")
                        }
                    }

                    val signedUrl = supabase.storage
                        .from("course-documents")
                        .createSignedUrl(remoteDoc.storagePath, 10.minutes)
                    DocumentAccessResponse(
                        signedUrl = signedUrl,
                        allowDownload = false,
                        fileType = remoteDoc.fileType
                    )
                }

                val targetDir = File(context.cacheDir, "protected_preview").apply { mkdirs() }
                val ext = access.fileType.lowercase().ifBlank { "pdf" }
                val targetFile = File(targetDir, "$docId.$ext")

                if (targetFile.exists() && targetFile.length() > 0L) {
                    val ageMs = System.currentTimeMillis() - targetFile.lastModified()
                    if (ageMs in 0L..(10 * 60 * 1000L)) {
                        return@runCatching targetFile
                    }
                }

                val req = Request.Builder().url(access.signedUrl).get().build()
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("Could not load authorized document (HTTP ${res.code}).")
                    val body = res.body ?: error("Empty document stream.")
                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var n: Int
                            while (input.read(buf).also { n = it } != -1) {
                                output.write(buf, 0, n)
                            }
                        }
                    }
                }
                targetFile
            }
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
                                        currentPara.append(parser.nextText())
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
        val legacyOfflineBytes = File(context.filesDir, "documents").walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        previewBytes + legacyOfflineBytes
    }

    suspend fun clearAllLocalCaches() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "protected_preview").deleteRecursively()
        File(context.filesDir, "documents").deleteRecursively()
        documentDao.clearOfflineLocalPathsOnly()
    }
}
