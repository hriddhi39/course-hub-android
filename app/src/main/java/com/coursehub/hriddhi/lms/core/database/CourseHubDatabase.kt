package com.coursehub.hriddhi.lms.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        CachedCourseEntity::class,
        CachedLessonEntity::class,
        CachedBookmarkEntity::class,
        CachedDocumentEntity::class,
        CachedConversationEntity::class,
        CachedMessageEntity::class,
        CachedNotificationEntity::class,
        CachedAnnouncementEntity::class,
        PendingActionEntity::class,
        ChatDraftEntity::class,
        CachedDailyStudyLogEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class CourseHubDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun documentDao(): DocumentDao
    abstract fun chatDao(): ChatDao
    abstract fun notificationDao(): NotificationDao
    abstract fun pendingActionDao(): PendingActionDao
    abstract fun dailyStudyLogDao(): DailyStudyLogDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CourseHubDatabase =
        Room.databaseBuilder(
            context,
            CourseHubDatabase::class.java,
            "coursehub_lms_offline.db"
        ).fallbackToDestructiveMigration().build()

    @Provides fun provideCourseDao(db: CourseHubDatabase): CourseDao = db.courseDao()
    @Provides fun provideBookmarkDao(db: CourseHubDatabase): BookmarkDao = db.bookmarkDao()
    @Provides fun provideDocumentDao(db: CourseHubDatabase): DocumentDao = db.documentDao()
    @Provides fun provideChatDao(db: CourseHubDatabase): ChatDao = db.chatDao()
    @Provides fun provideNotificationDao(db: CourseHubDatabase): NotificationDao = db.notificationDao()
    @Provides fun providePendingActionDao(db: CourseHubDatabase): PendingActionDao = db.pendingActionDao()
    @Provides fun provideDailyStudyLogDao(db: CourseHubDatabase): DailyStudyLogDao = db.dailyStudyLogDao()
}
