package com.coursehub.hriddhi.lms.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_courses")
data class CachedCourseEntity(
    @PrimaryKey val id: String,
    val slug: String,
    val title: String,
    val subtitle: String?,
    val description: String,
    val thumbnailUrl: String?,
    val price: Double,
    val discountedPrice: Double?,
    val currency: String,
    val instructorName: String,
    val level: String,
    val language: String,
    val durationLabel: String,
    val publicationStatus: String,
    val isFeatured: Boolean,
    val isFree: Boolean = false,
    val isEnrolled: Boolean,
    val enrollmentStatus: String, // none, pending, active, revoked
    val progressPercent: Double,
    val completedLessons: Int,
    val totalLessons: Int,
    val lastLessonId: String?,
    val nextLessonTitle: String? = null,
    val structureType: String = "single_subject",
    val updatedAtMs: Long
)

@Entity(tableName = "cached_lessons")
data class CachedLessonEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val subjectId: String? = null,
    val subjectTitle: String? = null,
    val subjectSortOrder: Int = 0,
    val moduleId: String,
    val moduleTitle: String,
    val moduleSortOrder: Int = 0,
    val title: String,
    val description: String?,
    val youtubeUrl: String?,
    val youtubeVideoId: String?,
    val slideUrl: String? = null,
    val slideTitle: String? = null,
    val documentId: String? = null,
    val durationSeconds: Int,
    val sortOrder: Int,
    val isPreview: Boolean,
    val isLocked: Boolean,
    val isCompleted: Boolean,
    val lastPositionSeconds: Int
)

@Entity(tableName = "cached_bookmarks")
data class CachedBookmarkEntity(
    @PrimaryKey val lessonId: String,
    val courseId: String,
    val courseTitle: String,
    val lessonTitle: String,
    val createdAtMs: Long
)

@Entity(tableName = "cached_documents")
data class CachedDocumentEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val title: String,
    val category: String,
    val fileType: String,
    val fileSizeBytes: Long,
    val allowDownload: Boolean,
    val isHidden: Boolean = false,
    val accessMode: String = "course_enrolled",
    val localFilePath: String?,
    val downloadProgress: Int,
    val createdAt: String
)

@Entity(tableName = "cached_conversations")
data class CachedConversationEntity(
    @PrimaryKey val id: String,
    val studentId: String,
    val studentName: String,
    val studentEmail: String,
    val subject: String,
    val lastMessagePreview: String?,
    val lastMessageAt: String,
    val unreadByAdmin: Int,
    val unreadByStudent: Int
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderId: String,
    val senderRole: String,
    val body: String?,
    val attachmentPath: String?,
    val signedAttachmentUrl: String?,
    val deliveryState: String, // SENDING, SENT, FAILED
    val createdAt: String
)

@Entity(tableName = "cached_notifications")
data class CachedNotificationEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val message: String,
    val linkUrl: String?,
    val isRead: Boolean,
    val createdAt: String
)

@Entity(tableName = "cached_announcements")
data class CachedAnnouncementEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val targetScope: String,
    val courseId: String?,
    val isPinned: Boolean,
    val createdAt: String
)

@Entity(tableName = "pending_actions")
data class PendingActionEntity(
    @PrimaryKey val id: String,
    val actionType: String, // SYNC_PROGRESS, SAVE_NOTE, SEND_MESSAGE
    val payloadJson: String,
    val createdAtMs: Long,
    val retryCount: Int = 0
)

@Entity(tableName = "chat_drafts")
data class ChatDraftEntity(
    @PrimaryKey val conversationId: String,
    val draftText: String,
    val updatedAtMs: Long
)

@Entity(tableName = "cached_daily_study_logs")
data class CachedDailyStudyLogEntity(
    @PrimaryKey val studyDate: String, // yyyy-MM-dd (Asia/Dhaka UTC+6)
    val watchedSeconds: Int,
    val completedLessons: Int,
    val updatedAt: String
)
