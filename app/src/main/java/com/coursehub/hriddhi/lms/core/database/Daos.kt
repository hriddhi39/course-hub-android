package com.coursehub.hriddhi.lms.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM cached_courses ORDER BY isEnrolled DESC, isFree DESC, isFeatured DESC, title ASC")
    fun observeAllCourses(): Flow<List<CachedCourseEntity>>

    @Query("SELECT * FROM cached_courses WHERE isEnrolled = 1 OR (isFree = 1 AND publicationStatus = 'published') ORDER BY updatedAtMs DESC")
    fun observeEnrolledCourses(): Flow<List<CachedCourseEntity>>

    @Query("SELECT * FROM cached_courses WHERE id = :courseId")
    suspend fun getCourse(courseId: String): CachedCourseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourses(courses: List<CachedCourseEntity>)

    @Query("SELECT * FROM cached_lessons WHERE courseId = :courseId ORDER BY sortOrder ASC")
    fun observeCourseLessons(courseId: String): Flow<List<CachedLessonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLessons(lessons: List<CachedLessonEntity>)

    @Query("UPDATE cached_lessons SET isCompleted = :completed, lastPositionSeconds = :position WHERE id = :lessonId")
    suspend fun updateLessonProgressLocal(lessonId: String, position: Int, completed: Boolean)

    @Query("DELETE FROM cached_courses")
    suspend fun clearCourses()

    @Query("DELETE FROM cached_lessons")
    suspend fun clearLessons()

    @Query("DELETE FROM cached_courses WHERE id = :courseId")
    suspend fun deleteCourseById(courseId: String)

    @Query("DELETE FROM cached_lessons WHERE courseId = :courseId")
    suspend fun deleteLessonsByCourseId(courseId: String)

    @Query("DELETE FROM cached_lessons WHERE id = :lessonId")
    suspend fun deleteLessonById(lessonId: String)

    @Query("DELETE FROM cached_lessons WHERE moduleId = :moduleId")
    suspend fun deleteLessonsByModuleId(moduleId: String)

    @Query("DELETE FROM cached_lessons WHERE subjectId = :subjectId")
    suspend fun deleteLessonsBySubjectId(subjectId: String)

    @Query("DELETE FROM cached_courses WHERE id NOT IN (:activeIds)")
    suspend fun deleteCoursesNotIn(activeIds: List<String>)

    @Query("DELETE FROM cached_lessons WHERE courseId NOT IN (:activeCourseIds)")
    suspend fun deleteLessonsForRemovedCourses(activeCourseIds: List<String>)

    @Query("DELETE FROM cached_lessons WHERE courseId = :courseId AND id NOT IN (:activeLessonIds)")
    suspend fun deleteLessonsNotIn(courseId: String, activeLessonIds: List<String>)

    @Transaction
    suspend fun replaceAllCourses(courses: List<CachedCourseEntity>) {
        if (courses.isEmpty()) {
            clearCourses()
            clearLessons()
        } else {
            val activeIds = courses.map { it.id }
            deleteCoursesNotIn(activeIds)
            deleteLessonsForRemovedCourses(activeIds)
            upsertCourses(courses)
        }
    }

    @Transaction
    suspend fun replaceCourseLessons(courseId: String, lessons: List<CachedLessonEntity>) {
        if (lessons.isEmpty()) {
            deleteLessonsByCourseId(courseId)
        } else {
            deleteLessonsNotIn(courseId, lessons.map { it.id })
            upsertLessons(lessons)
        }
    }
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM cached_bookmarks ORDER BY createdAtMs DESC")
    fun observeBookmarks(): Flow<List<CachedBookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM cached_bookmarks WHERE lessonId = :lessonId)")
    fun isBookmarked(lessonId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: CachedBookmarkEntity)

    @Query("DELETE FROM cached_bookmarks WHERE lessonId = :lessonId")
    suspend fun removeBookmark(lessonId: String)

    @Query("DELETE FROM cached_bookmarks")
    suspend fun clearBookmarks()

    @Query("DELETE FROM cached_bookmarks WHERE courseId = :courseId")
    suspend fun deleteBookmarksByCourseId(courseId: String)

    @Query("DELETE FROM cached_bookmarks WHERE courseId NOT IN (:activeCourseIds)")
    suspend fun deleteBookmarksForRemovedCourses(activeCourseIds: List<String>)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM cached_documents ORDER BY createdAt DESC")
    fun observeAllDocuments(): Flow<List<CachedDocumentEntity>>

    @Query("SELECT * FROM cached_documents WHERE courseId = :courseId ORDER BY createdAt DESC")
    fun observeCourseDocuments(courseId: String): Flow<List<CachedDocumentEntity>>

    @Query("SELECT * FROM cached_documents WHERE id = :docId")
    suspend fun getDocument(docId: String): CachedDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocuments(docs: List<CachedDocumentEntity>)

    @Query("UPDATE cached_documents SET localFilePath = NULL, downloadProgress = 0")
    suspend fun clearOfflineLocalPathsOnly()

    @Query("DELETE FROM cached_documents")
    suspend fun clearDocuments()

    @Query("SELECT * FROM cached_documents")
    suspend fun getAllDocumentsSnapshot(): List<CachedDocumentEntity>

    @Query("SELECT * FROM cached_documents WHERE courseId = :courseId")
    suspend fun getCourseDocumentsSnapshot(courseId: String): List<CachedDocumentEntity>

    @Query("DELETE FROM cached_documents WHERE id = :docId")
    suspend fun deleteDocumentById(docId: String)

    @Query("DELETE FROM cached_documents WHERE courseId = :courseId")
    suspend fun deleteDocumentsByCourseId(courseId: String)

    @Query("DELETE FROM cached_documents WHERE id NOT IN (:activeIds)")
    suspend fun deleteDocumentsNotIn(activeIds: List<String>)

    @Transaction
    suspend fun replaceAllDocuments(docs: List<CachedDocumentEntity>) {
        if (docs.isEmpty()) {
            clearDocuments()
        } else {
            deleteDocumentsNotIn(docs.map { it.id })
            upsertDocuments(docs)
        }
    }
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM cached_conversations ORDER BY lastMessageAt DESC")
    fun observeConversations(): Flow<List<CachedConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversations(conversations: List<CachedConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: CachedConversationEntity)

    @Query("UPDATE cached_conversations SET unreadByAdmin = 0 WHERE id = :conversationId")
    suspend fun clearAdminUnreadLocal(conversationId: String)

    @Query("UPDATE cached_conversations SET unreadByStudent = 0 WHERE id = :conversationId")
    suspend fun clearStudentUnreadLocal(conversationId: String)

    @Query("SELECT * FROM cached_messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun getMessagesSnapshot(conversationId: String): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<CachedMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: CachedMessageEntity)

    @Query("DELETE FROM cached_messages WHERE id = :id")
    suspend fun deleteMessageById(id: String)

    @Query("DELETE FROM cached_messages WHERE conversationId = :conversationId")
    suspend fun clearMessagesForConversation(conversationId: String)

    @Query("SELECT * FROM chat_drafts WHERE conversationId = :conversationId")
    suspend fun getDraft(conversationId: String): ChatDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: ChatDraftEntity)

    @Query("DELETE FROM chat_drafts WHERE conversationId = :conversationId")
    suspend fun clearDraft(conversationId: String)

    @Query("DELETE FROM cached_conversations")
    suspend fun clearConversations()

    @Query("DELETE FROM cached_messages")
    suspend fun clearMessages()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM cached_notifications ORDER BY createdAt DESC")
    fun observeNotifications(): Flow<List<CachedNotificationEntity>>

    @Query("SELECT COUNT(*) FROM cached_notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotifications(items: List<CachedNotificationEntity>)

    @Query("UPDATE cached_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markReadLocal(id: String)

    @Query("UPDATE cached_notifications SET isRead = 1")
    suspend fun markAllReadLocal()

    @Query("UPDATE cached_notifications SET isRead = 1 WHERE linkUrl LIKE '%' || :conversationId || '%'")
    suspend fun markConversationNotificationsReadLocal(conversationId: String)

    @Query("UPDATE cached_notifications SET isRead = 1 WHERE type IN ('student_message', 'admin_reply', 'chat_message', 'direct_message', 'message') OR linkUrl LIKE '%/chat%' OR linkUrl LIKE '%conversationId=%'")
    suspend fun markAllChatNotificationsReadLocal()

    @Query("SELECT * FROM cached_announcements ORDER BY isPinned DESC, createdAt DESC")
    fun observeAnnouncements(): Flow<List<CachedAnnouncementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnouncements(items: List<CachedAnnouncementEntity>)

    @Query("DELETE FROM cached_notifications")
    suspend fun clearNotifications()

    @Query("DELETE FROM cached_announcements")
    suspend fun clearAnnouncements()

    @Query("DELETE FROM cached_announcements WHERE id NOT IN (:activeIds)")
    suspend fun deleteAnnouncementsNotIn(activeIds: List<String>)

    @Query("DELETE FROM cached_notifications WHERE id NOT IN (:activeIds)")
    suspend fun deleteNotificationsNotIn(activeIds: List<String>)

    @Transaction
    suspend fun replaceAllAnnouncements(items: List<CachedAnnouncementEntity>) {
        if (items.isEmpty()) {
            clearAnnouncements()
        } else {
            deleteAnnouncementsNotIn(items.map { it.id })
            upsertAnnouncements(items)
        }
    }

    @Transaction
    suspend fun replaceAllNotifications(items: List<CachedNotificationEntity>) {
        if (items.isEmpty()) {
            clearNotifications()
        } else {
            deleteNotificationsNotIn(items.map { it.id })
            upsertNotifications(items)
        }
    }
}

@Dao
interface PendingActionDao {
    @Query("SELECT * FROM pending_actions ORDER BY createdAtMs ASC")
    suspend fun getAllPending(): List<PendingActionEntity>

    @Query("SELECT COUNT(*) FROM pending_actions")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(action: PendingActionEntity)

    @Query("DELETE FROM pending_actions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE pending_actions SET retryCount = retryCount + 1 WHERE id = :id")
    suspend fun incrementRetry(id: String)

    @Query("DELETE FROM pending_actions")
    suspend fun clearAll()
}

@Dao
interface DailyStudyLogDao {
    @Query("SELECT * FROM cached_daily_study_logs WHERE studyDate >= :sinceDate ORDER BY studyDate ASC")
    fun observeLogsSince(sinceDate: String): Flow<List<CachedDailyStudyLogEntity>>

    @Query("SELECT * FROM cached_daily_study_logs WHERE studyDate = :studyDate")
    suspend fun getByDate(studyDate: String): CachedDailyStudyLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: CachedDailyStudyLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLogs(logs: List<CachedDailyStudyLogEntity>)

    @Query("DELETE FROM cached_daily_study_logs WHERE studyDate NOT IN (:activeDates)")
    suspend fun deleteLogsNotIn(activeDates: List<String>)

    @Query("DELETE FROM cached_daily_study_logs")
    suspend fun clearLogs()

    @Transaction
    suspend fun replaceAllLogs(logs: List<CachedDailyStudyLogEntity>) {
        if (logs.isEmpty()) {
            clearLogs()
        } else {
            deleteLogsNotIn(logs.map { it.studyDate })
            upsertLogs(logs)
        }
    }
}
