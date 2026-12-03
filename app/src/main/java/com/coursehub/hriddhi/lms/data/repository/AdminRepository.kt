package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.net.Uri
import com.coursehub.hriddhi.lms.core.database.BookmarkDao
import com.coursehub.hriddhi.lms.core.database.CourseDao
import com.coursehub.hriddhi.lms.core.database.DocumentDao
import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.network.toReadableApiMessage
import java.io.ByteArrayOutputStream
import java.io.File
import com.coursehub.hriddhi.lms.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
        val apiStudents = runCatching { api.getAdminStudents().students }.getOrNull()
        if (!apiStudents.isNullOrEmpty()) {
            return@runCatching apiStudents
        }

        // Direct Supabase fallback so Students & Enrollments never go blank if web API changes
        coroutineScope {
            val profilesDef = async {
                supabase.postgrest["profiles"]
                    .select { order("created_at", Order.DESCENDING) }
                    .decodeList<ProfileDto>()
            }
            val rolesDef = async {
                runCatching {
                    supabase.postgrest["user_roles"]
                        .select()
                        .decodeList<UserRoleDto>()
                }.getOrDefault(emptyList())
            }
            val enrollmentsDef = async {
                runCatching {
                    supabase.postgrest["enrollments"]
                        .select()
                        .decodeList<EnrollmentDto>()
                }.getOrDefault(emptyList())
            }

            val profiles = profilesDef.await()
            val roleMap = rolesDef.await().groupBy({ it.userId }, { it.role })
            val activeCountMap = enrollmentsDef.await()
                .filter { it.status == "active" }
                .groupingBy { it.userId }
                .eachCount()

            profiles.map { p ->
                AdminStudentDto(
                    id = p.id,
                    fullName = p.fullName,
                    email = p.email,
                    phone = p.phone,
                    status = p.status,
                    mustChangePassword = p.mustChangePassword,
                    suspendedReason = p.suspendedReason,
                    createdAt = p.createdAt,
                    roles = roleMap[p.id]?.ifEmpty { listOf("student") } ?: listOf("student"),
                    activeCoursesCount = activeCountMap[p.id] ?: 0
                )
            }
        }
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not load students list."), e)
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
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Could not create student account."), e)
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
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Could not update account status."), e)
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
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not reset password."), e)
    }

    suspend fun terminateUserSessions(userId: String): Result<Unit> = runCatching {
        api.performStudentAction(AdminStudentActionRequest(action = "terminate_sessions", userId = userId))
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not terminate sessions."), e)
    }

    suspend fun deleteStudent(userId: String): Result<Unit> = runCatching {
        api.performStudentAction(AdminStudentActionRequest(action = "delete", userId = userId))
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not delete student."), e)
    }

    suspend fun getCoursesBundle(): Result<AdminCoursesResponse> = runCatching {
        coroutineScope {
            val coursesDef = async {
                runCatching {
                    supabase.postgrest["courses"]
                        .select { order("created_at", Order.DESCENDING) }
                        .decodeList<CourseDto>()
                }.getOrNull()
            }
            val subjectsDef = async {
                runCatching {
                    supabase.postgrest["course_subjects"]
                        .select { order("sort_order", Order.ASCENDING) }
                        .decodeList<CourseSubjectDto>()
                }.getOrDefault(emptyList())
            }
            val modulesDef = async {
                runCatching {
                    supabase.postgrest["course_modules"]
                        .select { order("sort_order", Order.ASCENDING) }
                        .decodeList<CourseModuleDto>()
                }.getOrNull()
            }
            val lessonsDef = async {
                runCatching {
                    supabase.postgrest["lessons"]
                        .select { order("sort_order", Order.ASCENDING) }
                        .decodeList<LessonDto>()
                }.getOrNull()
            }

            val courses = coursesDef.await()
            val subjects = subjectsDef.await()
            val modules = modulesDef.await()
            val lessons = lessonsDef.await()

            if (courses != null && modules != null && lessons != null) {
                AdminCoursesResponse(
                    courses = courses,
                    subjects = subjects,
                    modules = modules,
                    lessons = lessons,
                    categories = emptyList()
                )
            } else {
                val apiBundle = runCatching { api.getAdminCourses() }.getOrNull()
                AdminCoursesResponse(
                    courses = courses ?: apiBundle?.courses.orEmpty(),
                    subjects = subjects,
                    modules = modules ?: apiBundle?.modules.orEmpty(),
                    lessons = lessons ?: apiBundle?.lessons.orEmpty(),
                    categories = apiBundle?.categories.orEmpty()
                )
            }
        }
    }

    private fun readBoundedBytes(
        uri: Uri,
        maxBytes: Int,
        tooLargeMessage: String,
        readErrorMessage: String
    ): ByteArray {
        val resolver = context.contentResolver
        val declaredLen = runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        require(declaredLen <= maxBytes.toLong()) { tooLargeMessage }
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            var n: Int
            while (input.read(buf).also { n = it } != -1) {
                total += n
                require(total <= maxBytes) { tooLargeMessage }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: error(readErrorMessage)
        require(bytes.isNotEmpty()) { "Selected file is empty." }
        return bytes
    }

    private fun sanitizeImageExt(mime: String): String =
        mime.substringAfter("/", "jpg")
            .substringBefore(";")
            .substringBefore("+")
            .lowercase()
            .let { if (it == "jpeg") "jpg" else it }
            .filter { it.isLetterOrDigit() }
            .ifBlank { "jpg" }

    suspend fun uploadThumbnailImage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val bytes = readBoundedBytes(
                uri = uri,
                maxBytes = 5 * 1024 * 1024,
                tooLargeMessage = "Thumbnail must be under 5 MB.",
                readErrorMessage = "Unable to read selected thumbnail image."
            )
            val ext = sanitizeImageExt(mime)
            val uniqueSuffix = UUID.randomUUID().toString().take(8)
            val path = "course_thumb_${System.currentTimeMillis()}_${uniqueSuffix}.$ext"
            val bucket = supabase.storage.from("course-thumbnails")
            bucket.upload(path, bytes) { upsert = false }
            bucket.publicUrl(path)
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Thumbnail upload failed."), e)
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
    ): Result<String?> = runCatching {
        val cleanTitle = title.trim()
        val cleanSubtitle = subtitle.trim().ifBlank { null }
        val cleanDesc = description.trim()
        val cleanThumb = thumbnailUrl?.trim()?.ifBlank { null }
        val cleanInstructor = instructorName.trim().ifBlank { "Course Hub Faculty" }
        val resolvedType = if (structureType == "multi_subject") "multi_subject" else "single_subject"

        // Direct Supabase PostgREST write first (~150ms vs 3-5s Vercel cold start)
        val directResult = runCatching {
            if (id != null) {
                val updated = supabase.postgrest["courses"].update({
                    set("title", cleanTitle)
                    set("subtitle", cleanSubtitle)
                    set("description", cleanDesc)
                    set("thumbnail_url", cleanThumb)
                    set("price", price)
                    set("instructor_name", cleanInstructor)
                    set("level", level)
                    set("publication_status", "published")
                    set("structure_type", resolvedType)
                }) {
                    select()
                    filter { eq("id", id) }
                }.decodeList<CourseDto>()
                if (updated.isEmpty()) error("RLS blocked direct course update")
                id
            } else {
                val slugBase = cleanTitle.lowercase()
                    .replace(Regex("""[^a-z0-9]+"""), "-")
                    .trim('-')
                    .ifBlank { "course" }
                val uniqueSlug = "$slugBase-${System.currentTimeMillis().toString().takeLast(5)}"
                val inserted = supabase.postgrest["courses"].insert(
                    buildJsonObject {
                        put("slug", uniqueSlug)
                        put("title", cleanTitle)
                        if (cleanSubtitle != null) put("subtitle", cleanSubtitle)
                        put("description", cleanDesc)
                        if (cleanThumb != null) put("thumbnail_url", cleanThumb)
                        put("price", price)
                        put("instructor_name", cleanInstructor)
                        put("level", level)
                        put("publication_status", "published")
                        put("structure_type", resolvedType)
                    }
                ) {
                    select()
                }.decodeSingleOrNull<CourseDto>()
                    ?: error("RLS blocked direct course insert")
                inserted.id
            }
        }

        if (directResult.isSuccess) {
            return@runCatching directResult.getOrNull()
        }

        // Fallback to Vercel API if RLS blocks direct write
        api.performCourseAction(
            AdminCourseActionRequest(
                entity = "course",
                id = id,
                title = cleanTitle,
                subtitle = cleanSubtitle,
                description = cleanDesc,
                thumbnail_url = cleanThumb,
                price = price,
                instructor_name = cleanInstructor,
                level = level,
                publication_status = "published"
            )
        )
        runCatching {
            val targetId = id ?: supabase.postgrest["courses"]
                .select {
                    filter { eq("title", cleanTitle) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<CourseDto>()
                .firstOrNull()?.id
            if (targetId != null) {
                supabase.postgrest["courses"].update({
                    set("structure_type", resolvedType)
                }) {
                    filter { eq("id", targetId) }
                }
            }
            targetId
        }.getOrNull()
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not save course."), e)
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
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not create subject."), e)
    }

    suspend fun updateSubject(subjectId: String, title: String): Result<Unit> = runCatching {
        supabase.postgrest["course_subjects"].update({
            set("title", title.trim())
        }) {
            filter { eq("id", subjectId) }
        }
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update subject."), e)
    }

    suspend fun deleteSubject(subjectId: String): Result<Unit> = runCatching {
        supabase.postgrest["course_subjects"].delete {
            filter { eq("id", subjectId) }
        }
        courseDao.deleteLessonsBySubjectId(subjectId)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not delete subject."), e)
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
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not create chapter."), e)
    }

    suspend fun updateModule(moduleId: String, title: String): Result<Unit> = runCatching {
        supabase.postgrest["course_modules"].update({
            set("title", title.trim())
        }) {
            filter { eq("id", moduleId) }
        }
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update chapter."), e)
    }

    suspend fun deleteModule(moduleId: String): Result<Unit> = runCatching {
        supabase.postgrest["course_modules"].delete {
            filter { eq("id", moduleId) }
        }
        courseDao.deleteLessonsByModuleId(moduleId)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not delete chapter."), e)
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
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not save lecture."), e)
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
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update lecture."), e)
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
            val bytes = readBoundedBytes(
                uri = uri,
                maxBytes = 50 * 1024 * 1024,
                tooLargeMessage = "File exceeds 50 MB limit. Use a Google Drive link for larger slides.",
                readErrorMessage = "Unable to read selected document."
            )
            val ext = fileName.substringAfterLast(".", "pdf")
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifBlank { "pdf" }
            val safeBase = fileName.substringBeforeLast(".")
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .take(48)
                .ifBlank { "slide" }
            val docId = UUID.randomUUID().toString()
            val storagePath = "courses/$courseId/${System.currentTimeMillis()}_${docId.take(8)}_${safeBase}.$ext"

            val bucket = supabase.storage.from("course-documents")
            bucket.upload(storagePath, bytes) { upsert = false }
            try {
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
            } catch (dbErr: Exception) {
                runCatching { bucket.delete(listOf(storagePath)) }
                throw dbErr
            }
            docId
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Slide PDF upload failed."), e)
        }
    }

    suspend fun deleteLesson(lessonId: String): Result<Unit> = runCatching {
        supabase.postgrest["lessons"].delete {
            filter { eq("id", lessonId) }
        }
        courseDao.deleteLessonById(lessonId)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not delete lesson."), e)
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
        val updatedDirectly = runCatching {
            val rows = supabase.postgrest["lessons"].update({
                set("is_locked", locked)
            }) {
                select()
                filter { eq("id", lessonId) }
            }.decodeList<LessonDto>()
            rows.isNotEmpty()
        }.getOrDefault(false)
        if (!updatedDirectly) {
            api.performCourseAction(
                AdminCourseActionRequest(
                    entity = "toggle_lesson_lock",
                    lesson_id = lessonId,
                    is_locked = locked
                )
            )
        }
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update lesson lock."), e)
    }

    suspend fun deleteCourse(courseId: String): Result<Unit> = runCatching {
        // 1. Clean up Storage files in parallel before deleting DB rows
        coroutineScope {
            val docsClean = async {
                runCatching {
                    val courseDocs = supabase.postgrest["documents"]
                        .select { filter { eq("course_id", courseId) } }
                        .decodeList<DocumentDto>()
                    val storagePaths = courseDocs.map { it.storagePath }.filter { it.isNotBlank() }
                    if (storagePaths.isNotEmpty()) {
                        supabase.storage.from("course-documents").delete(storagePaths)
                    }
                }
            }
            val thumbClean = async {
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
            }
            docsClean.await()
            thumbClean.await()
        }

        // 2. Direct hard delete in Supabase DB first (~150ms); verify row actually deleted (RLS can silently return 0 rows)
        val deletedDirectly = runCatching {
            val deletedRows = supabase.postgrest["courses"].delete {
                select()
                filter { eq("id", courseId) }
            }.decodeList<CourseDto>()
            deletedRows.isNotEmpty()
        }.getOrDefault(false)
        if (!deletedDirectly) {
            api.performCourseAction(AdminCourseActionRequest(entity = "delete_course", id = courseId))
        }

        // 3. Purge local Room DB & offline cached files only after remote delete succeeds
        documentDao.getCourseDocumentsSnapshot(courseId).forEach { doc ->
            doc.localFilePath?.let { path -> runCatching { File(path).delete() } }
        }
        documentDao.deleteDocumentsByCourseId(courseId)
        bookmarkDao.deleteBookmarksByCourseId(courseId)
        courseDao.deleteLessonsByCourseId(courseId)
        courseDao.deleteCourseById(courseId)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not delete course."), e)
    }

    suspend fun getEnrollments(): Result<List<EnrollmentDto>> = runCatching {
        runCatching {
            supabase.postgrest["enrollments"]
                .select(Columns.raw("*, profiles:user_id(id, full_name, email, status), courses:course_id(id, title, slug, thumbnail_url, price, currency)")) {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<EnrollmentDto>()
        }.getOrElse {
            api.getAdminEnrollments().enrollments
        }
    }

    suspend fun saveEnrollment(req: AdminEnrollmentRequest): Result<Unit> = runCatching {
        api.saveEnrollment(req)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update enrollment."), e)
    }

    suspend fun getDocuments(): Result<List<DocumentDto>> = runCatching {
        runCatching {
            supabase.postgrest["documents"]
                .select { order("created_at", Order.DESCENDING) }
                .decodeList<DocumentDto>()
        }.getOrElse {
            api.getAdminDocuments().documents
        }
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
            val mime = (context.contentResolver.getType(uri) ?: "application/pdf").substringBefore(";").trim()
            val bytes = readBoundedBytes(
                uri = uri,
                maxBytes = 50 * 1024 * 1024,
                tooLargeMessage = "File exceeds 50 MB limit. Use a Google Drive link for larger slides.",
                readErrorMessage = "Unable to read selected document."
            )

            val ext = fileName.substringAfterLast(".", "pdf")
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifBlank { "pdf" }
            val safeBase = fileName.substringBeforeLast(".")
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .take(48)
                .ifBlank { "document" }
            val safeAsciiName = "${safeBase}.$ext"
            val uniqueSuffix = UUID.randomUUID().toString().take(8)
            val storagePath = "courses/$courseId/${System.currentTimeMillis()}_${uniqueSuffix}_$safeAsciiName"

            // Upload directly to Supabase Storage (bypasses Vercel 4.5MB HTTP 413 payload limit)
            val directResult = runCatching {
                val bucket = supabase.storage.from("course-documents")
                bucket.upload(storagePath, bytes) { upsert = false }
                try {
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
                } catch (dbErr: Exception) {
                    runCatching { bucket.delete(listOf(storagePath)) }
                    throw dbErr
                }
            }

            if (directResult.isFailure) {
                if (bytes.size <= 4 * 1024 * 1024) {
                    val filePart = MultipartBody.Part.createFormData(
                        "file",
                        safeAsciiName,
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
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Document upload failed."), e)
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

        // 2. Direct DB delete first (~150ms); verify row actually deleted before skipping API fallback
        val deletedDirectly = runCatching {
            val deletedRows = supabase.postgrest["documents"].delete {
                select()
                filter { eq("id", docId) }
            }.decodeList<DocumentDto>()
            deletedRows.isNotEmpty()
        }.getOrDefault(false)
        if (!deletedDirectly) {
            api.deleteAdminDocument(DeleteDocumentRequest(docId))
        }

        // 3. Purge local cache & offline file after remote delete succeeds
        documentDao.getDocument(docId)?.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        documentDao.deleteDocumentById(docId)
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not delete document."), e)
    }

    suspend fun publishAnnouncement(title: String, content: String, targetScope: String, courseId: String?): Result<Int> =
        runCatching {
            api.publishAnnouncement(AdminAnnouncementRequest(title, content, targetScope, courseId)).notifiedCount
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Could not publish announcement."), e)
        }

    suspend fun getAuditLogs(): Result<AdminAuditLogsResponse> = runCatching {
        api.getAuditLogs()
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not load audit logs."), e)
    }

    suspend fun updatePlatformSettings(settings: PlatformSettingsDto): Result<PlatformSettingsDto> = runCatching {
        api.updatePlatformSettings(settings).settings
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not save platform settings."), e)
    }

    suspend fun updateUserRole(userId: String, role: String, mode: String): Result<Unit> = runCatching {
        api.updateUserRole(AdminRoleRequest(userId, role, mode))
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update user role."), e)
    }
}
