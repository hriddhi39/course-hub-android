package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.net.Uri
import com.coursehub.hriddhi.lms.core.database.BookmarkDao
import com.coursehub.hriddhi.lms.core.database.CourseDao
import com.coursehub.hriddhi.lms.core.database.DocumentDao
import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.network.toReadableApiMessage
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
                    lastLoginAt = p.lastLoginAt,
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
        structureType: String = "single_subject",
        isFree: Boolean = false,
        publicationStatus: String = "published"
    ): Result<String?> = runCatching {
        val cleanTitle = title.trim()
        val cleanSubtitle = subtitle.trim().ifBlank { null }
        val cleanDesc = description.trim()
        val cleanThumb = thumbnailUrl?.trim()?.ifBlank { null }
        val cleanInstructor = instructorName.trim().ifBlank { "Course Hub Faculty" }
        val resolvedType = if (structureType == "multi_subject") "multi_subject" else "single_subject"
        val resolvedStatus = if (publicationStatus == "draft" || publicationStatus == "archived") publicationStatus else "published"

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
                    set("publication_status", resolvedStatus)
                    set("structure_type", resolvedType)
                    set("is_free", isFree)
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
                        put("publication_status", resolvedStatus)
                        put("structure_type", resolvedType)
                        put("is_free", isFree)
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
                publication_status = resolvedStatus,
                is_free = isFree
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
        description: String? = null,
        slideUrl: String? = null,
        slideTitle: String? = null,
        documentId: String? = null
    ): Result<Unit> = runCatching {
        val cleanUrl = youtubeUrl.trim()
        val ytId = YouTubeUtils.extractVideoId(cleanUrl)
        val cleanDesc = description?.trim()?.ifBlank { null }
        val cleanSlideUrl = slideUrl?.trim()?.ifBlank { null }
        val cleanSlideTitle = slideTitle?.trim()?.ifBlank { null }
        val cleanDocId = documentId?.trim()?.ifBlank { null }

        val directInsert = runCatching {
            supabase.postgrest["lessons"].insert(
                buildJsonObject {
                    put("course_id", courseId)
                    put("module_id", moduleId)
                    put("title", title.trim())
                    if (cleanDesc != null) put("description", cleanDesc)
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
                    description = cleanDesc,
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
        description: String? = null,
        slideUrl: String? = null,
        slideTitle: String? = null,
        documentId: String? = null
    ): Result<Unit> = runCatching {
        val cleanUrl = youtubeUrl.trim()
        val ytId = YouTubeUtils.extractVideoId(cleanUrl)
        val cleanDesc = description?.trim()?.ifBlank { null }
        supabase.postgrest["lessons"].update({
            set("title", title.trim())
            set("description", cleanDesc)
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
        category: String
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
                    put("allow_download", false)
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

    suspend fun toggleCourseFree(courseId: String, isFree: Boolean): Result<Unit> = runCatching {
        val directOk = runCatching {
            val updated = supabase.postgrest["courses"].update({
                set("is_free", isFree)
            }) {
                select()
                filter { eq("id", courseId) }
            }.decodeList<CourseDto>()
            updated.isNotEmpty()
        }.getOrDefault(false)
        if (!directOk) {
            api.performCourseAction(
                AdminCourseActionRequest(
                    entity = "toggle_course_free",
                    course_id = courseId,
                    id = courseId,
                    is_free = isFree
                )
            )
        }
        Unit
    }

    suspend fun toggleCourseVisibility(courseId: String, publicationStatus: String): Result<Unit> = runCatching {
        val safeStatus = if (publicationStatus == "draft") "draft" else "published"
        val directOk = runCatching {
            val updated = supabase.postgrest["courses"].update({
                set("publication_status", safeStatus)
            }) {
                select()
                filter { eq("id", courseId) }
            }.decodeList<CourseDto>()
            updated.isNotEmpty()
        }.getOrDefault(false)
        if (!directOk) {
            api.performCourseAction(
                AdminCourseActionRequest(
                    entity = "toggle_course_visibility",
                    course_id = courseId,
                    id = courseId,
                    publication_status = safeStatus
                )
            )
        }
        Unit
    }

    suspend fun deleteCourse(courseId: String): Result<Unit> = runCatching {
        // 1. Immediately purge local Room DB & offline cached files for instant UI feedback
        documentDao.getCourseDocumentsSnapshot(courseId).forEach { doc ->
            doc.localFilePath?.let { path -> runCatching { File(path).delete() } }
        }
        documentDao.deleteDocumentsByCourseId(courseId)
        bookmarkDao.deleteBookmarksByCourseId(courseId)
        courseDao.deleteLessonsByCourseId(courseId)
        courseDao.deleteCourseById(courseId)

        // 2. Clean up Storage files in parallel before deleting DB rows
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

        // 3. Direct hard delete in Supabase DB first (~150ms); verify row actually deleted (RLS can silently return 0 rows)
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
        Unit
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
        val apiDocs = runCatching { api.getAdminDocuments().documents }.getOrNull()
        if (apiDocs != null) return@runCatching apiDocs

        coroutineScope {
            val docsDef = async {
                supabase.postgrest["documents"]
                    .select { order("created_at", Order.DESCENDING) }
                    .decodeList<DocumentDto>()
            }
            val accessDef = async {
                runCatching {
                    supabase.postgrest["document_student_access"]
                        .select()
                        .decodeList<DocumentStudentAccessDto>()
                }.getOrDefault(emptyList())
            }
            val docs = docsDef.await()
            val accessMap = accessDef.await().groupBy({ it.documentId }, { it.userId })
            docs.map { d ->
                d.copy(allowedStudentIds = accessMap[d.id] ?: d.allowedStudentIds)
            }
        }
    }

    suspend fun uploadDocument(
        uri: Uri,
        fileName: String,
        courseId: String,
        title: String,
        category: String,
        isHidden: Boolean = false,
        accessMode: String = "course_enrolled",
        allowedStudentIds: List<String> = emptyList()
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
            val resolvedAccessMode = if (accessMode == "selected_students") "selected_students" else "course_enrolled"
            val cleanStudentIds = allowedStudentIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val newDocId = UUID.randomUUID().toString()

            val directResult = runCatching {
                val bucket = supabase.storage.from("course-documents")
                bucket.upload(storagePath, bytes) { upsert = true }
                supabase.postgrest["documents"].insert(
                    buildJsonObject {
                        put("id", newDocId)
                        put("course_id", courseId)
                        put("title", title.trim())
                        put("category", category.trim().ifBlank { "Lecture Notes" })
                        put("file_type", ext)
                        put("storage_path", storagePath)
                        put("file_size_bytes", bytes.size.toLong())
                        put("allow_download", false)
                        put("is_hidden", isHidden)
                        put("access_mode", resolvedAccessMode)
                    }
                )
                if (resolvedAccessMode == "selected_students" && cleanStudentIds.isNotEmpty()) {
                    val accessRows = cleanStudentIds.map { sid ->
                        buildJsonObject {
                            put("document_id", newDocId)
                            put("user_id", sid)
                        }
                    }
                    supabase.postgrest["document_student_access"].upsert(accessRows)
                }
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
                        allowDownload = "false".toRequestBody("text/plain".toMediaTypeOrNull()),
                        isHidden = isHidden.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
                        accessMode = resolvedAccessMode.toRequestBody("text/plain".toMediaTypeOrNull()),
                        allowedStudentIds = Json.encodeToString(cleanStudentIds).toRequestBody("text/plain".toMediaTypeOrNull())
                    )
                } else {
                    throw directResult.exceptionOrNull()
                        ?: IllegalStateException("Direct Supabase Storage upload failed.")
                }
            }
            Unit
        }
    }

    suspend fun updateDocument(
        docId: String,
        title: String,
        category: String,
        courseId: String,
        isHidden: Boolean = false,
        accessMode: String = "course_enrolled",
        allowedStudentIds: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val cleanTitle = title.trim()
        val cleanCategory = category.trim().ifBlank { "Lecture Notes" }
        val resolvedMode = if (accessMode == "selected_students") "selected_students" else "course_enrolled"
        val cleanStudentIds = allowedStudentIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()

        val apiOk = runCatching {
            api.updateAdminDocument(
                UpdateDocumentRequest(
                    id = docId,
                    title = cleanTitle,
                    category = cleanCategory,
                    courseId = courseId,
                    allowDownload = false,
                    isHidden = isHidden,
                    accessMode = resolvedMode,
                    allowedStudentIds = cleanStudentIds
                )
            )
        }.isSuccess

        if (!apiOk) {
            supabase.postgrest["documents"].update({
                set("title", cleanTitle)
                set("category", cleanCategory)
                set("course_id", courseId)
                set("allow_download", false)
                set("is_hidden", isHidden)
                set("access_mode", resolvedMode)
            }) {
                filter { eq("id", docId) }
            }
            runCatching {
                supabase.postgrest["document_student_access"].delete {
                    filter { eq("document_id", docId) }
                }
                if (resolvedMode == "selected_students" && cleanStudentIds.isNotEmpty()) {
                    val rows = cleanStudentIds.map { sid ->
                        buildJsonObject {
                            put("document_id", docId)
                            put("user_id", sid)
                        }
                    }
                    supabase.postgrest["document_student_access"].insert(rows)
                }
            }
        }
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not update document."), e)
    }

    suspend fun toggleDocumentVisibility(docId: String, isHidden: Boolean): Result<Unit> = runCatching {
        val apiOk = runCatching {
            api.updateAdminDocument(
                UpdateDocumentRequest(
                    id = docId,
                    isHidden = isHidden
                )
            )
        }.isSuccess
        if (!apiOk) {
            supabase.postgrest["documents"].update({
                set("is_hidden", isHidden)
            }) {
                filter { eq("id", docId) }
            }
        }
        Unit
    }.recoverCatching { e ->
        throw IllegalStateException(e.toReadableApiMessage("Could not change document visibility."), e)
    }

    suspend fun deleteDocument(docId: String): Result<Unit> = runCatching {
        // 1. Purge local cache & offline file immediately
        documentDao.getDocument(docId)?.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        documentDao.deleteDocumentById(docId)

        // 2. Delete actual file from Supabase Storage ('course-documents')
        runCatching {
            val doc = supabase.postgrest["documents"]
                .select { filter { eq("id", docId) } }
                .decodeSingleOrNull<DocumentDto>()
            val path = doc?.storagePath
            if (!path.isNullOrBlank()) {
                supabase.storage.from("course-documents").delete(listOf(path))
            }
        }

        // 3. Direct DB delete first (~150ms); verify row actually deleted before skipping API fallback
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
        Unit
    }

    suspend fun publishAnnouncement(
        title: String,
        content: String,
        targetScope: String,
        courseId: String?,
        priority: String = "normal",
        durationPreset: String = "indefinite",
        isPinned: Boolean = false
    ): Result<Int> = runCatching {
        api.publishAnnouncement(
            AdminAnnouncementRequest(
                action = "create",
                title = title,
                content = content,
                targetScope = targetScope,
                courseId = courseId,
                targetCourseIds = if (courseId != null) listOf(courseId) else emptyList(),
                priority = priority,
                publishMode = "immediate",
                durationPreset = durationPreset,
                isPinned = isPinned
            )
        ).notifiedCount
    }

    suspend fun getAdminAnnouncements(): Result<AdminAnnouncementsListResponse> = runCatching {
        api.getAdminAnnouncements()
    }

    suspend fun performAnnouncementAction(action: String, id: String): Result<Unit> = runCatching {
        api.publishAnnouncement(AdminAnnouncementRequest(action = action, id = id))
        Unit
    }

    suspend fun getAuditLogs(
        q: String? = null,
        targetType: String? = null,
        result: String? = null
    ): Result<AdminAuditLogsResponse> = runCatching {
        api.getAuditLogs(
            q = q?.takeIf { it.isNotBlank() },
            targetType = targetType?.takeIf { it.isNotBlank() && it != "all" },
            result = result?.takeIf { it.isNotBlank() && it != "all" }
        )
    }

    suspend fun updatePlatformSettings(settings: PlatformSettingsDto): Result<PlatformSettingsDto> = runCatching {
        api.updatePlatformSettings(settings).settings
    }

    suspend fun updateUserRole(userId: String, role: String, mode: String): Result<Unit> = runCatching {
        api.updateUserRole(AdminRoleRequest(userId, role, mode))
        Unit
    }

    // --- 1-Click App Updates Control ---
    suspend fun getAdminUpdates(): Result<AdminUpdatesResponse> = runCatching {
        api.getAdminUpdates()
    }

    suspend fun syncGithubAndroidRelease(mandatoryReason: String? = null): Result<AdminUpdateActionResponse> =
        runCatching {
            api.performAdminUpdateAction(
                AdminUpdateActionRequest(
                    action = "sync_github",
                    mandatoryReason = mandatoryReason?.takeIf { it.isNotBlank() }
                )
            )
        }

    suspend fun setQuickAndroidUpdateMode(
        mode: String,
        mandatoryReason: String? = null,
        syncGithubIfMissing: Boolean = false
    ): Result<AdminUpdateActionResponse> = runCatching {
        api.performAdminUpdateAction(
            AdminUpdateActionRequest(
                action = "quick_mode",
                updateMode = mode,
                mandatoryReason = mandatoryReason?.takeIf { it.isNotBlank() },
                syncGithub = syncGithubIfMissing
            )
        )
    }

    suspend fun setReleaseStatus(id: String, status: String): Result<AdminUpdateActionResponse> = runCatching {
        api.performAdminUpdateAction(
            AdminUpdateActionRequest(
                action = "set_status",
                id = id,
                status = status,
                isAvailable = status == "published"
            )
        )
    }

    suspend fun rollbackRelease(id: String): Result<AdminUpdateActionResponse> = runCatching {
        api.performAdminUpdateAction(AdminUpdateActionRequest(action = "rollback", id = id))
    }

    // --- Advanced Custom RBAC ---
    suspend fun getAdminRbac(): Result<AdminRbacResponse> = runCatching {
        api.getAdminRbac()
    }

    suspend fun createCustomRole(
        roleKey: String,
        displayName: String,
        description: String,
        permissions: List<String>
    ): Result<Unit> = runCatching {
        api.performAdminRbacAction(
            AdminRbacActionRequest(
                action = "create_custom_role",
                roleKey = roleKey,
                displayName = displayName,
                description = description,
                permissions = permissions
            )
        )
        Unit
    }

    suspend fun deleteCustomRole(roleKey: String): Result<Unit> = runCatching {
        api.performAdminRbacAction(
            AdminRbacActionRequest(action = "delete_custom_role", roleKey = roleKey)
        )
        Unit
    }

    suspend fun assignOrRevokeCustomRole(userId: String, roleKey: String, assign: Boolean): Result<Unit> =
        runCatching {
            api.performAdminRbacAction(
                AdminRbacActionRequest(
                    action = if (assign) "assign_custom_role" else "revoke_custom_role",
                    userId = userId,
                    roleKey = roleKey
                )
            )
            Unit
        }

    suspend fun resignSuperAdminSelf(confirmText: String, reauthPassword: String): Result<Unit> =
        runCatching {
            api.performAdminRbacAction(
                AdminRbacActionRequest(
                    action = "resign_super_admin_self",
                    confirmText = confirmText.trim(),
                    reauthPassword = reauthPassword
                )
            )
            Unit
        }.recoverCatching { e ->
            throw IllegalStateException(
                e.toReadableApiMessage("Could not complete voluntary Super Admin resignation."),
                e
            )
        }

    // --- Live Staff Activity & Presence ---
    suspend fun getAdminStaffActivity(): Result<AdminStaffActivityResponse> = runCatching {
        api.getAdminStaffActivity()
    }

    suspend fun sendStaffPresenceHeartbeat(activeRoute: String = "Android App", isIdle: Boolean = false) {
        runCatching {
            api.performStaffActivityAction(
                StaffActivityActionRequest(
                    action = "heartbeat",
                    activeRoute = activeRoute,
                    deviceLabel = "Android (${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL})",
                    isIdle = isIdle
                )
            )
        }
    }

    suspend fun assignStaffResource(
        userId: String,
        resourceType: String,
        resourceId: String,
        notes: String? = null
    ): Result<Unit> = runCatching {
        api.performStaffActivityAction(
            StaffActivityActionRequest(
                action = "assign_resource",
                userId = userId,
                resourceType = resourceType,
                resourceId = resourceId,
                notes = notes?.takeIf { it.isNotBlank() }
            )
        )
        Unit
    }

    suspend fun revokeStaffResource(assignmentId: String): Result<Unit> = runCatching {
        api.performStaffActivityAction(
            StaffActivityActionRequest(
                action = "revoke_resource",
                assignmentId = assignmentId
            )
        )
        Unit
    }

    // --- Admin Chat Moderation ---
    suspend fun moderateChat(
        action: String,
        messageId: String? = null,
        conversationId: String? = null,
        reason: String? = null
    ): Result<Unit> = runCatching {
        api.performAdminChatModeration(
            AdminChatModerationRequest(
                action = action,
                messageId = messageId,
                conversationId = conversationId,
                reason = reason
            )
        )
        Unit
    }
}
