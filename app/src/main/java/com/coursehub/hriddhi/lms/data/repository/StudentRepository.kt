package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import com.coursehub.hriddhi.lms.core.database.*
import com.coursehub.hriddhi.lms.core.network.ConnectivityMonitor
import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.network.toReadableApiMessage
import com.coursehub.hriddhi.lms.core.sync.OfflineSyncWorker
import com.coursehub.hriddhi.lms.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StudentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
    private val api: CourseHubApi,
    private val courseDao: CourseDao,
    private val bookmarkDao: BookmarkDao,
    private val notificationDao: NotificationDao,
    private val pendingActionDao: PendingActionDao,
    private val connectivity: ConnectivityMonitor,
    private val documentRepository: DocumentRepository,
    private val json: Json
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var realtimeSyncUserId: String? = null
    private var realtimeJob: Job? = null
    private var debounceSyncJob: Job? = null
    @Volatile private var activeCourseId: String? = null

    fun setActiveCourseForSync(courseId: String?) {
        activeCourseId = courseId
    }

    fun syncNow(userId: String) {
        scheduleDebouncedSync(userId, delayMs = 0L)
    }

    private fun scheduleDebouncedSync(userId: String, delayMs: Long = 350L) {
        debounceSyncJob?.cancel()
        debounceSyncJob = syncScope.launch {
            if (delayMs > 0L) delay(delayMs)
            runCatching { refreshDashboardData(userId) }
            runCatching { documentRepository.refreshDocuments() }
            activeCourseId?.let { cid ->
                runCatching { refreshCourseCurriculum(userId, cid) }
            }
        }
    }

    fun startRealtimeCatalogSync(userId: String) {
        if (realtimeSyncUserId == userId && realtimeJob?.isActive == true) return
        stopRealtimeCatalogSync()
        realtimeSyncUserId = userId

        realtimeJob = syncScope.launch {
            runCatching {
                val channel = supabase.realtime.channel("catalog_live_sync_$userId")
                val coursesFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "courses" }
                val subjectsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "course_subjects" }
                val modulesFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "course_modules" }
                val lessonsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "lessons" }
                val enrollmentsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "enrollments" }
                val documentsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "documents" }
                val announcementsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = "announcements" }

                channel.subscribe()

                launch { coursesFlow.collect { scheduleDebouncedSync(userId) } }
                launch { subjectsFlow.collect { scheduleDebouncedSync(userId) } }
                launch { modulesFlow.collect { scheduleDebouncedSync(userId) } }
                launch { lessonsFlow.collect { scheduleDebouncedSync(userId) } }
                launch { enrollmentsFlow.collect { scheduleDebouncedSync(userId) } }
                launch { documentsFlow.collect { scheduleDebouncedSync(userId) } }
                launch { announcementsFlow.collect { scheduleDebouncedSync(userId) } }
            }
        }
    }

    fun stopRealtimeCatalogSync() {
        debounceSyncJob?.cancel()
        realtimeJob?.cancel()
        realtimeSyncUserId = null
        activeCourseId = null
    }

    fun observeAllCourses(): Flow<List<CachedCourseEntity>> = courseDao.observeAllCourses()
    fun observeEnrolledCourses(): Flow<List<CachedCourseEntity>> = courseDao.observeEnrolledCourses()
    fun observeCourseLessons(courseId: String): Flow<List<CachedLessonEntity>> = courseDao.observeCourseLessons(courseId)
    fun observeBookmarks(): Flow<List<CachedBookmarkEntity>> = bookmarkDao.observeBookmarks()
    fun isLessonBookmarked(lessonId: String): Flow<Boolean> = bookmarkDao.isBookmarked(lessonId)
    fun observeNotifications(): Flow<List<CachedNotificationEntity>> = notificationDao.observeNotifications()
    fun observeUnreadNotificationCount(): Flow<Int> = notificationDao.observeUnreadCount()
    fun observeAnnouncements(): Flow<List<CachedAnnouncementEntity>> = notificationDao.observeAnnouncements()
    fun observePendingSyncCount(): Flow<Int> = pendingActionDao.observePendingCount()

    suspend fun refreshDashboardData(userId: String): Result<Unit> = runCatching {
        coroutineScope {
            val coursesDef = async {
                supabase.postgrest["courses"]
                    .select { order("created_at", Order.DESCENDING) }
                    .decodeList<CourseDto>()
            }
            val enrollmentsDef = async {
                runCatching {
                    supabase.postgrest["enrollments"]
                        .select { filter { eq("user_id", userId) } }
                        .decodeList<EnrollmentDto>()
                }.getOrDefault(emptyList())
            }
            val progressDef = async {
                runCatching {
                    supabase.postgrest["course_progress"]
                        .select { filter { eq("user_id", userId) } }
                        .decodeList<CourseProgressDto>()
                }.getOrDefault(emptyList())
            }
            val announcementsDef = async {
                runCatching {
                    supabase.postgrest["announcements"]
                        .select { order("created_at", Order.DESCENDING) }
                        .decodeList<AnnouncementDto>()
                }.getOrDefault(emptyList())
            }
            val notificationsDef = async {
                runCatching {
                    supabase.postgrest["notifications"]
                        .select {
                            filter { eq("user_id", userId) }
                            order("created_at", Order.DESCENDING)
                        }.decodeList<NotificationDto>()
                }.getOrDefault(emptyList())
            }

            val courses = coursesDef.await()
            val enrollments = enrollmentsDef.await()
            val progressList = progressDef.await()
            val announcements = announcementsDef.await()
            val notifications = notificationsDef.await()

        val enrollmentMap = enrollments.associateBy { it.courseId }
        val progressMap = progressList.associateBy { it.courseId }
        val now = System.currentTimeMillis()

        val entities = courses.map { c ->
            val enroll = enrollmentMap[c.id]
            val status = enroll?.status ?: "none"
            val prog = progressMap[c.id]
            CachedCourseEntity(
                id = c.id,
                slug = c.slug,
                title = c.title,
                subtitle = c.subtitle,
                description = c.description,
                thumbnailUrl = c.thumbnailUrl,
                price = c.price,
                discountedPrice = c.discountedPrice,
                currency = c.currency,
                instructorName = c.instructorName,
                level = c.level,
                language = c.language,
                durationLabel = c.durationLabel,
                publicationStatus = c.publicationStatus,
                isFeatured = c.isFeatured,
                isEnrolled = status == "active",
                enrollmentStatus = status,
                progressPercent = prog?.progressPercent ?: 0.0,
                completedLessons = prog?.completedLessons ?: 0,
                totalLessons = prog?.totalLessons ?: 0,
                lastLessonId = prog?.lastLessonId,
                structureType = c.structureType,
                updatedAtMs = now
            )
        }
        courseDao.replaceAllCourses(entities)
        if (entities.isEmpty()) {
            bookmarkDao.clearBookmarks()
        } else {
            bookmarkDao.deleteBookmarksForRemovedCourses(entities.map { it.id })
        }

            notificationDao.replaceAllAnnouncements(
                announcements.map {
                    CachedAnnouncementEntity(
                        id = it.id,
                        title = it.title,
                        content = it.content,
                        targetScope = it.targetScope,
                        courseId = it.courseId,
                        isPinned = it.isPinned,
                        createdAt = it.createdAt
                    )
                }
            )

            notificationDao.replaceAllNotifications(
                notifications.map {
                    CachedNotificationEntity(
                        id = it.id,
                        type = it.type,
                        title = it.title,
                        message = it.message,
                        linkUrl = it.linkUrl,
                        isRead = it.isRead,
                        createdAt = it.createdAt
                    )
                }
            )
        }
        Unit
    }

    suspend fun refreshCourseCurriculum(userId: String, courseId: String): Result<Unit> = runCatching {
        val (subjects, modules, lessons, progresses) = coroutineScope {
            val sDef = async {
                runCatching {
                    supabase.postgrest["course_subjects"]
                        .select {
                            filter { eq("course_id", courseId) }
                            order("sort_order", Order.ASCENDING)
                        }.decodeList<CourseSubjectDto>()
                }.getOrDefault(emptyList())
            }
            val mDef = async {
                supabase.postgrest["course_modules"]
                    .select {
                        filter { eq("course_id", courseId) }
                        order("sort_order", Order.ASCENDING)
                    }.decodeList<CourseModuleDto>()
            }
            val lDef = async {
                supabase.postgrest["lessons"]
                    .select {
                        filter { eq("course_id", courseId) }
                        order("sort_order", Order.ASCENDING)
                    }.decodeList<LessonDto>()
            }
            val pDef = async {
                runCatching {
                    supabase.postgrest["lesson_progress"]
                        .select {
                            filter {
                                eq("user_id", userId)
                                eq("course_id", courseId)
                            }
                        }.decodeList<LessonProgressDto>()
                }.getOrDefault(emptyList()).associateBy { it.lessonId }
            }
            CurriculumQuad(sDef.await(), mDef.await(), lDef.await(), pDef.await())
        }
        val subjectMap = subjects.associateBy { it.id }
        val moduleMap = modules.associateBy { it.id }

        courseDao.replaceCourseLessons(courseId, 
            lessons.map { l ->
                val prog = progresses[l.id]
                val mod = moduleMap[l.moduleId]
                val subj = mod?.subjectId?.let { subjectMap[it] }
                CachedLessonEntity(
                    id = l.id,
                    courseId = l.courseId,
                    subjectId = subj?.id,
                    subjectTitle = subj?.title,
                    subjectSortOrder = subj?.sortOrder ?: 0,
                    moduleId = l.moduleId,
                    moduleTitle = mod?.title ?: "General / All Classes",
                    moduleSortOrder = mod?.sortOrder ?: 0,
                    title = l.title,
                    description = l.description,
                    youtubeUrl = l.youtubeUrl,
                    youtubeVideoId = l.youtubeVideoId ?: YouTubeUtils.extractVideoId(l.youtubeUrl),
                    slideUrl = l.slideUrl,
                    slideTitle = l.slideTitle,
                    documentId = l.documentId,
                    durationSeconds = l.durationSeconds,
                    sortOrder = l.sortOrder,
                    isPreview = l.isPreview,
                    isLocked = l.isLocked,
                    isCompleted = prog?.isCompleted == true,
                    lastPositionSeconds = prog?.lastPositionSeconds ?: 0
                )
            }
        )
        Unit
    }

    suspend fun toggleBookmark(
        userId: String,
        courseId: String,
        courseTitle: String,
        lessonId: String,
        lessonTitle: String,
        currentlyBookmarked: Boolean
    ) {
        if (currentlyBookmarked) {
            bookmarkDao.removeBookmark(lessonId)
            runCatching {
                supabase.postgrest["lesson_bookmarks"].delete {
                    filter {
                        eq("user_id", userId)
                        eq("lesson_id", lessonId)
                    }
                }
            }
        } else {
            bookmarkDao.upsertBookmark(
                CachedBookmarkEntity(
                    lessonId = lessonId,
                    courseId = courseId,
                    courseTitle = courseTitle,
                    lessonTitle = lessonTitle,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            runCatching {
                supabase.postgrest["lesson_bookmarks"].insert(
                    mapOf("user_id" to userId, "course_id" to courseId, "lesson_id" to lessonId)
                )
            }
        }
    }

    suspend fun syncLessonProgress(
        courseId: String,
        lessonId: String,
        positionSeconds: Int,
        isCompleted: Boolean
    ) {
        courseDao.updateLessonProgressLocal(lessonId, positionSeconds, isCompleted)
        val req = ProgressRequest(courseId, lessonId, positionSeconds, isCompleted)
        if (connectivity.isOnline.value) {
            val result = runCatching { api.syncLessonProgress(req) }
            if (result.isSuccess) return
        }
        pendingActionDao.enqueue(
            PendingActionEntity(
                id = "progress_${courseId}_$lessonId",
                actionType = OfflineSyncWorker.ACTION_SYNC_PROGRESS,
                payloadJson = json.encodeToString(req),
                createdAtMs = System.currentTimeMillis()
            )
        )
        OfflineSyncWorker.schedule(context)
    }

    suspend fun loadLessonNotes(userId: String, lessonId: String): List<StudentNoteDto> =
        runCatching {
            supabase.postgrest["student_notes"]
                .select {
                    filter {
                        eq("user_id", userId)
                        eq("lesson_id", lessonId)
                    }
                    order("created_at", Order.DESCENDING)
                }.decodeList<StudentNoteDto>()
        }.getOrDefault(emptyList())

    suspend fun saveNote(courseId: String, lessonId: String, content: String, timestampSeconds: Int): Result<Unit> =
        runCatching {
            val req = SaveNoteRequest(courseId, lessonId, content.trim(), timestampSeconds)
            if (connectivity.isOnline.value) {
                api.saveStudentNote(req)
            } else {
                pendingActionDao.enqueue(
                    PendingActionEntity(
                        id = "note_${UUID.randomUUID()}",
                        actionType = OfflineSyncWorker.ACTION_SAVE_NOTE,
                        payloadJson = json.encodeToString(req),
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                OfflineSyncWorker.schedule(context)
            }
            Unit
        }.recoverCatching { e ->
            throw IllegalStateException(e.toReadableApiMessage("Could not save note."), e)
        }

    suspend fun markNotificationRead(id: String) {
        notificationDao.markReadLocal(id)
        runCatching {
            supabase.postgrest["notifications"].update({
                set("is_read", true)
            }) {
                filter { eq("id", id) }
            }
        }
    }

    suspend fun getCourseById(courseId: String): CachedCourseEntity? = courseDao.getCourse(courseId)
}

private data class CurriculumQuad(
    val subjects: List<CourseSubjectDto>,
    val modules: List<CourseModuleDto>,
    val lessons: List<LessonDto>,
    val progresses: Map<String, LessonProgressDto>
)
