package com.coursehub.hriddhi.lms.data.repository

import android.content.Context
import android.util.Log
import com.coursehub.hriddhi.lms.core.database.*
import com.coursehub.hriddhi.lms.core.network.ConnectivityMonitor
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.core.sync.OfflineSyncWorker
import com.coursehub.hriddhi.lms.data.model.*
import com.coursehub.hriddhi.lms.feature.notifications.CourseHubFirebaseMessagingService
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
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
    private val dailyStudyLogDao: DailyStudyLogDao,
    private val connectivity: ConnectivityMonitor,
    private val json: Json
) {
    private val dhakaZone: ZoneId = ZoneId.of("Asia/Dhaka")
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun todayStudyDateString(): String = LocalDate.now(dhakaZone).format(dateFormatter)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debounceSyncJob: Job? = null
    @Volatile private var activeCourseId: String? = null
    @Volatile private var lastDashboardSyncMs: Long = 0L

    fun setActiveCourseForSync(courseId: String?) {
        activeCourseId = courseId
    }

    /**
     * Egress-friendly foreground sync: skips redundant multi-table queries if local Room cache
     * was already refreshed within [minIntervalMs] (default 5 minutes).
     * Explicit Pull-to-Refresh and Manual Refresh always call [refreshDashboardData] directly.
     */
    fun syncIfStale(userId: String, minIntervalMs: Long = 5 * 60_000L) {
        val now = System.currentTimeMillis()
        if (now - lastDashboardSyncMs < minIntervalMs) return
        syncNow(userId)
    }

    fun syncNow(userId: String) {
        debounceSyncJob?.cancel()
        debounceSyncJob = syncScope.launch {
            runCatching { refreshDashboardData(userId) }
            activeCourseId?.let { cid ->
                runCatching { refreshCourseCurriculum(userId, cid) }
            }
        }
    }

    fun stopRealtimeCatalogSync() {
        debounceSyncJob?.cancel()
        activeCourseId = null
        lastDashboardSyncMs = 0L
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
    fun observeWeeklyStudyLogs(): Flow<List<CachedDailyStudyLogEntity>> {
        val sinceDate = LocalDate.now(dhakaZone).minusDays(6).format(dateFormatter)
        return dailyStudyLogDao.observeLogsSince(sinceDate)
    }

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
                        .select {
                            order("created_at", Order.DESCENDING)
                            limit(30)
                        }
                        .decodeList<AnnouncementDto>()
                }.getOrDefault(emptyList())
            }
            val notificationsDef = async {
                runCatching {
                    supabase.postgrest["notifications"]
                        .select {
                            filter { eq("user_id", userId) }
                            order("created_at", Order.DESCENDING)
                            limit(50)
                        }.decodeList<NotificationDto>()
                }.getOrDefault(emptyList())
            }
            val studyLogsDef = async {
                val sinceDate = LocalDate.now(dhakaZone).minusDays(6).format(dateFormatter)
                runCatching {
                    supabase.postgrest["daily_study_logs"]
                        .select {
                            filter {
                                eq("user_id", userId)
                                gte("study_date", sinceDate)
                            }
                            order("study_date", Order.ASCENDING)
                        }.decodeList<DailyStudyLogDto>()
                }.getOrNull()
            }
            val bookmarksDef = async {
                runCatching {
                    supabase.postgrest["bookmarks"]
                        .select {
                            filter { eq("user_id", userId) }
                            order("created_at", Order.DESCENDING)
                        }.decodeList<BookmarkDto>()
                }.getOrNull()
            }

            val courses = coursesDef.await()
            val enrollments = enrollmentsDef.await()
            val progressList = progressDef.await()
            val announcements = announcementsDef.await()
            val notifications = notificationsDef.await()
            val studyLogs = studyLogsDef.await()
            val remoteBookmarks = bookmarksDef.await()

        val enrollmentMap = enrollments.associateBy { it.courseId }
        val progressMap = progressList.associateBy { it.courseId }
        val now = System.currentTimeMillis()
        val nowInstant = Instant.now()

        // Low-egress narrow projection: fetch ONLY (id, course_id, title, sort_order, is_locked) for accessible courses
        val accessibleIdsForLessons = courses.filter { c ->
            val en = enrollmentMap[c.id]
            val exp = en?.expiresAt?.takeIf { it.isNotBlank() }?.let {
                runCatching { Instant.parse(it).isBefore(nowInstant) }.getOrDefault(false)
            } ?: false
            (en?.status == "active" && !exp) || (c.isFree && c.publicationStatus == "published")
        }.map { it.id }

        val (courseLessonsByCourse, completedLessonIds) = if (accessibleIdsForLessons.isNotEmpty()) {
            val lessonsListDef = async {
                runCatching {
                    supabase.postgrest["lessons"]
                        .select(Columns.list("id", "course_id", "title", "sort_order", "is_locked")) {
                            filter { isIn("course_id", accessibleIdsForLessons) }
                            order("sort_order", Order.ASCENDING)
                        }.decodeList<LessonSummaryDto>()
                }.getOrDefault(emptyList())
            }
            val lpListDef = async {
                runCatching {
                    supabase.postgrest["lesson_progress"]
                        .select(Columns.list("lesson_id")) {
                            filter {
                                eq("user_id", userId)
                                eq("is_completed", true)
                            }
                        }.decodeList<LessonProgressDto>()
                        .map { it.lessonId }
                        .toSet()
                }.getOrDefault(emptySet())
            }
            lessonsListDef.await().groupBy { it.courseId } to lpListDef.await()
        } else emptyMap<String, List<LessonSummaryDto>>() to emptySet<String>()

        val entities = courses.map { c ->
            val enroll = enrollmentMap[c.id]
            val rawStatus = enroll?.status ?: "none"
            val isExpired = enroll?.expiresAt?.takeIf { it.isNotBlank() }?.let { exp ->
                runCatching { Instant.parse(exp).isBefore(nowInstant) }.getOrDefault(false)
            } ?: false
            val status = if (rawStatus == "active" && isExpired) "expired" else rawStatus
            val prog = progressMap[c.id]
            val cLessons = courseLessonsByCourse[c.id].orEmpty()
            val lastWatchedLesson = prog?.lastLessonId?.let { lid -> cLessons.firstOrNull { it.id == lid } }
            val firstUncompleted = cLessons.firstOrNull { it.id !in completedLessonIds && !it.isLocked }
            val resolvedNextLesson = when {
                lastWatchedLesson != null && lastWatchedLesson.id !in completedLessonIds -> lastWatchedLesson
                firstUncompleted != null -> firstUncompleted
                lastWatchedLesson != null -> lastWatchedLesson
                else -> cLessons.firstOrNull()
            }
            val updatedAtFromProg = prog?.updatedAt?.takeIf { it.isNotBlank() }?.let {
                runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
            } ?: 0L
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
                isFree = c.isFree,
                isEnrolled = status == "active",
                enrollmentStatus = status,
                progressPercent = prog?.progressPercent ?: 0.0,
                completedLessons = prog?.completedLessons ?: 0,
                totalLessons = (prog?.totalLessons ?: 0).coerceAtLeast(cLessons.size),
                lastLessonId = resolvedNextLesson?.id ?: prog?.lastLessonId,
                nextLessonTitle = resolvedNextLesson?.title,
                structureType = c.structureType,
                updatedAtMs = updatedAtFromProg
            )
        }
        lastDashboardSyncMs = now
        courseDao.replaceAllCourses(entities)

        // Sync remote bookmarks table cleanly (with lesson/course title resolution)
        if (entities.isEmpty()) {
            bookmarkDao.clearBookmarks()
        } else {
            bookmarkDao.deleteBookmarksForRemovedCourses(entities.map { it.id })
            if (remoteBookmarks != null) {
                val courseTitleMap = entities.associate { it.id to it.title }
                val lessonIds = remoteBookmarks.map { it.lessonId }.distinct()
                val lessonTitleMap = if (lessonIds.isNotEmpty()) {
                    runCatching {
                        supabase.postgrest["lessons"]
                            .select(Columns.list("id", "course_id", "title", "sort_order", "is_locked")) {
                                filter { isIn("id", lessonIds) }
                            }.decodeList<LessonSummaryDto>()
                            .associate { it.id to it.title }
                    }.getOrDefault(emptyMap())
                } else emptyMap()

                bookmarkDao.clearBookmarks()
                remoteBookmarks.forEach { bm ->
                    val createdMs = runCatching { Instant.parse(bm.createdAt).toEpochMilli() }.getOrDefault(now)
                    bookmarkDao.upsertBookmark(
                        CachedBookmarkEntity(
                            lessonId = bm.lessonId,
                            courseId = bm.courseId,
                            courseTitle = courseTitleMap[bm.courseId] ?: "Course",
                            lessonTitle = lessonTitleMap[bm.lessonId] ?: "Bookmarked Lesson",
                            createdAtMs = createdMs
                        )
                    )
                }
            }
        }

        // Sync real daily_study_logs (date-wise Asia/Dhaka)
        if (studyLogs != null) {
            dailyStudyLogDao.replaceAllLogs(
                studyLogs.filter { it.studyDate.isNotBlank() }.map { log ->
                    CachedDailyStudyLogEntity(
                        studyDate = log.studyDate,
                        watchedSeconds = log.watchedSeconds.coerceAtLeast(0),
                        completedLessons = log.completedLessons.coerceAtLeast(0),
                        updatedAt = log.updatedAt
                    )
                }
            )
        }

        // Filter announcements: only active, non-expired, and scoped to "all" or student's accessible courses
        val accessibleCourseIds = entities
            .filter { it.isEnrolled || (it.isFree && it.publicationStatus == "published") }
            .map { it.id }
            .toSet()

        val visibleAnnouncements = announcements.filter { ann ->
            val statusActive = ann.status.equals("active", ignoreCase = true) || ann.status.isBlank()
            val notExpired = ann.expiresAt.isNullOrBlank() || runCatching {
                Instant.parse(ann.expiresAt).isAfter(nowInstant)
            }.getOrDefault(true)
            val scopeMatches = ann.targetScope.equals("all", ignoreCase = true) ||
                ann.courseId == null ||
                ann.courseId in accessibleCourseIds
            statusActive && notExpired && scopeMatches
        }

            notificationDao.replaceAllAnnouncements(
                visibleAnnouncements.map {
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
                    youtubeVideoId = l.youtubeVideoId,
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
                supabase.postgrest["bookmarks"].delete {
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
                supabase.postgrest["bookmarks"].insert(
                    mapOf("user_id" to userId, "course_id" to courseId, "lesson_id" to lessonId)
                )
            }
        }
    }

    suspend fun syncLessonProgress(
        userId: String?,
        courseId: String,
        lessonId: String,
        positionSeconds: Int,
        isCompleted: Boolean,
        watchedDeltaSeconds: Int = 0,
        explicitCompletionToggle: Boolean = false
    ) {
        courseDao.updateLessonProgressLocal(lessonId, positionSeconds, isCompleted)

        // Optimistically update today's Asia/Dhaka daily_study_logs entry for instant dashboard chart reflection
        val clampedDelta = watchedDeltaSeconds.coerceIn(0, 120)
        if (clampedDelta > 0 || (explicitCompletionToggle && isCompleted)) {
            val today = todayStudyDateString()
            val existing = dailyStudyLogDao.getByDate(today)
            val nextWatched = (existing?.watchedSeconds ?: 0) + clampedDelta
            val nextCompleted = (existing?.completedLessons ?: 0) +
                if (explicitCompletionToggle && isCompleted) 1 else 0
            dailyStudyLogDao.upsertLog(
                CachedDailyStudyLogEntity(
                    studyDate = today,
                    watchedSeconds = nextWatched,
                    completedLessons = nextCompleted,
                    updatedAt = Instant.now().toString()
                )
            )
        }

        val req = ProgressRequest(
            courseId = courseId,
            lessonId = lessonId,
            lastPositionSeconds = positionSeconds,
            isCompleted = isCompleted,
            watchedDeltaSeconds = clampedDelta,
            explicitCompletionToggle = explicitCompletionToggle
        )
        if (connectivity.isOnline.value) {
            val result = runCatching { api.syncLessonProgress(req) }
            if (result.isSuccess) {
                if (explicitCompletionToggle && !userId.isNullOrBlank()) {
                    syncScope.launch { runCatching { refreshDashboardData(userId) } }
                }
                return
            }
            val err = result.exceptionOrNull()
            val httpCode = (err as? HttpException)?.code()
            Log.w(
                "StudentRepository",
                "syncLessonProgress failed (lessonId=$lessonId, pos=$positionSeconds, delta=$clampedDelta, http=$httpCode, err=${err?.javaClass?.simpleName}); queuing offline retry"
            )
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
        }

    suspend fun refreshNotificationsOnly(userId: String) {
        if (userId.isBlank()) return
        runCatching {
            val notifications = supabase.postgrest["notifications"]
                .select {
                    filter { eq("user_id", userId) }
                    order("created_at", Order.DESCENDING)
                    limit(50)
                }.decodeList<NotificationDto>()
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
    }

    suspend fun markNotificationRead(id: String, userId: String? = null) {
        notificationDao.markReadLocal(id)
        runCatching {
            supabase.postgrest["notifications"].update({
                set("is_read", true)
            }) {
                filter {
                    eq("id", id)
                    if (!userId.isNullOrBlank()) {
                        eq("user_id", userId)
                    }
                }
            }
        }
    }

    suspend fun markAllNotificationsRead(userId: String): Result<Unit> {
        notificationDao.markAllReadLocal()
        CourseHubFirebaseMessagingService.clearAllNotifications(context)
        if (userId.isBlank()) return Result.success(Unit)
        return runCatching {
            supabase.postgrest["notifications"].update({
                set("is_read", true)
            }) {
                filter {
                    eq("user_id", userId)
                    eq("is_read", false)
                }
            }
            Unit
        }
    }

    /**
     * Cross-platform Notification Auto-Read when viewing a conversation in Chat/Inbox:
     * 1. Marks matching notifications read locally in Room DB.
     * 2. Clears Android status-bar push notifications for this conversation.
     * 3. Syncs is_read = true directly to Supabase notifications table (triggers realtime sync across Web & Android).
     */
    suspend fun markConversationNotificationsRead(
        userId: String,
        conversationId: String,
        isStudentSingleInbox: Boolean
    ) {
        if (userId.isBlank()) return
        notificationDao.markConversationNotificationsReadLocal(conversationId)
        if (isStudentSingleInbox) {
            notificationDao.markAllChatNotificationsReadLocal()
        }
        CourseHubFirebaseMessagingService.clearConversationNotifications(context, conversationId)
        if (isStudentSingleInbox) {
            CourseHubFirebaseMessagingService.clearConversationNotifications(context, null)
        }

        runCatching {
            val unread = supabase.postgrest["notifications"]
                .select {
                    filter {
                        eq("user_id", userId)
                        eq("is_read", false)
                    }
                }.decodeList<NotificationDto>()

            val matchingIds = unread.filter { n ->
                val link = n.linkUrl.orEmpty()
                val t = n.type.lowercase()
                link.contains(conversationId, ignoreCase = true) ||
                    (isStudentSingleInbox && (t.contains("message") || t.contains("reply") || t.contains("chat") || link.contains("/chat") || link.contains("/messages")))
            }.map { it.id }

            if (matchingIds.isNotEmpty()) {
                supabase.postgrest["notifications"].update({
                    set("is_read", true)
                }) {
                    filter { isIn("id", matchingIds) }
                }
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
