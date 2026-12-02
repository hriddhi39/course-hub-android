package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.net.Uri
import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdminRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: CourseHubApi,
    private val supabase: SupabaseClient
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
        api.getAdminCourses()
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
        thumbnailUrl: String? = null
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
        Unit
    }

    suspend fun createModule(courseId: String, title: String, sortOrder: Int): Result<Unit> = runCatching {
        api.performCourseAction(
            AdminCourseActionRequest(
                entity = "module",
                course_id = courseId,
                title = title.trim(),
                sort_order = sortOrder
            )
        )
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
        Unit
    }

    suspend fun createLesson(
        courseId: String,
        moduleId: String,
        title: String,
        youtubeUrl: String,
        isPreview: Boolean,
        sortOrder: Int = 0
    ): Result<Unit> = runCatching {
        api.performCourseAction(
            AdminCourseActionRequest(
                entity = "lesson",
                course_id = courseId,
                module_id = moduleId,
                title = title.trim(),
                youtube_url = youtubeUrl.trim(),
                sort_order = sortOrder,
                is_preview = isPreview,
                is_published = true
            )
        )
        Unit
    }

    suspend fun updateLesson(
        lessonId: String,
        title: String,
        youtubeUrl: String,
        isPreview: Boolean
    ): Result<Unit> = runCatching {
        val cleanUrl = youtubeUrl.trim()
        val ytId = YouTubeUtils.extractVideoId(cleanUrl)
        supabase.postgrest["lessons"].update({
            set("title", title.trim())
            set("youtube_url", cleanUrl.ifBlank { null })
            set("youtube_video_id", ytId)
            set("is_preview", isPreview)
        }) {
            filter { eq("id", lessonId) }
        }
        Unit
    }

    suspend fun deleteLesson(lessonId: String): Result<Unit> = runCatching {
        supabase.postgrest["lessons"].delete {
            filter { eq("id", lessonId) }
        }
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
        api.performCourseAction(AdminCourseActionRequest(entity = "delete_course", id = courseId))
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
            Unit
        }
    }

    suspend fun deleteDocument(docId: String): Result<Unit> = runCatching {
        api.deleteAdminDocument(DeleteDocumentRequest(docId))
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
