package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.net.Uri
import com.coursehub.hriddhi.lms.core.database.BookmarkDao
import com.coursehub.hriddhi.lms.core.database.CourseDao
import com.coursehub.hriddhi.lms.core.database.DocumentDao
import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import java.io.File
import com.coursehub.hriddhi.lms.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdminRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: CourseHubApi,
    private val supabase: SupabaseClient,
    private val courseDao: CourseDao,
    private val bookmarkDao: BookmarkDao,
    private val documentDao: DocumentDao
) {
    suspend fun getStudents(): Result<List<AdminStudentDto>> = runCatching {
        api.getAdminStudents().students
    }

    suspend fun createStudent(fullName: String, email: String, tempPassword: String, phone: String?): Result<Unit> =
        runCatching {
            api.performStudentAction(
                AdminStudentActionRequest(
                    action = "create",
                    fullName = fullName.trim(),
                    email = email.trim().lowercase(),
                    tempPassword = tempPassword,
                    phone = phone?.trim()?.ifBlank { null }
                )
            )
            Unit
        }

    suspend fun setStudentSuspended(userId: String, suspend: Boolean, reason: String? = null): Result<Unit> =
        runCatching {
            api.performStudentAction(
                AdminStudentActionRequest(
                    action = if (suspend) "suspend" else "activate",
                    userId = userId,
                    reason = reason
                )
            )
            Unit
        }

    suspend fun resetStudentPassword(userId: String, tempPassword: String): Result<Unit> = runCatching {
        api.performStudentAction(
            AdminStudentActionRequest(
                action = "reset_password",
                userId = userId,
                tempPassword = tempPassword,
                forceChange = true
            )
        )
        Unit
    }

    suspend fun terminateUserSessions(userId: String): Result<Unit> = runCatching {
        api.performStudentAction(AdminStudentActionRequest(action = "terminate_sessions", userId = userId))
        Unit
    }

    suspend fun deleteStudent(userId: String): Result<Unit> = runCatching {
        api.performStudentAction(AdminStudentActionRequest(action = "delete", userId = userId))
        Unit
    }

    suspend fun getCoursesBundle(): Result<AdminCoursesResponse> = runCatching {
        val apiBundle = runCatching { api.getAdminCourses() }.getOrNull()
        val courses = runCatching {
            supabase.postgrest["courses"]
                .select { order("created_at", Order.DESCENDING) }
                .decodeList<CourseDto>()
        }.getOrNull() ?: apiBundle?.courses.orEmpty()

        val subjects = runCatching {
            supabase.postgrest["course_subjects"]
                .select { order("sort_order", Order.ASCENDING) }
                .decodeList<CourseSubjectDto>()
        }.getOrDefault(emptyList())

        val modules = runCatching {
            supabase.postgrest["course_modules"]
                .select { order("sort_order", Order.ASCENDING) }
                .decodeList<CourseModuleDto>()
        }.getOrNull() ?: apiBundle?.modules.orEmpty()

        val lessons = runCatching {
            supabase.postgrest["lessons"]
                .select { order("sort_order", Order.ASCENDING) }
                .decodeList<LessonDto>()
        }.getOrNull() ?: apiBundle?.lessons.orEmpty()

        AdminCoursesResponse(
            courses = courses,
            subjects = subjects,
            modules = modules,
            lessons = lessons,
            categories = apiBundle?.categories.orEmpty()
        )
    }

    suspend fun uploadThumbnailImage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "image/jpeg"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read selected thumbnail image.")
            require(bytes.size <= 5 * 1024 * 1024) { "Thumbnail must be under 5 MB." }
            val ext = mime.substringAfter("/", "jpg")
            val path = "course_thumb_${System.currentTimeMillis()}.$ext"
            val bucket = supabase.storage.from("course-thumbnails")
            bucket.upload(path, bytes) { upsert = true }
            bucket.publicUrl(path)
        }
    }

    suspend fun saveCourse(
        id: String? = null,
        title: String,
        subtitle: String,
        description: String,
        price: Double,
        instructorName: String,
        level: String,
        thumbnailUrl: String? = null,
        structureType: String = "single_subject"
    ): Result<Unit> = runCatching {
        api.performCourseAction(
            AdminCourseActionRequest(
                entity = "course",
                id = id,
                title = title.trim(),
                subtitle = subtitle.trim().ifBlank { null },
                description = description.trim(),
                thumbnail_url = thumbnailUrl?.trim()?.ifBlank { null },
                price = price,
                instructor_name = instructorName.trim().ifBlank { "Course Hub Faculty" },
                level = level,
                publication_status = "published"
            )
        )
        val resolvedType = if (structureType == "multi_subject") "multi_subject" else "single_subject"
        runCatching {
            if (id != null) {
                supabase.postgrest["courses"].update({
                    set("structure_type", resolvedType)
                }) {
                    filter { eq("id", id) }
                }
            } else {
                val latest = supabase.postgrest["courses"]
                    .select {
                        filter { eq("title", title.trim()) }
                        order("created_at", Order.DESCENDING)
                    }
                    .decodeList<CourseDto>()
                    .firstOrNull()
                if (latest != null) {
                    supabase.postgrest["courses"].update({
                        set("structure_type", resolvedType)
                    }) {
                        filter { eq("id", latest.id) }
                    }
                }
            }
        }
        Unit
    }

    suspend fun createSubject(courseId: String, title: String, sortOrder: Int): Result<Unit> = runCatching {
        supabase.postgrest["course_subjects"].insert(
            buildJsonObject {
                put("course_id", courseId)
                put("title", title.trim())
                put("sort_order", sortOrder)
            }
        )
        Unit
    }

    suspend fun updateSubject(subjectId: String, title: String): Result<Unit> = runCatching {
        supabase.postgrest["course_subjects"].update({
            set("title", title.trim())
        }) {
            filter { eq("id", subjectId) }
        }
        Unit
    }

    suspend fun deleteSubject(subjectId: String): Result<Unit> = runCatching {
        supabase.postgrest["course_subjects"].delete {
            filter { eq("id", subjectId) }
        }
        courseDao.deleteLessonsBySubjectId(subjectId)
        Unit
    }

    suspend fun createModule(
        courseId: String,
        title: String,
        sortOrder: Int,
        subjectId: String? = null
    ): Result<Unit> = runCatching {
        val directInsert = runCatching {
            supabase.postgrest["course_modules"].insert(
                buildJsonObject {
                    put("course_id", courseId)
                    put("title", title.trim())
                    put("sort_order", sortOrder)
                    if (!subjectId.isNullOrBlank()) put("subject_id", subjectId)
                }
            )
        }
        if (directInsert.isFailure) {
            api.performCourseAction(
                AdminCourseActionRequest(
                    entity = "module",
                    course_id = courseId,
                    title = title.trim(),
                    sort_order = sortOrder
                )
            )
            if (!subjectId.isNullOrBlank()) {
                val created = supabase.postgrest["course_modules"]
                    .select {
                        filter {
                            eq("course_id", courseId)
                            eq("title", title.trim())
                        }
                    }
                    .decodeList<CourseModuleDto>()
                    .lastOrNull()
                if (created != null) {
                    supabase.postgrest["course_modules"].update({
                        set("subject_id", subjectId)
                    }) {
                        filter { eq("id", created.id) }
                    }
                }
            }
        }
        Unit
    }

    suspend fun updateModule(moduleId: String, title: String): Result<Unit> = runCatching {
        supabase.postgrest["course_modules"].update({
            set("title", title.trim())
        }) {
            filter { eq("id", moduleId) }
        }
        Unit
    }

    suspend fun deleteModule(moduleId: String): Result<Unit> = runCatching {
        supabase.postgrest["course_modules"].delete {
            filter { eq("id", moduleId) }
        }
        courseDao.deleteLessonsByModuleId(moduleId)
        Unit
    }

    suspend fun createLesson(
        courseId: String,
        moduleId: String,
        title: String,
        youtubeUrl: String,
        isPreview: Boolean,
        sortOrder: Int = 0,
        slideUrl: String? = null,
        slideTitle: String? = null,
        documentId: String? = null
    ): Result<Unit> = runCatching {
        val cleanUrl = youtubeUrl.trim()
        val ytId = YouTubeUtils.extractVideoId(cleanUrl)
        val cleanSlideUrl = slideUrl?.trim()?.ifBlank { null }
        val cleanSlideTitle = slideTitle?.trim()?.ifBlank { null }
        val cleanDocId = documentId?.trim()?.ifBlank { null }

        val directInsert = runCatching {
            supabase.postgrest["lessons"].insert(
                buildJsonObject {
                    put("course_id", courseId)
                    put("module_id", moduleId)
                    put("title", title.trim())
                    if (cleanUrl.isNotBlank()) put("youtube_url", cleanUrl)
                    if (ytId != null) put("youtube_video_id", ytId)
                    if (cleanSlideUrl != null) put("slide_url", cleanSlideUrl)
                    if (cleanSlideTitle != null) put("slide_title", cleanSlideTitle)
                    if (cleanDocId != null) put("document_id", cleanDocId)
                    put("sort_order", sortOrder)
                    put("is_preview", isPreview)
                    put("is_published", true)
                }
            )
        }
        if (directInsert.isFailure) {
            api.performCourseAction(
                AdminCourseActionRequest(
                    entity = "lesson",
                    course_id = courseId,
                    module_id = moduleId,
                    title = title.trim(),
                    youtube_url = cleanUrl,
                    sort_order = sortOrder,
                    is_preview = isPreview,
                    is_published = true
                )
            )
            if (cleanSlideUrl != null || cleanSlideTitle != null || cleanDocId != null) {
                val created = supabase.postgrest["lessons"]
                    .select {
                        filter {
                            eq("course_id", courseId)
                            eq("module_id", moduleId)
                            eq("title", title.trim())
                        }
                    }
                    .decodeList<LessonDto>()
                    .lastOrNull()
                if (created != null) {
                    supabase.postgrest["lessons"].update({
                        set("slide_url", cleanSlideUrl)
                        set("slide_title", cleanSlideTitle)
                        set("document_id", cleanDocId)
                    }) {
                        filter { eq("id", created.id) }
                    }
                }
            }
        }
        Unit
    }

    suspend fun updateLesson(
        lessonId: String,
        title: String,
        youtubeUrl: String,
        isPreview: Boolean,
        slideUrl: String? = null,
        slideTitle: String? = null,
        documentId: String? = null
    ): Result<Unit> = runCatching {
        val cleanUrl = youtubeUrl.trim()
        val ytId = YouTubeUtils.extractVideoId(cleanUrl)
        supabase.postgrest["lessons"].update({
            set("title", title.trim())
            set("youtube_url", cleanUrl.ifBlank { null })
            set("youtube_video_id", ytId)
            set("is_preview", isPreview)
            set("slide_url", slideUrl?.trim()?.ifBlank { null })
            set("slide_title", slideTitle?.trim()?.ifBlank { null })
            set("document_id", documentId?.trim()?.ifBlank { null })
        }) {
            filter { eq("id", lessonId) }
        }
        Unit
    }

    suspend fun uploadDocumentAndReturnId(
        uri: Uri,
        fileName: String,
        courseId: String,
        title: String,
        category: String,
        allowDownload: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read selected document.")
            require(bytes.size <= 50 * 1024 * 1024) {
                "File exceeds 50 MB limit. Use a Google Drive link for larger slides."
            }
            val ext = fileName.substringAfterLast(".", "pdf")
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifBlank { "pdf" }
            val safeBase = fileName.substringBeforeLast(".")
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .take(48)
                .ifBlank { "slide" }
            val storagePath = "courses/$courseId/${System.currentTimeMillis()}_${safeBase}.$ext"
            val docId = UUID.randomUUID().toString()

            val bucket = supabase.storage.from("course-documents")
            bucket.upload(storagePath, bytes) { upsert = true }
            supabase.postgrest["documents"].insert(
                buildJsonObject {
                    put("id", docId)
                    put("course_id", courseId)
                    put("title", title.trim())
                    put("category", category.trim().ifBlank { "Lecture Notes" })
                    put("file_type", ext)
                    put("storage_path", storagePath)
                    put("file_size_bytes", bytes.size.toLong())
                    put("allow_download", allowDownload)
                }
            )
            docId
        }
    }

    suspend fun deleteLesson(lessonId: String): Result<Unit> = runCatching {
        supabase.postgrest["lessons"].delete {
            filter { eq("id", lessonId) }
        }
        courseDao.deleteLessonById(lessonId)
        Unit
    }

    suspend fun swapLessonOrder(
        firstId: String,
        firstNewOrder: Int,
        secondId: String,
        secondNewOrder: Int
    ): Result<Unit> = runCatching {
        supabase.postgrest["lessons"].update({
            set("sort_order", firstNewOrder)
        }) {
            filter { eq("id", firstId) }
        }
        supabase.postgrest["lessons"].update({
            set("sort_order", secondNewOrder)
        }) {
            filter { eq("id", secondId) }
        }
        Unit
    }

    suspend fun toggleLessonLock(lessonId: String, locked: Boolean): Result<Unit> = runCatching {
        api.performCourseAction(
            AdminCourseActionRequest(
                entity = "toggle_lesson_lock",
                lesson_id = lessonId,
                is_locked = locked
            )
        )
        Unit
    }

    suspend fun deleteCourse(courseId: String): Result<Unit> = runCatching {
        // 1. Delete all course documents from Supabase Storage ('course-documents')
        runCatching {
            val courseDocs = supabase.postgrest["documents"]
                .select { filter { eq("course_id", courseId) } }
                .decodeList<DocumentDto>()
            val storagePaths = courseDocs.map { it.storagePath }.filter { it.isNotBlank() }
            if (storagePaths.isNotEmpty()) {
                supabase.storage.from("course-documents").delete(storagePaths)
            }
        }

        // 2. Delete course thumbnail from Supabase Storage ('course-thumbnails')
        runCatching {
            val course = supabase.postgrest["courses"]
                .select { filter { eq("id", courseId) } }
                .decodeSingleOrNull<CourseDto>()
            val thumbUrl = course?.thumbnailUrl
            if (!thumbUrl.isNullOrBlank() && thumbUrl.contains("/course-thumbnails/")) {
                val thumbPath = thumbUrl.substringAfter("/course-thumbnails/").substringBefore("?")
                if (thumbPath.isNotBlank()) {
                    supabase.storage.from("course-thumbnails").delete(listOf(thumbPath))
                }
            }
        }

        // 3. Delete course via API and ensure hard delete in Supabase DB
        val apiRes = runCatching {
            api.performCourseAction(AdminCourseActionRequest(entity = "delete_course", id = courseId))
        }
        if (apiRes.isFailure) {
            supabase.postgrest["courses"].delete {
                filter { eq("id", courseId) }
            }
        } else {
            runCatching {
                supabase.postgrest["courses"].delete {
                    filter { eq("id", courseId) }
                }
            }
        }

        // 4. Immediately purge from local Room DB & offline cached files
        documentDao.getCourseDocumentsSnapshot(courseId).forEach { doc ->
            doc.localFilePath?.let { path -> runCatching { File(path).delete() } }
        }
        documentDao.deleteDocumentsByCourseId(courseId)
        bookmarkDao.deleteBookmarksByCourseId(courseId)
        courseDao.deleteLessonsByCourseId(courseId)
        courseDao.deleteCourseById(courseId)
        Unit
    }

    suspend fun getEnrollments(): Result<List<EnrollmentDto>> = runCatching {
        api.getAdminEnrollments().enrollments
    }

    suspend fun saveEnrollment(req: AdminEnrollmentRequest): Result<Unit> = runCatching {
        api.saveEnrollment(req)
        Unit
    }

    suspend fun getDocuments(): Result<List<DocumentDto>> = runCatching {
        api.getAdminDocuments().documents
    }

    suspend fun uploadDocument(
        uri: Uri,
        fileName: String,
        courseId: String,
        title: String,
        category: String,
        allowDownload: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "application/pdf"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read selected document.")
            require(bytes.size <= 50 * 1024 * 1024) {
                "File exceeds 50 MB limit. Use a Google Drive link for larger slides."
            }

            val ext = fileName.substringAfterLast(".", "pdf")
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifBlank { "pdf" }
            val safeBase = fileName.substringBeforeLast(".")
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .take(48)
                .ifBlank { "document" }
            val storagePath = "courses/$courseId/${System.currentTimeMillis()}_${safeBase}.$ext"

            // Upload directly to Supabase Storage (bypasses Vercel 4.5MB HTTP 413 payload limit)
            val directResult = runCatching {
                val bucket = supabase.storage.from("course-documents")
                bucket.upload(storagePath, bytes) { upsert = true }
                supabase.postgrest["documents"].insert(
                    buildJsonObject {
                        put("course_id", courseId)
                        put("title", title.trim())
                        put("category", category.trim().ifBlank { "Lecture Notes" })
                        put("file_type", ext)
                        put("storage_path", storagePath)
                        put("file_size_bytes", bytes.size.toLong())
                        put("allow_download", allowDownload)
                    }
                )
            }

            if (directResult.isFailure) {
                if (bytes.size <= 4 * 1024 * 1024) {
                    val filePart = MultipartBody.Part.createFormData(
                        "file",
                        fileName,
                        bytes.toRequestBody(mime.toMediaTypeOrNull())
                    )
                    api.uploadAdminDocument(
                        file = filePart,
                        courseId = courseId.toRequestBody("text/plain".toMediaTypeOrNull()),
                        title = title.trim().toRequestBody("text/plain".toMediaTypeOrNull()),
                        category = category.trim().toRequestBody("text/plain".toMediaTypeOrNull()),
                        allowDownload = allowDownload.toString().toRequestBody("text/plain".toMediaTypeOrNull())
                    )
                } else {
                    throw directResult.exceptionOrNull()
                        ?: IllegalStateException("Direct Supabase Storage upload failed.")
                }
            }
            Unit
        }
    }

    suspend fun deleteDocument(docId: String): Result<Unit> = runCatching {
        // 1. Delete actual file from Supabase Storage ('course-documents')
        runCatching {
            val doc = supabase.postgrest["documents"]
                .select { filter { eq("id", docId) } }
                .decodeSingleOrNull<DocumentDto>()
            val path = doc?.storagePath
            if (!path.isNullOrBlank()) {
                supabase.storage.from("course-documents").delete(listOf(path))
            }
        }

        // 2. Delete DB record
        val apiResult = runCatching { api.deleteAdminDocument(DeleteDocumentRequest(docId)) }
        if (apiResult.isFailure) {
            supabase.postgrest["documents"].delete {
                filter { eq("id", docId) }
            }
        }

        // 3. Purge local cache & offline file immediately
        documentDao.getDocument(docId)?.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        documentDao.deleteDocumentById(docId)
        Unit
    }

    suspend fun publishAnnouncement(title: String, content: String, targetScope: String, courseId: String?): Result<Int> =
        runCatching {
            api.publishAnnouncement(AdminAnnouncementRequest(title, content, targetScope, courseId)).notifiedCount
        }

    suspend fun getAuditLogs(): Result<AdminAuditLogsResponse> = runCatching {
        api.getAuditLogs()
    }

    suspend fun updatePlatformSettings(settings: PlatformSettingsDto): Result<PlatformSettingsDto> = runCatching {
        api.updatePlatformSettings(settings).settings
    }

    suspend fun updateUserRole(userId: String, role: String, mode: String): Result<Unit> = runCatching {
        api.updateUserRole(AdminRoleRequest(userId, role, mode))
        Unit
    }
}
