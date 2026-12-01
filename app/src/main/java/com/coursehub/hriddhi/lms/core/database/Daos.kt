package com.coursehub.hriddhi.lms.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM cached_courses ORDER BY isEnrolled DESC, isFeatured DESC, title ASC")
    fun observeAllCourses(): Flow<List<CachedCourseEntity>>

    @Query("SELECT * FROM cached_courses WHERE isEnrolled = 1 ORDER BY updatedAtMs DESC")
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
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM cached_documents ORDER BY createdAt DESC")
    fun observeAllDocuments(): Flow<List<CachedDocumentEntity>>

    @Query("SELECT * FROM cached_documents WHERE courseId = :courseId ORDER BY createdAt DESC")
    fun observeCourseDocuments(courseId: String): Flow<List<CachedDocumentEntity>>

    @Query("SELECT * FROM cached_documents WHERE localFilePath IS NOT NULL")
    fun observeDownloadedDocuments(): Flow<List<CachedDocumentEntity>>

    @Query("SELECT * FROM cached_documents WHERE id = :docId")
    suspend fun getDocument(docId: String): CachedDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocuments(docs: List<CachedDocumentEntity>)

    @Query("UPDATE cached_documents SET localFilePath = :localPath, downloadProgress = :progress WHERE id = :docId")
    suspend fun updateDownloadStatus(docId: String, localPath: String?, progress: Int)

    @Query("DELETE FROM cached_documents")
    suspend fun clearDocuments()
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM cached_conversations ORDER BY lastMessageAt DESC")
    fun observeConversations(): Flow<List<CachedConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversations(conversations: List<CachedConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: CachedConversationEntity)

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

    @Query("SELECT * FROM cached_announcements ORDER BY isPinned DESC, createdAt DESC")
    fun observeAnnouncements(): Flow<List<CachedAnnouncementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnouncements(items: List<CachedAnnouncementEntity>)

    @Query("DELETE FROM cached_notifications")
    suspend fun clearNotifications()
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
