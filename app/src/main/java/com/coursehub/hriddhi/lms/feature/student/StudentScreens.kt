package com.coursehub.hriddhi.lms.feature.student

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.coursehub.hriddhi.lms.core.database.*
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.media.CourseVideoPlayer
import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import com.coursehub.hriddhi.lms.data.model.StudentNoteDto
import com.coursehub.hriddhi.lms.data.model.UserSessionState
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.DocumentRepository
import com.coursehub.hriddhi.lms.data.repository.PresenceRepository
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class StudentViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val studentRepository: StudentRepository,
    private val documentRepository: DocumentRepository,
    private val presenceRepository: PresenceRepository
) : ViewModel() {

    val session: StateFlow<UserSessionState?> = authRepository.sessionState
    val allCourses: StateFlow<List<CachedCourseEntity>> = studentRepository.observeAllCourses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val enrolledCourses: StateFlow<List<CachedCourseEntity>> = studentRepository.observeEnrolledCourses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val bookmarks: StateFlow<List<CachedBookmarkEntity>> = studentRepository.observeBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val announcements: StateFlow<List<CachedAnnouncementEntity>> = studentRepository.observeAnnouncements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val unreadNotifications: StateFlow<Int> = studentRepository.observeUnreadNotificationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val weeklyStudyLogs: StateFlow<List<CachedDailyStudyLogEntity>> = studentRepository.observeWeeklyStudyLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _lessonNotes = MutableStateFlow<List<StudentNoteDto>>(emptyList())
    val lessonNotes: StateFlow<List<StudentNoteDto>> = _lessonNotes.asStateFlow()

    init {
        refresh(showToast = false)
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun refresh(showToast: Boolean = true) {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            val res = studentRepository.refreshDashboardData(uid)
            documentRepository.refreshDocuments(userId = uid, isAdminOverride = session.value?.isAdmin)
            _isRefreshing.value = false
            if (showToast) {
                res.onSuccess { authRepository.emitToast("Synced latest courses & updates ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
    }

    fun setActiveCourseForSync(courseId: String?) {
        studentRepository.setActiveCourseForSync(courseId)
    }

    fun observeLessons(courseId: String): Flow<List<CachedLessonEntity>> =
        studentRepository.observeCourseLessons(courseId)

    fun observeCourseDocs(courseId: String): Flow<List<CachedDocumentEntity>> =
        documentRepository.observeCourseDocuments(courseId)

    fun isLessonBookmarked(lessonId: String): Flow<Boolean> =
        studentRepository.isLessonBookmarked(lessonId)

    fun toggleBookmark(courseId: String, courseTitle: String, lessonId: String, lessonTitle: String, current: Boolean) {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            studentRepository.toggleBookmark(uid, courseId, courseTitle, lessonId, lessonTitle, current)
            authRepository.emitToast(if (current) "Bookmark removed" else "Lesson bookmarked")
        }
    }

    fun refreshCurriculum(courseId: String, showToast: Boolean = false) {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            val res = studentRepository.refreshCourseCurriculum(uid, courseId)
            _isRefreshing.value = false
            if (showToast) {
                res.onSuccess { authRepository.emitToast("Curriculum updated ✓") }
                    .onFailure { authRepository.emitToast("Sync failed: ${it.message}", isError = true) }
            }
        }
    }

    fun syncProgress(
        courseId: String,
        lessonId: String,
        position: Int,
        completed: Boolean,
        watchedDeltaSeconds: Int = 0,
        explicitCompletionToggle: Boolean = false
    ) {
        val uid = session.value?.userId
        viewModelScope.launch {
            studentRepository.syncLessonProgress(
                userId = uid,
                courseId = courseId,
                lessonId = lessonId,
                positionSeconds = position,
                isCompleted = completed,
                watchedDeltaSeconds = watchedDeltaSeconds,
                explicitCompletionToggle = explicitCompletionToggle
            )
        }
    }

    fun reportWatchingState(
        courseId: String,
        courseTitle: String,
        chapterTitle: String,
        lessonId: String,
        lessonTitle: String,
        isPlaying: Boolean
    ) {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            presenceRepository.updateWatchingClass(
                userId = uid,
                courseId = courseId,
                courseTitle = courseTitle,
                chapterTitle = chapterTitle,
                lessonId = lessonId,
                lessonTitle = lessonTitle,
                isPlaying = isPlaying
            )
        }
    }

    fun clearWatchingState() {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            presenceRepository.clearWatchingClass(uid)
        }
    }

    fun loadNotes(lessonId: String) {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            _lessonNotes.value = studentRepository.loadLessonNotes(uid, lessonId)
        }
    }

    fun saveNote(courseId: String, lessonId: String, content: String, timestampSeconds: Int) {
        if (content.isBlank()) return
        viewModelScope.launch {
            studentRepository.saveNote(courseId, lessonId, content, timestampSeconds)
            authRepository.emitToast("Note saved at ${YouTubeUtils.formatDuration(timestampSeconds)}")
            loadNotes(lessonId)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDashboardScreen(
    onOpenCourse: (String, String?) -> Unit,
    onOpenMarketplace: () -> Unit,
    onOpenMyCourses: () -> Unit,
    onOpenNotifications: () -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsState()
    val enrolled by viewModel.enrolledCourses.collectAsState()
    val unreadNotifs by viewModel.unreadNotifications.collectAsState()
    val weeklyStudyLogs by viewModel.weeklyStudyLogs.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    val privacyBlur = LocalPrivacyBlur.current
    val triggerHaptic = rememberSafeHaptic()
    val profile = session?.profile

    val fullName = profile?.fullName?.trim().orEmpty()
    val firstName = remember(fullName, profile?.email) {
        when {
            fullName.isNotBlank() -> fullName.substringBefore(" ")
            !profile?.email.isNullOrBlank() -> profile!!.email.substringBefore("@")
            else -> "Learner"
        }
    }

    val dhakaZone = remember { ZoneId.of("Asia/Dhaka") }
    val todayDate = remember { LocalDate.now(dhakaZone) }
    val headerDateLabel = remember(todayDate) {
        val dow = todayDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        val mon = todayDate.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        "$dow, ${todayDate.dayOfMonth} $mon"
    }

    val last7Dates = remember(todayDate) { (6L downTo 0L).map { todayDate.minusDays(it) } }
    val dayNames = remember(last7Dates) {
        last7Dates.map { it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(3) }
    }
    val logMap = remember(weeklyStudyLogs) { weeklyStudyLogs.associateBy { it.studyDate } }
    val weeklyTotalSeconds = remember(logMap, last7Dates) {
        last7Dates.sumOf { d -> logMap[d.format(DateTimeFormatter.ISO_LOCAL_DATE)]?.watchedSeconds ?: 0 }
    }
    val barValues = remember(logMap, last7Dates) {
        last7Dates.map { d ->
            val log = logMap[d.format(DateTimeFormatter.ISO_LOCAL_DATE)]
            val sec = log?.watchedSeconds ?: 0
            val comp = log?.completedLessons ?: 0
            when {
                sec > 0 -> (sec / 60f).coerceAtLeast(1f)
                comp > 0 -> comp * 5f
                else -> 0f
            }
        }
    }
    var selectedBarIdx by remember { mutableIntStateOf(-1) }

    val avgProgress = if (enrolled.isEmpty()) 0 else enrolled.map { it.progressPercent }.average().toInt()
    val totalCompletedLessons = enrolled.sumOf { it.completedLessons }

    val resumeCourse = remember(enrolled) {
        enrolled.firstOrNull { !it.lastLessonId.isNullOrBlank() && it.progressPercent < 100.0 }
            ?: enrolled.firstOrNull { it.progressPercent < 100.0 }
            ?: enrolled.firstOrNull()
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh(showToast = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. HEADER: Rounded-square avatar, date + "Hi, {name}", ONE round glass notification button
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        SageInitialsAvatar(
                            initials = fullName.ifBlank { profile?.email ?: "CH" },
                            size = 52.dp,
                            cornerRadius = 15.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = headerDateLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = glass.textSecondary
                            )
                            Text(
                                text = "Hi, $firstName",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    SageRoundIconButton(
                        icon = LucideIcons.Bell,
                        contentDescription = "Notifications",
                        onClick = onOpenNotifications,
                        size = 48.dp,
                        iconSize = 21.dp,
                        badgeCount = unreadNotifs
                    )
                }
            }

            // 2. LARGE SOFT-SAGE CONTINUE LEARNING CARD (#B7CEC2)
            item {
                val heroLessonTitle = resumeCourse?.nextLessonTitle?.takeIf { it.isNotBlank() }
                    ?: resumeCourse?.title
                    ?: "Start your first course"
                val heroCourseSubtitle = resumeCourse?.title?.takeIf { it != heroLessonTitle }
                    ?: resumeCourse?.instructorName
                    ?: "Browse available courses"

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(CourseHubPalette.SageSoft)
                        .clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            if (resumeCourse != null) {
                                onOpenCourse(resumeCourse.id, resumeCourse.lastLessonId)
                            } else {
                                onOpenMarketplace()
                            }
                        }
                ) {
                    // Faint decorative ring at top-right (matches 70818.png)
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = Color(0x2EEEF5F0),
                            radius = size.width * 0.30f,
                            center = Offset(size.width * 0.88f, size.height * 0.24f),
                            style = Stroke(width = 30.dp.toPx())
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 22.dp)
                    ) {
                        Text(
                            text = "Continue learning",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = CourseHubPalette.SageSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = heroLessonTitle,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CourseHubPalette.SageBg,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = heroCourseSubtitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = CourseHubPalette.SageSurface.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 50.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(CourseHubPalette.SageText)
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    if (resumeCourse != null) {
                                        onOpenCourse(resumeCourse.id, resumeCourse.lastLessonId)
                                    } else {
                                        onOpenMarketplace()
                                    }
                                }
                                .padding(start = 8.dp, end = 22.dp, top = 7.dp, bottom = 7.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(CourseHubPalette.SageBg)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.PlayFilled,
                                    contentDescription = null,
                                    tint = CourseHubPalette.SageText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = if (resumeCourse != null) "Resume" else "Explore",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CourseHubPalette.SageBg
                            )
                        }
                    }
                }
            }

            // 3. TWO EQUAL TILES SIDE BY SIDE: "This week" + "Progress"
            item {
                val maxBar = (barValues.maxOrNull() ?: 1f).coerceAtLeast(1f)
                val selectedDayHeader = if (selectedBarIdx in 0..6) {
                    val d = last7Dates[selectedBarIdx]
                    val sec = logMap[d.format(DateTimeFormatter.ISO_LOCAL_DATE)]?.watchedSeconds ?: 0
                    "${dayNames[selectedBarIdx]} · ${if (privacyBlur) "•••" else formatCompactStudyTime(sec)}"
                } else {
                    "This week"
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().height(176.dp)
                ) {
                    // Left tile: This week + tappable 7-day bars
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(24.dp))
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = selectedDayHeader,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (privacyBlur) "•••" else formatCompactStudyTime(weeklyTotalSeconds),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = glass.textPrimary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.fillMaxWidth().height(64.dp)
                        ) {
                            barValues.forEachIndexed { idx, value ->
                                val hasData = value > 0f
                                val barHeight = if (!hasData) 6.dp else (14f + 46f * (value / maxBar).coerceIn(0f, 1f)).dp
                                val isPicked = idx == selectedBarIdx
                                Box(
                                    contentAlignment = Alignment.BottomCenter,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            selectedBarIdx = if (selectedBarIdx == idx) -1 else idx
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                when {
                                                    isPicked -> CourseHubPalette.SageSoft
                                                    hasData -> glass.textPrimary
                                                    else -> CourseHubPalette.SageSecondary.copy(alpha = 0.55f)
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }

                    // Right tile: Progress + lessons done
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(24.dp))
                            .clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenMyCourses()
                            }
                            .padding(18.dp)
                    ) {
                        Text(
                            text = "Progress",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = glass.textSecondary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (privacyBlur) "••%" else "$avgProgress%",
                                fontSize = 38.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = if (privacyBlur) "•• lessons done" else "$totalCompletedLessons lessons done",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = glass.textSecondary
                            )
                        }
                    }
                }
            }

            // 4. "My courses" HEADER WITH ACTIVE COUNT ON RIGHT
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(
                        text = "My courses",
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "${enrolled.size} active",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = glass.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenMyCourses()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            // 5. COURSE ROWS (book icon in rounded square, course name, next lesson)
            if (enrolled.isEmpty()) {
                item {
                    SageGroupedCard(cornerRadius = 22.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    onOpenMarketplace()
                                }
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (glass.isDark) Color(0x1FEEF5F0) else glass.glassBorder.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Compass,
                                    contentDescription = null,
                                    tint = glass.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Explore courses",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary
                                )
                                Text(
                                    text = "Tap to browse the marketplace",
                                    fontSize = 13.sp,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                items(enrolled, key = { "home_course_${it.id}" }) { course ->
                    val nextLabel = course.nextLessonTitle?.takeIf { it.isNotBlank() }
                        ?: if (course.totalLessons > 0) "${course.completedLessons} of ${course.totalLessons} lessons done"
                        else course.durationLabel

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(22.dp))
                            .clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenCourse(course.id, null)
                            }
                            .padding(horizontal = 16.dp, vertical = 15.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (glass.isDark) Color(0x1FEEF5F0) else glass.glassBorder.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                imageVector = LucideIcons.BookOpen,
                                contentDescription = null,
                                tint = glass.textPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = course.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = nextLabel,
                                fontSize = 13.sp,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyCoursesScreen(
    onOpenCourse: (String, String?) -> Unit,
    onBack: () -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val allCourses by viewModel.allCourses.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    val active = remember(allCourses) { allCourses.filter { it.isEnrolled && it.progressPercent < 100.0 } }
    val completed = remember(allCourses) { allCourses.filter { it.isEnrolled && it.progressPercent >= 100.0 } }
    val freeAvailable = remember(allCourses) {
        allCourses.filter { !it.isEnrolled && it.isFree && it.publicationStatus == "published" }
    }
    val pending = remember(allCourses) { allCourses.filter { it.enrollmentStatus == "pending" } }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh(showToast = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item { SageSubScreenHeader(title = "My Courses", onBack = onBack) }

            // Slim Active / Done / Pending summary row
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        "Active" to (active.size + freeAvailable.size),
                        "Done" to completed.size,
                        "Pending" to pending.size
                    ).forEach { (label, count) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                                .border(1.dp, glass.glassBorder, RoundedCornerShape(18.dp))
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = glass.textPrimary
                            )
                            Text(text = label, fontSize = 12.sp, color = glass.textSecondary)
                        }
                    }
                }
            }

            if (freeAvailable.isNotEmpty()) {
                item { SageSectionLabel("Free Courses (${freeAvailable.size})") }
                items(freeAvailable, key = { "free_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
            }
            item { SageSectionLabel("Active Courses (${active.size})") }
            if (active.isEmpty()) {
                item {
                    SageGroupedCard {
                        Text("No active courses in this category.", color = glass.textSecondary, modifier = Modifier.padding(16.dp))
                    }
                }
            } else {
                items(active, key = { "active_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
            }

            item { SageSectionLabel("Completed Courses (${completed.size})") }
            if (completed.isEmpty()) {
                item {
                    SageGroupedCard {
                        Text("No completed courses yet.", color = glass.textSecondary, modifier = Modifier.padding(16.dp))
                    }
                }
            } else {
                items(completed, key = { "completed_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
            }

            if (pending.isNotEmpty()) {
                item { SageSectionLabel("Pending Enrollments (${pending.size})") }
                items(pending, key = { "pending_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
            }
        }
    }
}

/**
 * Course Marketplace — matches 70814.png (+ Bookmarks filter for Option A!)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    onOpenCourseDetail: (String) -> Unit,
    onOpenBookmarkedLesson: (String, String) -> Unit = { cid, _ -> onOpenCourseDetail(cid) },
    viewModel: StudentViewModel = hiltViewModel()
) {
    val courses by viewModel.allCourses.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    var selectedFilter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Free", "Enrolled", "Featured", "Bookmarks", "Beginner", "Intermediate", "Advanced")

    val filtered = remember(courses, query, selectedFilter) {
        courses.filter { c ->
            val isVisible = c.publicationStatus == "published" || c.isEnrolled
            val matchesQuery = query.isBlank() ||
                c.title.contains(query, ignoreCase = true) ||
                c.instructorName.contains(query, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "Free" -> c.isFree
                "Enrolled" -> c.isEnrolled || (c.isFree && c.publicationStatus == "published")
                "Featured" -> c.isFeatured
                "Beginner" -> c.level.equals("beginner", ignoreCase = true)
                "Intermediate" -> c.level.equals("intermediate", ignoreCase = true)
                "Advanced" -> c.level.equals("advanced", ignoreCase = true)
                else -> true
            }
            isVisible && matchesQuery && matchesFilter
        }
    }

    val filteredBookmarks = remember(bookmarks, query) {
        if (query.isBlank()) bookmarks
        else bookmarks.filter {
            it.lessonTitle.contains(query, ignoreCase = true) ||
                it.courseTitle.contains(query, ignoreCase = true)
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh(showToast = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Course Marketplace",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "Unlock courses by contacting our enrollment desk.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = { Text("Search courses or instructors", color = glass.textSecondary) },
                    leadingIcon = {
                        Icon(
                            imageVector = LucideIcons.Search,
                            contentDescription = null,
                            tint = glass.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = glass.textPrimary,
                        unfocusedTextColor = glass.textPrimary,
                        cursorColor = glass.accentPrimary,
                        focusedContainerColor = if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface,
                        unfocusedContainerColor = if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface,
                        focusedBorderColor = CourseHubPalette.SageSoft.copy(alpha = 0.65f),
                        unfocusedBorderColor = glass.glassBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filters) { f ->
                        val isSelected = selectedFilter == f
                        val label = if (f == "Bookmarks" && bookmarks.isNotEmpty()) "Bookmarks (${bookmarks.size})" else f
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isSelected) CourseHubPalette.SageSoft
                                    else if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) Color.Transparent else glass.glassBorder,
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    selectedFilter = f
                                }
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) CourseHubPalette.SageBg else glass.textPrimary
                            )
                        }
                    }
                }
            }

            if (selectedFilter == "Bookmarks") {
                if (filteredBookmarks.isEmpty()) {
                    item {
                        SageGroupedCard {
                            Text(
                                text = "No bookmarked lessons yet. Bookmark any lecture inside a course to save it here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(filteredBookmarks, key = { "bm_${it.lessonId}" }) { bm ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
                                .border(1.dp, glass.glassBorder, RoundedCornerShape(22.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    onOpenBookmarkedLesson(bm.courseId, bm.lessonId)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (glass.isDark) Color(0x1FEEF5F0) else glass.glassBorder.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Bookmark,
                                    contentDescription = null,
                                    tint = CourseHubPalette.SageSoft,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(bm.lessonTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = glass.textPrimary)
                                Text(bm.courseTitle, fontSize = 13.sp, color = glass.textSecondary)
                            }
                            Icon(LucideIcons.ChevronRight, contentDescription = null, tint = glass.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
                items(filtered, key = { "market_${it.id}" }) { course ->
                    CourseGlassItem(course = course, onClick = { onOpenCourseDetail(course.id) })
                }
            }
        }
    }
}

@Composable
fun CourseGlassItem(
    course: CachedCourseEntity,
    onClick: () -> Unit
) {
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
            .border(1.dp, glass.glassBorder, RoundedCornerShape(24.dp))
            .clickable {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(18.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val statusLabel = when {
                course.isFree -> "FREE"
                course.isEnrolled -> "UNLOCKED"
                else -> {
                    val displayPrice = course.discountedPrice ?: course.price
                    if (displayPrice <= 0) "FREE" else "${course.currency} ${displayPrice.toInt()}"
                }
            }
            listOf(statusLabel, course.level.uppercase()).forEach { tag ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (glass.isDark) Color(0x28B7CEC2) else glass.glassBorder.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = tag,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        color = glass.textPrimary
                    )
                }
            }
        }
        Text(
            text = course.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = course.instructorName,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
            Text(
                text = "${course.durationLabel} · ${course.language}",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
        }
        if (!course.thumbnailUrl.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            AsyncImage(
                model = course.thumbnailUrl,
                contentDescription = course.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
        }
        if (course.isEnrolled && course.progressPercent > 0.0) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Progress", fontSize = 12.sp, color = glass.textSecondary)
                    Text("${course.progressPercent.toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CourseHubPalette.SageSoft)
                }
                LinearProgressIndicator(
                    progress = { (course.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = CourseHubPalette.SageSoft,
                    trackColor = glass.glassBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
        }
    }
}

private data class StudentChapterFolder(
    val moduleId: String,
    val moduleTitle: String,
    val subjectId: String?,
    val subjectTitle: String?,
    val sortOrder: Int,
    val lessons: List<CachedLessonEntity>,
    val docs: List<CachedDocumentEntity>
)

private data class StudentSubjectGroup(
    val subjectId: String,
    val subjectTitle: String,
    val sortOrder: Int,
    val chapters: List<StudentChapterFolder>,
    val totalLectures: Int
)

/**
 * Student Classroom with Pure Read-Only Step-by-Step Drill-Down View:
 * - Multi-Subject courses (e.g. FRB): Course -> Subjects -> Chapters -> Line-by-line Lectures
 * - Single-Subject courses (e.g. HSC Physics): Course -> Chapters -> Line-by-line Lectures
 * - Lecture-attached Google Drive Slide Links & Direct PDFs under the Video Player and in Lecture Rows.
 * STRICT RULE: Pure read-only student view with zero admin mutation controls.
 */
@Composable
fun CourseDetailAndClassroomScreen(
    courseId: String,
    initialLessonId: String? = null,
    onBack: () -> Unit,
    onOpenDirectChat: () -> Unit,
    onOpenDocument: (String) -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val glass = LocalGlassColors.current
    val session by viewModel.session.collectAsState()
    val triggerHaptic = rememberSafeHaptic()

    val courses by viewModel.allCourses.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val course = remember(courses, courseId) { courses.firstOrNull { it.id == courseId } }
    val lessons by viewModel.observeLessons(courseId).collectAsState(initial = emptyList())
    val docs by viewModel.observeCourseDocs(courseId).collectAsState(initial = emptyList())
    val notes by viewModel.lessonNotes.collectAsState()

    // Step-by-Step Navigation: only open a video immediately if explicitly requested via initialLessonId
    var selectedLessonId by remember(courseId, initialLessonId) {
        mutableStateOf(initialLessonId?.takeIf { it.isNotBlank() })
    }
    var selectedSubjectId by remember(courseId) { mutableStateOf<String?>(null) }
    var selectedChapterId by remember(courseId) { mutableStateOf<String?>(null) }
    var didAutoLocateInitial by remember(courseId, initialLessonId) { mutableStateOf(false) }

    var noteInput by remember { mutableStateOf("") }
    var currentPosSeconds by remember { mutableIntStateOf(0) }
    var lastSyncedPosSeconds by remember(selectedLessonId) { mutableIntStateOf(-1) }
    var focusMode by remember { mutableStateOf(false) }
    var isVideoFullscreen by remember { mutableStateOf(false) }
    var showCertificateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(courseId) {
        viewModel.refreshCurriculum(courseId, showToast = false)
    }

    // Track active course for realtime sync & clear watching presence when leaving classroom screen
    DisposableEffect(courseId) {
        viewModel.setActiveCourseForSync(courseId)
        onDispose {
            viewModel.setActiveCourseForSync(null)
            viewModel.clearWatchingState()
        }
    }

    LaunchedEffect(lessons, initialLessonId) {
        // Clear stale selection if the currently selected lesson was removed
        if (selectedLessonId != null && lessons.isNotEmpty() && lessons.none { it.id == selectedLessonId }) {
            selectedLessonId = null
        }
        // Only auto-open & locate a lecture when explicitly opened via initialLessonId (e.g. Bookmark)
        if (!didAutoLocateInitial && !initialLessonId.isNullOrBlank() && lessons.isNotEmpty()) {
            lessons.firstOrNull { it.id == initialLessonId }?.let { target ->
                selectedLessonId = target.id
                selectedSubjectId = target.subjectId
                selectedChapterId = target.moduleId
                didAutoLocateInitial = true
            }
        }
    }

    val activeLesson = remember(lessons, selectedLessonId) {
        lessons.firstOrNull { it.id == selectedLessonId }
    }

    LaunchedEffect(activeLesson?.id) {
        activeLesson?.let {
            currentPosSeconds = it.lastPositionSeconds
            viewModel.loadNotes(it.id)
        }
    }

    // Build Chapters and Subjects hierarchy from cached lessons & docs
    val chapterFolders = remember(lessons, docs) {
        val grouped = lessons.groupBy { it.moduleId }
        val folders = grouped.entries.map { (modId, modLessons) ->
            val first = modLessons.first()
            val title = first.moduleTitle.ifBlank { "General / All Classes" }
            val matchedDocs = docs.filter { it.category.equals(title, ignoreCase = true) }
            StudentChapterFolder(
                moduleId = modId,
                moduleTitle = title,
                subjectId = first.subjectId,
                subjectTitle = first.subjectTitle,
                sortOrder = first.moduleSortOrder,
                lessons = modLessons.sortedBy { it.sortOrder },
                docs = matchedDocs
            )
        }.sortedBy { it.sortOrder }

        val matchedDocIds = folders.flatMap { f -> f.docs.map { it.id } }.toSet()
        val unmatchedDocs = docs.filterNot { it.id in matchedDocIds }
        if (unmatchedDocs.isNotEmpty()) {
            if (folders.isNotEmpty()) {
                val first = folders.first()
                listOf(first.copy(docs = first.docs + unmatchedDocs)) + folders.drop(1)
            } else {
                listOf(
                    StudentChapterFolder(
                        moduleId = "general_docs",
                        moduleTitle = "Course Study Materials",
                        subjectId = null,
                        subjectTitle = null,
                        sortOrder = 0,
                        lessons = emptyList(),
                        docs = unmatchedDocs
                    )
                )
            }
        } else {
            folders
        }
    }

    val subjectGroups = remember(chapterFolders) {
        val withSubject = chapterFolders.filter { !it.subjectId.isNullOrBlank() }
        withSubject.groupBy { it.subjectId!! }.map { (sid, chaps) ->
            val firstLesson = chaps.firstOrNull()?.lessons?.firstOrNull()
            StudentSubjectGroup(
                subjectId = sid,
                subjectTitle = chaps.firstOrNull()?.subjectTitle?.ifBlank { "Subject" } ?: "Subject",
                sortOrder = firstLesson?.subjectSortOrder ?: 0,
                chapters = chaps.sortedBy { it.sortOrder },
                totalLectures = chaps.sumOf { it.lessons.size }
            )
        }.sortedBy { it.sortOrder }
    }

    val isMultiSubject = remember(course?.structureType, subjectGroups.size) {
        course?.structureType == "multi_subject" && subjectGroups.isNotEmpty() || subjectGroups.isNotEmpty()
    }

    val activeSubjectGroup = remember(subjectGroups, selectedSubjectId) {
        subjectGroups.firstOrNull { it.subjectId == selectedSubjectId }
    }
    val activeChapterFolder = remember(chapterFolders, selectedChapterId) {
        chapterFolders.firstOrNull { it.moduleId == selectedChapterId }
    }

    fun stepBackOrExit() {
        when {
            isVideoFullscreen -> isVideoFullscreen = false
            selectedLessonId != null -> {
                selectedLessonId = null
                focusMode = false
                viewModel.clearWatchingState()
            }
            selectedChapterId != null -> selectedChapterId = null
            selectedSubjectId != null -> selectedSubjectId = null
            else -> onBack()
        }
    }

    BackHandler(
        enabled = isVideoFullscreen || selectedLessonId != null || selectedChapterId != null || selectedSubjectId != null
    ) {
        stepBackOrExit()
    }

    val hasAccess = course?.isEnrolled == true ||
        (course?.isFree == true && course.publicationStatus == "published") ||
        session?.isAdmin == true
    val resumeCandidate = remember(lessons, course?.lastLessonId, hasAccess) {
        val last = course?.lastLessonId?.let { id -> lessons.firstOrNull { it.id == id } }
            ?: lessons.firstOrNull { it.lastPositionSeconds > 0 && !it.isCompleted }
        last?.takeIf { (hasAccess || it.isPreview) && !it.isLocked }
    }
    val activeIndex = lessons.indexOfFirst { it.id == activeLesson?.id }
    val completedLessonsCount = remember(lessons) { lessons.count { it.isCompleted } }
    val isBookmarked by (activeLesson?.id?.let { viewModel.isLessonBookmarked(it) } ?: flowOf(false))
        .collectAsState(initial = false)

    val descriptionFallbackYtId = remember(course?.description, lessons.size) {
        if (lessons.isEmpty()) YouTubeUtils.extractVideoId(course?.description) else null
    }

    val canPlayActiveLesson = activeLesson != null && (hasAccess || activeLesson.isPreview) && !activeLesson.isLocked
    val canPlayFallback = !canPlayActiveLesson && hasAccess && descriptionFallbackYtId != null

    fun openExternalSlideUrl(url: String) {
        val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isVideoFullscreen) Modifier.background(Color.Black) else Modifier.imePadding())
    ) {
        if (!isVideoFullscreen) {
            val subtitlePath = buildList {
                if (isMultiSubject) add("${subjectGroups.size} Subjects")
                add("${chapterFolders.size} Chapters")
                add("${lessons.size} Lectures")
            }.joinToString(" • ")

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
            ) {
                IconButton(onClick = { stepBackOrExit() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course?.title ?: "Course Classroom",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (chapterFolders.isNotEmpty() || lessons.isNotEmpty()) {
                        Text(
                            text = subtitlePath,
                            fontSize = 11.5.sp,
                            color = glass.textSecondary
                        )
                    }
                }
                AnimatedRefreshButton(
                    isRefreshing = refreshing,
                    onClick = { viewModel.refreshCurriculum(courseId, showToast = true) }
                )
                if (course?.isEnrolled == true && course.progressPercent >= 100.0 && session?.settings?.featureToggles?.certificates == true) {
                    GlassBadge(
                        text = "Certificate",
                        color = CourseHubPalette.AuroraAmber,
                        modifier = Modifier.clickable { showCertificateDialog = true }
                    )
                }
            }
        }

        // Stable Video Player Slot outside LazyColumn: toggles edge-to-edge fullscreen without reloading video!
        if (canPlayActiveLesson && activeLesson != null) {
            val ytId = YouTubeUtils.extractVideoId(activeLesson.youtubeVideoId)
                ?: YouTubeUtils.extractVideoId(activeLesson.youtubeUrl)
            val directUrl = activeLesson.youtubeUrl?.takeIf { ytId == null && it.startsWith("https://") }
            Box(
                modifier = if (isVideoFullscreen) {
                    Modifier.fillMaxSize().background(Color.Black)
                } else {
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                }
            ) {
                CourseVideoPlayer(
                    youtubeVideoId = ytId,
                    directStreamUrl = directUrl,
                    startPositionSeconds = activeLesson.lastPositionSeconds,
                    watermarkName = session?.profile?.fullName.orEmpty(),
                    watermarkEmail = session?.profile?.email.orEmpty(),
                    watermarkUserId = session?.userId.orEmpty(),
                    showWatermark = session?.settings?.featureToggles?.dynamicWatermark != false,
                    hasPrevious = activeIndex > 0,
                    hasNext = activeIndex in 0 until lessons.lastIndex,
                    onPrevious = {
                        if (activeIndex > 0) selectedLessonId = lessons[activeIndex - 1].id
                    },
                    onNext = {
                        if (activeIndex in 0 until lessons.lastIndex) {
                            val next = lessons[activeIndex + 1]
                            if ((hasAccess || next.isPreview) && !next.isLocked) selectedLessonId = next.id
                        }
                    },
                    focusMode = focusMode,
                    onToggleFocusMode = { focusMode = !focusMode },
                    isFullscreen = isVideoFullscreen,
                    onToggleFullscreen = { isVideoFullscreen = !isVideoFullscreen },
                    onPositionChanged = { sec ->
                        val prev = if (lastSyncedPosSeconds >= 0) lastSyncedPosSeconds else activeLesson.lastPositionSeconds
                        val delta = (sec - prev).let { diff -> if (diff in 1..45) diff else 0 }
                        lastSyncedPosSeconds = sec
                        currentPosSeconds = sec
                        if (hasAccess) {
                            viewModel.syncProgress(
                                courseId = courseId,
                                lessonId = activeLesson.id,
                                position = sec,
                                completed = activeLesson.isCompleted,
                                watchedDeltaSeconds = delta,
                                explicitCompletionToggle = false
                            )
                        }
                    },
                    onLessonCompleted = {
                        if (hasAccess) {
                            viewModel.syncProgress(
                                courseId = courseId,
                                lessonId = activeLesson.id,
                                position = currentPosSeconds,
                                completed = true,
                                watchedDeltaSeconds = 0,
                                explicitCompletionToggle = true
                            )
                        }
                    },
                    onPlayingStateChanged = { playing ->
                        viewModel.reportWatchingState(
                            courseId = courseId,
                            courseTitle = course?.title ?: "Course",
                            chapterTitle = activeLesson.moduleTitle,
                            lessonId = activeLesson.id,
                            lessonTitle = activeLesson.title,
                            isPlaying = playing
                        )
                    },
                    modifier = if (isVideoFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                )
            }
        } else if (canPlayFallback && descriptionFallbackYtId != null) {
            Box(
                modifier = if (isVideoFullscreen) {
                    Modifier.fillMaxSize().background(Color.Black)
                } else {
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                }
            ) {
                CourseVideoPlayer(
                    youtubeVideoId = descriptionFallbackYtId,
                    directStreamUrl = null,
                    startPositionSeconds = 0,
                    watermarkName = session?.profile?.fullName.orEmpty(),
                    watermarkEmail = session?.profile?.email.orEmpty(),
                    watermarkUserId = session?.userId.orEmpty(),
                    showWatermark = session?.settings?.featureToggles?.dynamicWatermark != false,
                    isFullscreen = isVideoFullscreen,
                    onToggleFullscreen = { isVideoFullscreen = !isVideoFullscreen },
                    onPositionChanged = {},
                    onLessonCompleted = {},
                    onPlayingStateChanged = { playing ->
                        viewModel.reportWatchingState(
                            courseId = courseId,
                            courseTitle = course?.title ?: "Course",
                            chapterTitle = "Overview",
                            lessonId = courseId,
                            lessonTitle = course?.title ?: "Course Video",
                            isPlaying = playing
                        )
                    },
                    modifier = if (isVideoFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                )
            }
        }

        if (!isVideoFullscreen) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // Active Lecture Meta Card + Lecture Slide / PDF Button
                if (canPlayActiveLesson && activeLesson != null) {
                    item(key = "lesson_meta_${activeLesson.id}") {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            activeLesson.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = glass.textPrimary
                                        )
                                        val lessonPath = listOfNotNull(activeLesson.subjectTitle, activeLesson.moduleTitle)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" › ")
                                        if (lessonPath.isNotBlank()) {
                                            Text(lessonPath, fontSize = 11.5.sp, color = glass.accentPrimary)
                                        }
                                    }
                                    if (session?.settings?.featureToggles?.lessonBookmarks != false) {
                                        IconButton(
                                            onClick = {
                                                viewModel.toggleBookmark(
                                                    courseId = courseId,
                                                    courseTitle = course?.title ?: "Course",
                                                    lessonId = activeLesson.id,
                                                    lessonTitle = activeLesson.title,
                                                    current = isBookmarked
                                                )
                                            }
                                        ) {
                                            Icon(
                                                if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                contentDescription = "Bookmark",
                                                tint = if (isBookmarked) CourseHubPalette.AuroraAmber else glass.textSecondary
                                            )
                                        }
                                    }
                                }
                                activeLesson.description?.takeIf { it.isNotBlank() }?.let { rawDesc ->
                                    LinkifiedDescriptionText(
                                        text = rawDesc,
                                        textColor = glass.textSecondary,
                                        linkColor = glass.accentPrimary,
                                        onOpenUrl = { url -> openExternalSlideUrl(url) }
                                    )
                                }

                                // Lecture-attached Slide (Google Drive Link or Direct PDF)
                                if (hasAccess && (!activeLesson.slideUrl.isNullOrBlank() || !activeLesson.documentId.isNullOrBlank())) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        activeLesson.slideUrl?.takeIf { it.isNotBlank() }?.let { driveUrl ->
                                            OutlinedButton(
                                                onClick = {
                                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                                    openExternalSlideUrl(driveUrl)
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.Link, contentDescription = null, tint = glass.accentPrimary, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = activeLesson.slideTitle?.ifBlank { null } ?: "Open Lecture Slide",
                                                    color = glass.accentPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        activeLesson.documentId?.takeIf { it.isNotBlank() }?.let { docId ->
                                            OutlinedButton(
                                                onClick = {
                                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                                    onOpenDocument(docId)
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = CourseHubPalette.AuroraMint, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = activeLesson.slideTitle?.ifBlank { null } ?: "View Lecture PDF",
                                                    color = CourseHubPalette.AuroraMint,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                if (hasAccess) {
                                    PearlPrimaryButton(
                                        text = if (activeLesson.isCompleted) "Completed ✓ (Tap to Unmark)" else "Mark Lesson Complete",
                                        onClick = {
                                            viewModel.syncProgress(
                                                courseId = courseId,
                                                lessonId = activeLesson.id,
                                                position = currentPosSeconds,
                                                completed = !activeLesson.isCompleted,
                                                watchedDeltaSeconds = 0,
                                                explicitCompletionToggle = true
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                } else if (!hasAccess) {
                    item(key = "enroll_card_$courseId") {
                        val contactEmail = session?.settings?.contactEmail ?: "accccssss09@gmail.com"
                        val instructions = session?.settings?.enrollInstructions?.ifBlank {
                            "Contact $contactEmail or message our admin directly in-app to verify and unlock this course."
                        } ?: "Contact $contactEmail to enroll."

                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GlassBadge("Manual Enrollment • Instant Unlock", CourseHubPalette.AuroraAmber)
                                Text(course?.title ?: "Course", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                                Text(instructions, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                PearlPrimaryButton(
                                    text = "Direct Chat Admin to Enroll",
                                    icon = Icons.Rounded.Chat,
                                    onClick = onOpenDirectChat,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = {
                                        val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$contactEmail")).apply {
                                            putExtra(Intent.EXTRA_SUBJECT, "Course Enrollment Request: ${course?.title}")
                                        }
                                        runCatching { context.startActivity(mail) }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Email $contactEmail", color = glass.accentPrimary)
                                }
                            }
                        }
                    }
                }

                if (!focusMode && activeLesson == null && resumeCandidate != null) {
                    item(key = "resume_last_lecture") {
                        LiquidGlassCard(
                            onClick = {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                selectedSubjectId = resumeCandidate.subjectId
                                selectedChapterId = resumeCandidate.moduleId
                                selectedLessonId = resumeCandidate.id
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = "Resume",
                                    tint = glass.accentPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Resume Last Lecture",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.accentPrimary
                                    )
                                    Text(
                                        resumeCandidate.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = glass.textSecondary
                                )
                            }
                        }
                    }
                }

                if (!focusMode && activeLesson == null && !course?.description.isNullOrBlank()) {
                    item(key = "course_overview_desc") {
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "About This Course",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = glass.accentPrimary
                                )
                                LinkifiedDescriptionText(
                                    text = course?.description.orEmpty(),
                                    textColor = glass.textSecondary,
                                    linkColor = glass.accentPrimary,
                                    onOpenUrl = { url -> openExternalSlideUrl(url) }
                                )
                            }
                        }
                    }
                }

                if (!focusMode) {
                    // Breadcrumb + Progress Header
                    item(key = "curriculum_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val sectionHeading = when {
                                    activeChapterFolder != null -> activeChapterFolder.moduleTitle
                                    activeSubjectGroup != null -> "${activeSubjectGroup.subjectTitle} • Chapters"
                                    isMultiSubject -> "Subjects"
                                    else -> "Chapters"
                                }
                                Text(
                                    text = sectionHeading,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (lessons.isNotEmpty()) {
                                    GlassBadge("$completedLessonsCount / ${lessons.size} Done", glass.accentPrimary)
                                }
                            }

                            if (activeSubjectGroup != null || activeChapterFolder != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(glass.accentPrimary.copy(alpha = 0.14f))
                                        .border(1.dp, glass.accentPrimary.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                        .clickable {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            stepBackOrExit()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = glass.accentPrimary, modifier = Modifier.size(15.dp))
                                    val backLabel = when {
                                        activeChapterFolder != null && activeSubjectGroup != null ->
                                            "Back to ${activeSubjectGroup.subjectTitle} Chapters"
                                        activeChapterFolder != null -> "Back to All Chapters"
                                        else -> "Back to All Subjects"
                                    }
                                    Text(backLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = glass.accentPrimary)
                                }
                            }
                        }
                    }

                    when {
                        chapterFolders.isEmpty() -> {
                            item(key = "empty_lessons") {
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "No chapters or lectures published in this course yet.",
                                        color = glass.textSecondary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                        // =========================================================================
                        // STEP 3: INSIDE CHAPTER -> LINE-BY-LINE LECTURES + CHAPTER PDFs
                        // =========================================================================
                        activeChapterFolder != null -> {
                            items(activeChapterFolder.lessons.size, key = { idx -> "lec_${activeChapterFolder.lessons[idx].id}" }) { idx ->
                                val lesson = activeChapterFolder.lessons[idx]
                                val unlocked = (hasAccess || lesson.isPreview) && !lesson.isLocked
                                val isPlayingNow = activeLesson?.id == lesson.id && canPlayActiveLesson
                                val itemBg = if (isPlayingNow) {
                                    glass.accentPrimary.copy(alpha = 0.16f)
                                } else {
                                    glass.elevatedSurface.copy(alpha = 0.55f)
                                }
                                val itemBorder = if (isPlayingNow) {
                                    glass.accentPrimary.copy(alpha = 0.72f)
                                } else {
                                    glass.glassBorder
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(itemBg)
                                        
                                        .border(1.dp, itemBorder, RoundedCornerShape(18.dp))
                                        .clickable(enabled = unlocked) {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            selectedLessonId = lesson.id
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            !unlocked -> Icons.Rounded.Lock
                                            isPlayingNow -> Icons.Rounded.PlayCircle
                                            else -> Icons.Rounded.PlayArrow
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            !unlocked -> glass.textSecondary
                                            isPlayingNow -> glass.accentPrimary
                                            else -> glass.textPrimary
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${idx + 1}. ${lesson.title}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = glass.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val metaText = buildString {
                                            append("Video")
                                            if (lesson.durationSeconds > 0) {
                                                append(" • ${YouTubeUtils.formatDuration(lesson.durationSeconds)}")
                                            }
                                            if (!lesson.slideUrl.isNullOrBlank()) {
                                                append(" • Slide Link")
                                            }
                                            if (!lesson.documentId.isNullOrBlank()) {
                                                append(" • PDF")
                                            }
                                            if (lesson.isPreview && !hasAccess) {
                                                append(" • Free Preview")
                                            }
                                        }
                                        Text(
                                            text = metaText,
                                            fontSize = 11.5.sp,
                                            color = if (isPlayingNow) glass.accentPrimary else glass.textSecondary
                                        )
                                    }

                                    // Quick Slide / PDF Icon Button per Lecture
                                    val lecSlideUrl = lesson.slideUrl
                                    if (hasAccess && !lecSlideUrl.isNullOrBlank()) {
                                        IconButton(
                                            onClick = { openExternalSlideUrl(lecSlideUrl) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.Link, contentDescription = "Open Slide", tint = glass.accentPrimary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    val lecDocId = lesson.documentId
                                    if (hasAccess && !lecDocId.isNullOrBlank()) {
                                        IconButton(
                                            onClick = { onOpenDocument(lecDocId) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "View PDF", tint = CourseHubPalette.AuroraMint, modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    when {
                                        isPlayingNow -> GlassBadge("Playing", glass.accentPrimary)
                                        lesson.isCompleted -> Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Completed",
                                            tint = CourseHubPalette.AuroraLime,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        lesson.isPreview && !hasAccess -> GlassBadge("Preview", CourseHubPalette.AuroraLime)
                                    }
                                }
                            }

                            // Read-only Chapter PDFs inside this chapter
                            if (hasAccess && activeChapterFolder.docs.isNotEmpty()) {
                                item(key = "chap_docs_hdr") {
                                    Text(
                                        "Chapter PDFs & Notes",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textSecondary
                                    )
                                }
                                items(activeChapterFolder.docs, key = { "doc_${it.id}" }) { doc ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(glass.elevatedSurface.copy(alpha = 0.48f))
                                            
                                            .border(1.dp, glass.glassBorder, RoundedCornerShape(16.dp))
                                            .clickable {
                                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                                onOpenDocument(doc.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = glass.accentPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = doc.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = glass.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        GlassBadge("VIEW ONLY", CourseHubPalette.AuroraAmber)
                                        GlassBadge(doc.fileType.uppercase(), glass.accentPrimary)
                                    }
                                }
                            }
                        }

                        // =========================================================================
                        // STEP 1 (MULTI-SUBJECT): CLEAN SUBJECT CARDS
                        // =========================================================================
                        isMultiSubject && activeSubjectGroup == null -> {
                            items(subjectGroups, key = { "subj_${it.subjectId}" }) { subj ->
                                LiquidGlassCard(
                                    onClick = { selectedSubjectId = subj.subjectId },
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(16.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MenuBook,
                                            contentDescription = null,
                                            tint = glass.accentPrimary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = subj.subjectTitle,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = glass.textPrimary
                                            )
                                            Text(
                                                text = "${subj.chapters.size} ${if (subj.chapters.size == 1) "Chapter" else "Chapters"} • ${subj.totalLectures} ${if (subj.totalLectures == 1) "Lecture" else "Lectures"}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = glass.textSecondary
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = "Open Subject",
                                            tint = glass.textSecondary
                                        )
                                    }
                                }
                            }

                            // Also show any unassigned chapters if present
                            val unassigned = chapterFolders.filter { it.subjectId.isNullOrBlank() }
                            if (unassigned.isNotEmpty()) {
                                items(unassigned, key = { "unassigned_${it.moduleId}" }) { folder ->
                                    LiquidGlassCard(
                                        onClick = { selectedChapterId = folder.moduleId },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(15.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = glass.accentPrimary, modifier = Modifier.size(26.dp))
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(folder.moduleTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = glass.textPrimary)
                                                Text("${folder.lessons.size} Lectures • ${folder.docs.size} PDFs", fontSize = 12.sp, color = glass.textSecondary)
                                            }
                                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = glass.textSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        // =========================================================================
                        // STEP 2 (OR STEP 1 FOR SINGLE-SUBJECT): CLEAN CHAPTER CARDS
                        // =========================================================================
                        else -> {
                            val chaptersToShow = activeSubjectGroup?.chapters ?: chapterFolders
                            items(chaptersToShow, key = { "chap_${it.moduleId}" }) { folder ->
                                val completedInChap = folder.lessons.count { it.isCompleted }
                                LiquidGlassCard(
                                    onClick = { selectedChapterId = folder.moduleId },
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(15.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = glass.accentPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.moduleTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = glass.textPrimary
                                            )
                                            Text(
                                                text = "${folder.lessons.size} ${if (folder.lessons.size == 1) "Lecture" else "Lectures"} • ${folder.docs.size} ${if (folder.docs.size == 1) "PDF" else "PDFs"}" +
                                                    if (completedInChap > 0) " • $completedInChap Done" else "",
                                                fontSize = 12.sp,
                                                color = glass.textSecondary
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = "Open Chapter",
                                            tint = glass.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasAccess && activeLesson != null && session?.settings?.featureToggles?.studentNotes != false) {
                        item(key = "notes_card_${activeLesson.id}") {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("My Timestamped Notes", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    GlassTextField(
                                        value = noteInput,
                                        onValueChange = { noteInput = it },
                                        label = "Add note at ${YouTubeUtils.formatDuration(currentPosSeconds)}",
                                        singleLine = false
                                    )
                                    PrismaticPillButton(
                                        text = "Save Note",
                                        onClick = {
                                            viewModel.saveNote(courseId, activeLesson.id, noteInput, currentPosSeconds)
                                            noteInput = ""
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    notes.forEach { n ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .padding(10.dp)
                                        ) {
                                            GlassBadge(YouTubeUtils.formatDuration(n.timestampSeconds), glass.accentPrimary)
                                            Text(n.content, style = MaterialTheme.typography.bodyMedium, color = glass.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCertificateDialog && course != null && session != null) {
        val certCode = "CH-${course.id.take(4).uppercase()}-${session!!.userId.take(6).uppercase()}"
        AlertDialog(
            onDismissRequest = { showCertificateDialog = false },
            title = { Text("Certificate of Completion") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassBadge("Verified • $certCode", CourseHubPalette.AuroraLime)
                    Text("Awarded to:", style = MaterialTheme.typography.labelMedium)
                    Text(
                        session!!.profile.fullName.ifBlank { session!!.profile.email },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text("For successfully completing 100% of:", style = MaterialTheme.typography.labelMedium)
                    Text(course.title, style = MaterialTheme.typography.titleMedium)
                    Text("Instructor: ${course.instructorName}", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = { showCertificateDialog = false }) { Text("Close") }
            }
        )
    }
}

private val URL_EXTRACT_REGEX = Regex("""(https?://[^\s<>"']+|www\.[^\s<>"']+)""", RegexOption.IGNORE_CASE)

@Composable
private fun LinkifiedDescriptionText(
    text: String,
    textColor: Color,
    linkColor: Color,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var cursor = 0
            for (match in URL_EXTRACT_REGEX.findAll(text)) {
                val start = match.range.first
                if (start > cursor) {
                    append(text.substring(cursor, start))
                }
                var rawUrl = match.value
                var trailing = ""
                while (rawUrl.isNotEmpty() && rawUrl.last() in charArrayOf('.', ',', '!', '?', ';', ':', ')', ']')) {
                    trailing = rawUrl.last() + trailing
                    rawUrl = rawUrl.dropLast(1)
                }
                val href = if (rawUrl.startsWith("http://", ignoreCase = true) || rawUrl.startsWith("https://", ignoreCase = true)) {
                    rawUrl
                } else {
                    "https://$rawUrl"
                }
                val linkAnnotation = LinkAnnotation.Url(
                    url = href,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline
                        )
                    ),
                    linkInteractionListener = { onOpenUrl(href) }
                )
                pushLink(linkAnnotation)
                append(rawUrl)
                pop()
                if (trailing.isNotEmpty()) append(trailing)
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
        color = textColor,
        modifier = modifier
    )
}
