package com.coursehub.hriddhi.lms.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val email: String = "",
    val phone: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    val status: String = "active",
    @SerialName("must_change_password") val mustChangePassword: Boolean = false,
    @SerialName("suspended_reason") val suspendedReason: String? = null,
    @SerialName("suspended_at") val suspendedAt: String? = null,
    @SerialName("last_login_at") val lastLoginAt: String? = null,
    @SerialName("active_session_id") val activeSessionId: String? = null,
    @SerialName("active_device_label") val activeDeviceLabel: String? = null,
    @SerialName("active_session_updated_at") val activeSessionUpdatedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class UserRoleDto(
    @SerialName("user_id") val userId: String = "",
    val role: String = "student"
)

@Serializable
data class CourseCategoryDto(
    val id: String,
    val name: String,
    val slug: String,
    val description: String? = null,
    val icon: String = "BookOpen",
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class CourseDto(
    val id: String,
    val slug: String,
    val title: String,
    val subtitle: String? = null,
    val description: String = "",
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    val price: Double = 0.0,
    @SerialName("discounted_price") val discountedPrice: Double? = null,
    val currency: String = "BDT",
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("instructor_name") val instructorName: String = "Course Hub Faculty",
    @SerialName("instructor_bio") val instructorBio: String? = null,
    val level: String = "beginner",
    val language: String = "English / Bangla",
    @SerialName("duration_label") val durationLabel: String = "Self-paced",
    @SerialName("learning_objectives") val learningObjectives: List<String> = emptyList(),
    val prerequisites: List<String> = emptyList(),
    val benefits: List<String> = emptyList(),
    val visibility: String = "public",
    @SerialName("publication_status") val publicationStatus: String = "published",
    @SerialName("enrollment_available") val enrollmentAvailable: Boolean = true,
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("is_free") val isFree: Boolean = false,
    @SerialName("structure_type") val structureType: String = "single_subject",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class CourseSubjectDto(
    val id: String,
    @SerialName("course_id") val courseId: String,
    val title: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class CourseModuleDto(
    val id: String,
    @SerialName("course_id") val courseId: String,
    @SerialName("subject_id") val subjectId: String? = null,
    val title: String,
    val description: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("is_locked") val isLocked: Boolean = false
)

@Serializable
data class LessonSummaryDto(
    val id: String,
    @SerialName("course_id") val courseId: String,
    val title: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("is_locked") val isLocked: Boolean = false
)

@Serializable
data class LessonDto(
    val id: String,
    @SerialName("course_id") val courseId: String,
    @SerialName("module_id") val moduleId: String,
    @SerialName("chapter_id") val chapterId: String? = null,
    val title: String,
    val description: String? = null,
    @SerialName("youtube_url") val youtubeUrl: String? = null,
    @SerialName("youtube_video_id") val youtubeVideoId: String? = null,
    @SerialName("slide_url") val slideUrl: String? = null,
    @SerialName("slide_title") val slideTitle: String? = null,
    @SerialName("document_id") val documentId: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int = 0,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("is_preview") val isPreview: Boolean = false,
    @SerialName("is_locked") val isLocked: Boolean = false,
    @SerialName("is_published") val isPublished: Boolean = true
)

@Serializable
data class DocumentDto(
    val id: String,
    @SerialName("course_id") val courseId: String,
    @SerialName("lesson_id") val lessonId: String? = null,
    val title: String,
    val description: String? = null,
    val category: String = "Lecture Notes",
    @SerialName("file_type") val fileType: String = "pdf",
    @SerialName("storage_path") val storagePath: String = "",
    @SerialName("file_size_bytes") val fileSizeBytes: Long = 0L,
    @SerialName("allow_download") val allowDownload: Boolean = false,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("access_mode") val accessMode: String = "course_enrolled",
    @SerialName("allowed_student_ids") val allowedStudentIds: List<String> = emptyList(),
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class DocumentStudentAccessDto(
    @SerialName("document_id") val documentId: String,
    @SerialName("user_id") val userId: String
)

@Serializable
data class EnrollmentDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("course_id") val courseId: String,
    val status: String = "pending",
    @SerialName("is_free_grant") val isFreeGrant: Boolean = false,
    @SerialName("amount_recorded") val amountRecorded: Double = 0.0,
    @SerialName("verification_notes") val verificationNotes: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val profiles: ProfileMiniDto? = null,
    val courses: CourseMiniDto? = null
)

@Serializable
data class ProfileMiniDto(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val email: String = "",
    val status: String = "active"
)

@Serializable
data class CourseMiniDto(
    val id: String,
    val title: String = "",
    val slug: String = "",
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    val price: Double = 0.0,
    val currency: String = "BDT"
)

@Serializable
data class LessonProgressDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("course_id") val courseId: String = "",
    @SerialName("lesson_id") val lessonId: String = "",
    @SerialName("last_position_seconds") val lastPositionSeconds: Int = 0,
    @SerialName("watched_seconds") val watchedSeconds: Int = 0,
    @SerialName("is_completed") val isCompleted: Boolean = false,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("last_accessed_at") val lastAccessedAt: String = ""
)

@Serializable
data class CourseProgressDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("course_id") val courseId: String = "",
    @SerialName("completed_lessons") val completedLessons: Int = 0,
    @SerialName("total_lessons") val totalLessons: Int = 0,
    @SerialName("progress_percent") val progressPercent: Double = 0.0,
    @SerialName("total_watch_seconds") val totalWatchSeconds: Int = 0,
    @SerialName("last_lesson_id") val lastLessonId: String? = null,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class StudentNoteDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("course_id") val courseId: String = "",
    @SerialName("lesson_id") val lessonId: String = "",
    val content: String = "",
    @SerialName("timestamp_seconds") val timestampSeconds: Int = 0,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class DirectConversationDto(
    val id: String,
    @SerialName("student_id") val studentId: String,
    val subject: String = "General & Enrollment Support",
    @SerialName("last_message_preview") val lastMessagePreview: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String = "",
    @SerialName("unread_by_admin") val unreadByAdmin: Int = 0,
    @SerialName("unread_by_student") val unreadByStudent: Int = 0,
    val profiles: ProfileMiniDto? = null
)

@Serializable
data class DirectMessageDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_role") val senderRole: String,
    val body: String? = null,
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("signed_attachment_url") val signedAttachmentUrl: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class NotificationDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String = "info",
    val title: String,
    val message: String,
    @SerialName("link_url") val linkUrl: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class AnnouncementDto(
    val id: String,
    val title: String,
    val content: String,
    @SerialName("target_scope") val targetScope: String = "all",
    @SerialName("course_id") val courseId: String? = null,
    @SerialName("is_pinned") val isPinned: Boolean = false,
    val priority: String = "normal",
    val status: String = "active",
    @SerialName("publish_mode") val publishMode: String = "immediate",
    @SerialName("duration_preset") val durationPreset: String = "indefinite",
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("view_count") val viewCount: Int = 0,
    @SerialName("unique_reader_count") val uniqueReaderCount: Int = 0,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class FeatureTogglesDto(
    @SerialName("direct_chat") val directChat: Boolean = true,
    @SerialName("chat_image_sharing") val chatImageSharing: Boolean = true,
    @SerialName("student_notes") val studentNotes: Boolean = true,
    @SerialName("lesson_bookmarks") val lessonBookmarks: Boolean = true,
    @SerialName("course_reviews") val courseReviews: Boolean = true,
    val certificates: Boolean = true,
    @SerialName("dynamic_watermark") val dynamicWatermark: Boolean = true
)

@Serializable
data class PlatformSettingsDto(
    val id: Int = 1,
    @SerialName("brand_name") val brandName: String = "Course Hub",
    @SerialName("brand_tagline") val brandTagline: String = "Premium Glassmorphism Interactive Learning Platform",
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("contact_email") val contactEmail: String = "accccssss09@gmail.com",
    @SerialName("contact_phone") val contactPhone: String? = null,
    @SerialName("whatsapp_number") val whatsappNumber: String? = null,
    @SerialName("enroll_instructions") val enrollInstructions: String = "",
    @SerialName("default_theme") val defaultTheme: String = "dark",
    @SerialName("registration_enabled") val registrationEnabled: Boolean = true,
    @SerialName("maintenance_mode") val maintenanceMode: Boolean = false,
    @SerialName("maintenance_message") val maintenanceMessage: String = "Course Hub is undergoing scheduled maintenance.",
    @SerialName("announcement_banner") val announcementBanner: String? = null,
    @SerialName("feature_toggles") val featureToggles: FeatureTogglesDto = FeatureTogglesDto()
)

@Serializable
data class LastWatchedDto(
    @SerialName("course_id") val courseId: String = "",
    @SerialName("course_title") val courseTitle: String = "",
    @SerialName("lesson_id") val lessonId: String = "",
    @SerialName("lesson_title") val lessonTitle: String = "",
    @SerialName("last_accessed_at") val lastAccessedAt: String = ""
)

@Serializable
data class AdminStudentDto(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val email: String = "",
    val phone: String? = null,
    val status: String = "active",
    @SerialName("must_change_password") val mustChangePassword: Boolean = false,
    @SerialName("suspended_reason") val suspendedReason: String? = null,
    @SerialName("last_login_at") val lastLoginAt: String? = null,
    @SerialName("never_logged_in") val neverLoggedIn: Boolean? = null,
    @SerialName("last_watched") val lastWatched: LastWatchedDto? = null,
    @SerialName("created_at") val createdAt: String = "",
    val roles: List<String> = listOf("student"),
    val activeCoursesCount: Int = 0
)

@Serializable
data class DailyStudyLogDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("study_date") val studyDate: String = "",
    @SerialName("watched_seconds") val watchedSeconds: Int = 0,
    @SerialName("completed_lessons") val completedLessons: Int = 0,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class BookmarkDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("course_id") val courseId: String = "",
    @SerialName("lesson_id") val lessonId: String = "",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class AdminAuditLogDto(
    val id: String,
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("actor_email") val actorEmail: String? = null,
    val action: String = "",
    @SerialName("target_type") val targetType: String = "",
    @SerialName("target_id") val targetId: String? = null,
    val result: String = "success",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class SecurityEventDto(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("event_type") val eventType: String = "",
    val severity: String = "medium",
    val details: JsonObject? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable data class OkResponse(val ok: Boolean = true, val error: String? = null)
@Serializable data class DeviceSessionRequest(
    val sessionId: String? = null,
    val deviceLabel: String? = null,
    val platform: String = "android",
    val appVersion: String? = null,
    val appBuild: Int? = null
)
@Serializable data class ChangePasswordRequest(val newPassword: String, val currentPassword: String? = null)
@Serializable data class EnrollmentRequestPayload(val courseId: String, val note: String? = null)
@Serializable data class EnrollmentRequestResponse(val ok: Boolean = true, val status: String? = null, val message: String? = null, val error: String? = null)
@Serializable data class MyEnrollmentRequestsResponse(val enrollments: List<EnrollmentDto> = emptyList())
@Serializable data class StudentNotesResponse(val notes: List<StudentNoteDto> = emptyList())
@Serializable data class DeviceSessionClaimResponse(val ok: Boolean = true, val sessionId: String? = null, val isAdmin: Boolean = false, val enforced: Boolean = false)
@Serializable data class DeviceSessionCheckResponse(
    val valid: Boolean = true,
    val active: Boolean? = null,
    val exempt: Boolean? = null,
    val reason: String? = null,
    val activeDevice: String? = null,
    val activeDeviceLabel: String? = null,
    val isAdmin: Boolean = false,
    val enforced: Boolean = false
) {
    val isEffectivelyValid: Boolean get() = active ?: valid
    val effectiveActiveDevice: String? get() = activeDevice ?: activeDeviceLabel
}
@Serializable data class DocumentAccessResponse(val signedUrl: String, val allowDownload: Boolean = false, val fileType: String = "pdf")
@Serializable data class ChatMessagesResponse(val messages: List<DirectMessageDto> = emptyList(), val hasMore: Boolean = false, val oldestTimestamp: String? = null)
@Serializable data class SendMessageRequest(val conversationId: String, val body: String? = null, val attachmentPath: String? = null, val attachmentMime: String? = null)
@Serializable data class SendMessageResponse(val message: DirectMessageDto)
@Serializable data class UploadPathResponse(val path: String)
@Serializable data class ProgressRequest(
    val courseId: String,
    val lessonId: String,
    val lastPositionSeconds: Int,
    val isCompleted: Boolean,
    val watchedDeltaSeconds: Int = 0,
    val explicitCompletionToggle: Boolean = false
)
@Serializable data class LoginEventRequest(
    val email: String? = null,
    val status: String = "success",
    val platform: String = "android",
    val deviceLabel: String? = null,
    val appVersion: String? = null,
    val appBuild: Int? = null
)
@Serializable data class TelemetrySyncRequest(
    val deviceLabel: String? = null,
    val platform: String = "android",
    val appVersion: String? = null,
    val appBuild: Int? = null
)

@Serializable data class ProgressResponse(val progress: LessonProgressDto? = null, val progressPercent: Int = 0)
@Serializable data class SaveNoteRequest(val courseId: String, val lessonId: String, val noteContent: String, val timestampSeconds: Int)
@Serializable data class SaveNoteResponse(val note: StudentNoteDto)
@Serializable data class SecurityEventRequest(val eventType: String, val details: Map<String, String> = emptyMap())
@Serializable data class DeviceTokenRequest(
    val token: String,
    val platform: String = "android",
    val deviceLabel: String? = null,
    val appVersion: String? = null,
    val appBuild: Int? = null,
    val isActive: Boolean = true
)
@Serializable data class AdminStudentsResponse(val students: List<AdminStudentDto> = emptyList())
@Serializable data class AdminStudentDetailEnrollmentDto(
    val id: String? = null,
    @SerialName("course_id") val courseId: String = "",
    @SerialName("course_title") val courseTitle: String? = null,
    val status: String = "active",
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)
@Serializable data class AdminStudentRecentLoginDto(
    @SerialName("created_at") val createdAt: String? = null,
    val platform: String? = null,
    @SerialName("device_label") val deviceLabel: String? = null,
    @SerialName("ip_address") val ipAddress: String? = null,
    @SerialName("location_label") val locationLabel: String? = null,
    @SerialName("app_version") val appVersion: String? = null
)
@Serializable data class AdminStudentRecentWatchedDto(
    @SerialName("course_id") val courseId: String? = null,
    @SerialName("course_title") val courseTitle: String? = null,
    @SerialName("lesson_id") val lessonId: String? = null,
    @SerialName("lesson_title") val lessonTitle: String? = null,
    @SerialName("watched_seconds") val watchedSeconds: Int = 0,
    @SerialName("is_completed") val isCompleted: Boolean = false,
    @SerialName("last_accessed_at") val lastAccessedAt: String? = null
)
@Serializable data class AdminStudentDetailDto(
    val userId: String = "",
    @SerialName("last_login_platform") val lastLoginPlatform: String? = null,
    @SerialName("last_app_version") val lastAppVersion: String? = null,
    @SerialName("last_app_build") val lastAppBuild: Int? = null,
    @SerialName("android_app_version") val androidAppVersion: String? = null,
    @SerialName("android_app_build") val androidAppBuild: Int? = null,
    @SerialName("web_app_version") val webAppVersion: String? = null,
    @SerialName("last_login_device") val lastLoginDevice: String? = null,
    @SerialName("last_login_ip") val lastLoginIp: String? = null,
    @SerialName("last_login_location") val lastLoginLocation: String? = null,
    @SerialName("recent_logins") val recentLogins: List<AdminStudentRecentLoginDto> = emptyList(),
    @SerialName("recent_watched") val recentWatched: List<AdminStudentRecentWatchedDto> = emptyList(),
    val enrollments: List<AdminStudentDetailEnrollmentDto> = emptyList()
)
@Serializable data class AdminStudentDetailResponse(
    val detail: AdminStudentDetailDto? = null,
    val allCourses: List<CourseDto> = emptyList()
)
@Serializable data class AdminCoursesResponse(val courses: List<CourseDto> = emptyList(), val subjects: List<CourseSubjectDto> = emptyList(), val modules: List<CourseModuleDto> = emptyList(), val lessons: List<LessonDto> = emptyList(), val categories: List<CourseCategoryDto> = emptyList())
@Serializable data class AdminEnrollmentsResponse(val enrollments: List<EnrollmentDto> = emptyList())
@Serializable data class AdminDocumentsResponse(val documents: List<DocumentDto> = emptyList())
@Serializable data class AdminAuditLogsResponse(val logs: List<AdminAuditLogDto> = emptyList(), val totalCount: Int = 0, val page: Int = 1, val pageSize: Int = 100, val securityEvents: List<SecurityEventDto> = emptyList())
@Serializable data class AdminSettingsResponse(val settings: PlatformSettingsDto)
@Serializable data class AdminAnnouncementResponse(val announcement: AnnouncementDto? = null, val notifiedCount: Int = 0)
@Serializable data class AdminRoleRequest(val userId: String, val role: String, val mode: String = "add")
@Serializable
data class AdminAnnouncementRequest(
    val action: String = "create",
    val id: String? = null,
    val title: String = "",
    val content: String = "",
    val targetScope: String = "all",
    val courseId: String? = null,
    val targetCourseIds: List<String> = emptyList(),
    val priority: String = "normal",
    val publishMode: String = "immediate",
    val durationPreset: String = "indefinite",
    val isPinned: Boolean = false
)
@Serializable data class AdminEnrollmentRequest(
    val userId: String,
    val courseId: String,
    val status: String = "active",
    val isFreeGrant: Boolean = false,
    val amountRecorded: Double = 0.0,
    val expiresAt: String? = null,
    val verificationNotes: String = ""
)
@Serializable data class AdminStudentActionRequest(
    val action: String,
    val userId: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val tempPassword: String? = null,
    val phone: String? = null,
    val reason: String? = null,
    val forceChange: Boolean = true
)
@Serializable data class AdminCourseActionRequest(
    val entity: String,
    val id: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val description: String? = null,
    val thumbnail_url: String? = null,
    val price: Double? = null,
    val discounted_price: Double? = null,
    val currency: String? = null,
    val instructor_name: String? = null,
    val level: String? = null,
    val publication_status: String? = null,
    val is_free: Boolean? = null,
    val course_id: String? = null,
    val module_id: String? = null,
    val lesson_id: String? = null,
    val youtube_url: String? = null,
    val duration_seconds: Int? = null,
    val sort_order: Int? = null,
    val is_preview: Boolean? = null,
    val is_locked: Boolean? = null,
    val is_published: Boolean? = null
)
@Serializable data class DeleteDocumentRequest(val id: String)
@Serializable data class UpdateDocumentRequest(
    val id: String,
    val title: String? = null,
    val category: String? = null,
    val courseId: String? = null,
    val allowDownload: Boolean = false,
    val isHidden: Boolean? = null,
    val accessMode: String? = null,
    val allowedStudentIds: List<String>? = null
)

@Serializable
data class CachedSessionEnvelope(
    val userId: String,
    val profile: ProfileDto,
    val roles: List<String>,
    val settings: PlatformSettingsDto
)

enum class AppRole(val wire: String) {
    SUPER_ADMIN("super_admin"),
    ADMIN("admin"),
    COURSE_MANAGER("course_manager"),
    MODERATOR("moderator"),
    SUPPORT_STAFF("support_staff"),
    STUDENT("student");

    companion object {
        val ADMIN_SET = setOf(SUPER_ADMIN, ADMIN, COURSE_MANAGER, MODERATOR, SUPPORT_STAFF)
        fun fromWire(value: String): AppRole = entries.firstOrNull { it.wire == value } ?: STUDENT
    }
}

data class UserSessionState(
    val userId: String,
    val profile: ProfileDto,
    val roles: Set<AppRole>,
    val settings: PlatformSettingsDto
) {
    val isSuperAdmin: Boolean get() = AppRole.SUPER_ADMIN in roles
    val isFullAdmin: Boolean get() = isSuperAdmin || AppRole.ADMIN in roles
    val isCourseManager: Boolean get() = AppRole.COURSE_MANAGER in roles
    val isModerator: Boolean get() = AppRole.MODERATOR in roles
    val isSupportStaff: Boolean get() = AppRole.SUPPORT_STAFF in roles
    val isAdmin: Boolean get() = roles.any { it in AppRole.ADMIN_SET }

    // Granular RBAC permissions
    val canViewAnalytics: Boolean get() = isFullAdmin || isCourseManager
    val canViewLiveActivity: Boolean get() = isAdmin
    val canManageCourses: Boolean get() = isFullAdmin || isCourseManager
    val canManageDocuments: Boolean get() = isFullAdmin || isCourseManager
    val canViewStudents: Boolean get() = isFullAdmin || isModerator || isSupportStaff
    val canCreateStudent: Boolean get() = isFullAdmin
    val canSuspendStudent: Boolean get() = isFullAdmin || isModerator
    val canKillStudentSessions: Boolean get() = isFullAdmin || isModerator
    val canResetStudentPassword: Boolean get() = isFullAdmin || isSupportStaff
    val canDeleteStudent: Boolean get() = isSuperAdmin
    val canViewEnrollments: Boolean get() = isAdmin
    val canEditEnrollments: Boolean get() = isFullAdmin || isSupportStaff
    val canAccessInbox: Boolean get() = isFullAdmin || isModerator || isSupportStaff
    val canPublishAnnouncements: Boolean get() = isFullAdmin || isCourseManager || isModerator

    val primaryRoleLabel: String
        get() = when {
            isSuperAdmin -> "Super Admin"
            AppRole.ADMIN in roles -> "Admin"
            isCourseManager -> "Course Manager"
            isModerator -> "Moderator"
            isSupportStaff -> "Support Staff"
            else -> "Student"
        }

    val isSuspended: Boolean get() = profile.status == "suspended" && !isSuperAdmin
    val requiresPasswordChange: Boolean get() = profile.mustChangePassword
    val isInMaintenance: Boolean get() = settings.maintenanceMode && !isAdmin
}

@Serializable
data class StudentLiveActivityDto(
    @SerialName("user_id") val userId: String,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("is_watching") val isWatching: Boolean = false,
    @SerialName("current_course_id") val currentCourseId: String? = null,
    @SerialName("current_course_title") val currentCourseTitle: String? = null,
    @SerialName("current_chapter_title") val currentChapterTitle: String? = null,
    @SerialName("current_lesson_id") val currentLessonId: String? = null,
    @SerialName("current_lesson_title") val currentLessonTitle: String? = null,
    @SerialName("last_active_at") val lastActiveAt: String = "",
    @SerialName("last_login_at") val lastLoginAt: String? = null,
    @SerialName("last_watched_course_title") val lastWatchedCourseTitle: String? = null,
    @SerialName("last_watched_lesson_title") val lastWatchedLessonTitle: String? = null,
    @SerialName("last_watched_at") val lastWatchedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    val profiles: ProfileMiniDto? = null
)

// ============================================================================
// Enterprise Parity DTOs (v2.7.0):
// 1-Click App Updates, Custom RBAC, Staff Activity, Announcement Lifecycle,
// Chat Read Receipts & Moderation
// ============================================================================

@Serializable
data class AdminAppReleaseDto(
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
    val status: String = "draft",
    @SerialName("is_available") val isAvailable: Boolean = true
)

@Serializable
data class GithubAndroidReleaseInfoDto(
    val releaseId: Long = 0L,
    val tagName: String = "",
    val versionNumber: String = "",
    val buildNumber: Int? = null,
    val releaseTitle: String = "",
    val releaseNotes: String = "",
    val publishedAt: String = "",
    val htmlUrl: String = "",
    val assetId: Long? = null,
    val assetName: String? = null,
    val assetSizeBytes: Long? = null,
    val sha256Checksum: String? = null,
    val hasMandatoryTag: Boolean = false
)

@Serializable
data class GithubStatusDto(
    val configured: Boolean = false,
    val repo: String = "",
    val release: GithubAndroidReleaseInfoDto? = null,
    val error: String? = null
)

@Serializable
data class UpdateAdoptionSummaryDto(
    val pending: Int = 0,
    val verified: Int = 0,
    val failed: Int = 0
)

@Serializable
data class AdminUpdatesResponse(
    val migration013Ready: Boolean = true,
    val serverWebVersion: String = "",
    val serverWebBuild: Int = 0,
    val releases: List<AdminAppReleaseDto> = emptyList(),
    val adoptionSummary: UpdateAdoptionSummaryDto = UpdateAdoptionSummaryDto(),
    val githubStatus: GithubStatusDto? = null,
    val activeAndroidRelease: AdminAppReleaseDto? = null
)

@Serializable
data class AdminUpdateActionRequest(
    val action: String,
    val id: String? = null,
    val updateMode: String? = null,
    val mandatoryReason: String? = null,
    val syncGithub: Boolean? = null,
    val status: String? = null,
    val isAvailable: Boolean? = null
)

@Serializable
data class AdminUpdateActionResponse(
    val ok: Boolean = true,
    val release: AdminAppReleaseDto? = null,
    val restored: AdminAppReleaseDto? = null,
    val error: String? = null
)

@Serializable
data class RbacPermissionMetaDto(
    val key: String = "",
    val label: String = "",
    val category: String = "",
    val risk: String = "low"
)

@Serializable
data class RbacRoleDto(
    val roleKey: String = "",
    val displayName: String = "",
    val description: String = "",
    val isSystem: Boolean = false,
    val isCustom: Boolean = false,
    val hierarchyRank: Int = 10,
    val permissions: List<String> = emptyList()
)

@Serializable
data class RbacUserSummaryDto(
    val id: String = "",
    @SerialName("full_name") val fullName: String = "",
    val email: String = "",
    val status: String = "active",
    val roles: List<String> = emptyList(),
    val customRoles: List<String> = emptyList()
)

@Serializable
data class AdminRbacResponse(
    val migrationReady: Boolean = false,
    val activeSuperAdminCount: Int? = null,
    val catalog: List<RbacPermissionMetaDto> = emptyList(),
    val roles: List<RbacRoleDto> = emptyList(),
    val users: List<RbacUserSummaryDto> = emptyList()
)

@Serializable
data class AdminRbacActionRequest(
    val action: String,
    val roleKey: String? = null,
    val displayName: String? = null,
    val description: String? = null,
    val permissions: List<String>? = null,
    val userId: String? = null,
    val confirmText: String? = null,
    val reauthPassword: String? = null
)

@Serializable
data class StaffPresenceItemDto(
    val id: String = "",
    @SerialName("full_name") val fullName: String = "",
    val email: String = "",
    @SerialName("account_status") val accountStatus: String = "active",
    val roles: List<String> = emptyList(),
    val customRoles: List<String> = emptyList(),
    val presenceStatus: String = "offline",
    val activeRoute: String? = null,
    val deviceLabel: String? = null,
    val lastActiveAt: String? = null,
    val lastLoginAt: String? = null,
    val activeSessionsCount: Int = 0
)

@Serializable
data class StaffResourceAssignmentDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("resource_type") val resourceType: String = "",
    @SerialName("resource_id") val resourceId: String = "",
    val notes: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class StaffCourseMiniDto(
    val id: String = "",
    val title: String = ""
)

@Serializable
data class AdminStaffActivityResponse(
    val migration010Ready: Boolean = true,
    val staff: List<StaffPresenceItemDto> = emptyList(),
    val resourceAssignments: List<StaffResourceAssignmentDto> = emptyList(),
    val courses: List<StaffCourseMiniDto> = emptyList()
)

@Serializable
data class StaffActivityActionRequest(
    val action: String,
    val activeRoute: String? = null,
    val deviceLabel: String? = null,
    val isIdle: Boolean? = null,
    val userId: String? = null,
    val resourceType: String? = null,
    val resourceId: String? = null,
    val assignmentId: String? = null,
    val notes: String? = null
)

@Serializable
data class AnnouncementAnalyticsDto(
    val total: Int = 0,
    val active: Int = 0,
    val scheduled: Int = 0,
    val draft: Int = 0,
    val expired: Int = 0,
    val archived: Int = 0,
    val totalViews: Int = 0,
    val totalUniqueReaders: Int = 0
)

@Serializable
data class AdminAnnouncementsListResponse(
    val migration011Ready: Boolean = true,
    val announcements: List<AnnouncementDto> = emptyList(),
    val analytics: AnnouncementAnalyticsDto? = null
)

@Serializable
data class MessageReceiptDto(
    val id: String = "",
    @SerialName("message_id") val messageId: String = "",
    @SerialName("conversation_id") val conversationId: String = "",
    @SerialName("recipient_id") val recipientId: String = "",
    val status: String = "SENT",
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("seen_at") val seenAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ChatReceiptsResponse(
    val migration012Ready: Boolean = true,
    val receipts: List<MessageReceiptDto> = emptyList()
)

@Serializable
data class ReceiptEventPayload(
    val messageId: String,
    val conversationId: String,
    val eventType: String,
    val eventTime: String? = null
)

@Serializable
data class ChatReceiptsBatchRequest(
    val events: List<ReceiptEventPayload>
)

@Serializable
data class AdminChatModerationRequest(
    val action: String,
    val messageId: String? = null,
    val conversationId: String? = null,
    val reason: String? = null
)
