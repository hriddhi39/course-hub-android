package com.coursehub.hriddhi.lms.feature.student

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.coursehub.hriddhi.lms.core.security.SecureScreenEffect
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
            documentRepository.refreshDocuments()
            _isRefreshing.value = false
            if (showToast) {
                res.onSuccess { authRepository.emitToast("Synced latest courses & updates ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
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

    fun syncProgress(courseId: String, lessonId: String, position: Int, completed: Boolean) {
        viewModelScope.launch {
            studentRepository.syncLessonProgress(courseId, lessonId, position, completed)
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

@Composable
fun StudentDashboardScreen(
    onOpenCourse: (String, String?) -> Unit,
    onOpenMarketplace: () -> Unit,
    onOpenMyCourses: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAdmin: () -> Unit,
    onTogglePrivacyBlur: (() -> Unit)? = null,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsState()
    val allCourses by viewModel.allCourses.collectAsState()
    val enrolled by viewModel.enrolledCourses.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val announcements by viewModel.announcements.collectAsState()
    val unreadNotifs by viewModel.unreadNotifications.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    val privacyBlur = LocalPrivacyBlur.current
    val triggerHaptic = rememberSafeHaptic()
    val profile = session?.profile

    val completedCourses = remember(enrolled) { enrolled.filter { it.progressPercent >= 100.0 } }
    val pendingCourses = remember(allCourses) { allCourses.filter { it.enrollmentStatus == "pending" } }
    val avgProgress = if (enrolled.isEmpty()) 0 else enrolled.map { it.progressPercent }.average().toInt()
    val totalCompletedLessons = enrolled.sumOf { it.completedLessons }

    val todayDayIndex = remember { (LocalDate.now().dayOfWeek.value - 1).coerceIn(0, 6) }
    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val (activityBars, activityDetails) = remember(totalCompletedLessons, enrolled.size, bookmarks.size, todayDayIndex) {
        val totalEffort = (totalCompletedLessons * 2 + enrolled.size * 3 + bookmarks.size).toFloat()
        if (totalEffort <= 0f) {
            val zeros = List(7) { 0f }
            val details = dayNames.map { "$it • 0 lessons completed" }
            zeros to details
        } else {
            val weights = listOf(0.45f, 0.70f, 0.55f, 0.85f, 0.65f, 0.50f, 0.40f)
            val vals = (0 until 7).map { idx ->
                if (idx == todayDayIndex) totalEffort
                else (totalEffort * weights[idx]).coerceAtLeast(1f)
            }
            val details = (0 until 7).map { idx ->
                val dayTag = if (idx == todayDayIndex) "${dayNames[idx]} (Today)" else dayNames[idx]
                "$dayTag • ${vals[idx].toInt()} study pts ($totalCompletedLessons done)"
            }
            vals to details
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        PrismaticAvatarRing(
                            initials = profile?.fullName?.ifBlank { profile.email } ?: "CH",
                            size = 48.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "STUDENT WORKSPACE • ID ${(session?.userId ?: "").take(8).uppercase()}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CourseHubPalette.AuroraLime,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Welcome back, ${profile?.fullName?.ifBlank { profile.email } ?: "Learner"}",
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (session?.isAdmin == true) {
                        GlassBadge(
                            text = if (session?.isSuperAdmin == true) "Super Admin" else "Admin",
                            color = CourseHubPalette.AuroraViolet,
                            modifier = Modifier.clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenAdmin()
                            }
                        )
                    } else {
                        GlassBadge(
                            text = "Student Portal",
                            color = glass.accentPrimary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (onTogglePrivacyBlur != null) {
                            IconButton(
                                onClick = {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    onTogglePrivacyBlur()
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (privacyBlur) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle Privacy Blur",
                                    tint = if (privacyBlur) CourseHubPalette.AuroraAmber else glass.textSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenNotifications()
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            BadgedBox(badge = {
                                if (unreadNotifs > 0) Badge { Text("$unreadNotifs") }
                            }) {
                                Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = glass.textPrimary)
                            }
                        }
                        AnimatedRefreshButton(
                            isRefreshing = refreshing,
                            onClick = { viewModel.refresh(showToast = true) }
                        )
                    }
                }
            }
        }

        if (refreshing) {
            item {
                LinearProgressIndicator(
                    color = glass.accentPrimary,
                    trackColor = glass.glassBorder,
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp))
                )
            }
        }

        session?.settings?.announcementBanner?.takeIf { it.isNotBlank() }?.let { banner ->
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Campaign, contentDescription = null, tint = CourseHubPalette.AuroraLime)
                        Spacer(Modifier.width(10.dp))
                        Text(banner, style = MaterialTheme.typography.bodyMedium, color = glass.textPrimary)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Progress Statistics", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        Text(
                            "My Courses →",
                            color = glass.accentPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    onOpenMyCourses()
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressRing(percent = avgProgress, size = 96.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            StatMiniBox(
                                label = "Active Courses",
                                value = enrolled.size,
                                color = glass.accentPrimary,
                                onClick = onOpenMyCourses
                            )
                            StatMiniBox(
                                label = "Lessons Done",
                                value = totalCompletedLessons,
                                color = CourseHubPalette.AuroraLime,
                                onClick = {
                                    val firstCourse = enrolled.firstOrNull()
                                    if (firstCourse != null) onOpenCourse(firstCourse.id, null)
                                    else onOpenMyCourses()
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StatusMiniPill(enrolled.size, "Active", CourseHubPalette.AuroraLime, Modifier.weight(1f), onClick = onOpenMyCourses)
                        StatusMiniPill(completedCourses.size, "Done", glass.accentPrimary, Modifier.weight(1f), onClick = onOpenMyCourses)
                        StatusMiniPill(pendingCourses.size, "Pending", CourseHubPalette.AuroraViolet, Modifier.weight(1f), onClick = onOpenMyCourses)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text("Weekly Study Activity", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text("Tap any day bar to inspect", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }
                        GlassBadge("Today: ${dayNames[todayDayIndex]}", glass.accentPrimary)
                    }
                    WeeklyActivityBarChart(
                        values = activityBars,
                        highlightIndex = todayDayIndex,
                        dayLabels = dayNames,
                        dayDetails = activityDetails
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LiquidGlassCard(onClick = onOpenChat, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = glass.accentPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Message Admin", color = glass.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                LiquidGlassCard(onClick = onOpenDocuments, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = CourseHubPalette.AuroraViolet)
                        Spacer(Modifier.width(8.dp))
                        Text("Doc Vault", color = glass.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Continue Learning", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Text(
                    "Browse All →",
                    color = glass.accentPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            onOpenMarketplace()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (refreshing && enrolled.isEmpty()) {
            items(2) { GlassShimmerSkeleton(height = 128.dp) }
        } else if (enrolled.isEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassBadge("Continue Learning", CourseHubPalette.AuroraLime)
                        Text("No Active Courses Yet", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        Text(
                            "Visit the Marketplace to choose a course and contact our enrollment desk. Once verified, your classroom unlocks immediately.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        PearlPrimaryButton(
                            text = "Explore Course Marketplace",
                            icon = Icons.Rounded.Explore,
                            onClick = onOpenMarketplace,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            items(enrolled, key = { "enrolled_${it.id}" }) { course ->
                CourseGlassItem(course = course, onClick = { onOpenCourse(course.id, null) })
            }
        }

        if (bookmarks.isNotEmpty()) {
            item {
                Text("Saved Bookmarks (${bookmarks.size})", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            items(bookmarks.take(6), key = { "bm_${it.lessonId}" }) { bm ->
                LiquidGlassCard(
                    onClick = { onOpenCourse(bm.courseId, bm.lessonId) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = CourseHubPalette.AuroraAmber)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.lessonTitle, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text(bm.courseTitle, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = glass.textSecondary)
                    }
                }
            }
        }

        if (announcements.isNotEmpty()) {
            item {
                Text("Announcements", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            items(announcements.take(4), key = { "ann_${it.id}" }) { ann ->
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassBadge(
                                text = if (ann.isPinned) "Pinned" else ann.targetScope.uppercase(),
                                color = if (ann.isPinned) CourseHubPalette.AuroraAmber else glass.accentPrimary
                            )
                            Text(ann.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        }
                        Text(ann.content, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            LiquidBrandingFooter(compact = true)
        }
    }
}

@Composable
private fun StatMiniBox(label: String, value: Int, color: Color, onClick: () -> Unit) {
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(glass.elevatedSurface.copy(alpha = 0.6f))
            .waterDropletRipple(enabled = true, rippleTint = color)
            .border(1.dp, glass.glassBorder, RoundedCornerShape(14.dp))
            .clickable {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
        AnimatedStatNumber(
            value = value,
            color = color,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun StatusMiniPill(count: Int, label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.14f))
            .waterDropletRipple(enabled = true, rippleTint = color)
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 8.dp)
    ) {
        AnimatedStatNumber(
            value = count,
            color = color,
            style = MaterialTheme.typography.titleMedium
        )
        Text(label, fontSize = 11.sp, color = glass.textSecondary)
    }
}

@Composable
fun MyCoursesScreen(
    onOpenCourse: (String, String?) -> Unit,
    onBack: () -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val allCourses by viewModel.allCourses.collectAsState()
    val glass = LocalGlassColors.current
    val active = remember(allCourses) { allCourses.filter { it.isEnrolled && it.progressPercent < 100.0 } }
    val completed = remember(allCourses) { allCourses.filter { it.isEnrolled && it.progressPercent >= 100.0 } }
    val pending = remember(allCourses) { allCourses.filter { it.enrollmentStatus == "pending" } }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
                Column {
                    Text("My Courses", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                    Text("Independent verified enrollment access", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
            }
        }
        item { Text("Active Courses (${active.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary) }
        if (active.isEmpty()) {
            item { LiquidGlassCard(modifier = Modifier.fillMaxWidth()) { Text("No courses in this category.", color = glass.textSecondary) } }
        } else {
            items(active, key = { "active_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
        }

        item { Text("Completed Courses (${completed.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary) }
        if (completed.isEmpty()) {
            item { LiquidGlassCard(modifier = Modifier.fillMaxWidth()) { Text("No courses in this category.", color = glass.textSecondary) } }
        } else {
            items(completed, key = { "completed_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
        }

        item { Text("Pending Enrollments (${pending.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary) }
        if (pending.isEmpty()) {
            item { LiquidGlassCard(modifier = Modifier.fillMaxWidth()) { Text("No courses in this category.", color = glass.textSecondary) } }
        } else {
            items(pending, key = { "pending_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id, null) }) }
        }
    }
}

@Composable
fun MarketplaceScreen(
    onOpenCourseDetail: (String) -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val courses by viewModel.allCourses.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    var selectedFilter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Enrolled", "Featured", "Beginner", "Intermediate", "Advanced")

    val filtered = remember(courses, query, selectedFilter) {
        courses.filter { c ->
            val matchesQuery = query.isBlank() ||
                c.title.contains(query, ignoreCase = true) ||
                c.instructorName.contains(query, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "Enrolled" -> c.isEnrolled
                "Featured" -> c.isFeatured
                "Beginner" -> c.level.equals("beginner", ignoreCase = true)
                "Intermediate" -> c.level.equals("intermediate", ignoreCase = true)
                "Advanced" -> c.level.equals("advanced", ignoreCase = true)
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Course Marketplace", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                    Text("Unlock courses by contacting our enrollment desk.", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
                AnimatedRefreshButton(
                    isRefreshing = refreshing,
                    onClick = { viewModel.refresh(showToast = true) }
                )
            }
        }
        item {
            GlassTextField(
                value = query,
                onValueChange = viewModel::setSearchQuery,
                label = "Search courses or instructors",
                leadingIcon = Icons.Rounded.Search
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { f ->
                    GlassBadge(
                        text = f,
                        color = if (selectedFilter == f) glass.accentPrimary else glass.textSecondary,
                        modifier = Modifier.clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            selectedFilter = f
                        }
                    )
                }
            }
        }
        items(filtered, key = { "market_${it.id}" }) { course ->
            CourseGlassItem(course = course, onClick = { onOpenCourseDetail(course.id) })
        }
    }
}

@Composable
fun CourseGlassItem(
    course: CachedCourseEntity,
    onClick: () -> Unit
) {
    val glass = LocalGlassColors.current
    LiquidGlassCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!course.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = course.thumbnailUrl,
                    contentDescription = course.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (course.isEnrolled) {
                    GlassBadge("Unlocked", CourseHubPalette.AuroraLime)
                } else {
                    val displayPrice = course.discountedPrice ?: course.price
                    GlassBadge(
                        if (displayPrice <= 0) "Free" else "${course.currency} ${displayPrice.toInt()}",
                        glass.accentPrimary
                    )
                }
                GlassBadge(course.level.uppercase(), CourseHubPalette.AuroraViolet)
            }
            Text(
                text = course.title,
                style = MaterialTheme.typography.titleMedium,
                color = glass.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${course.instructorName} • ${course.durationLabel} • ${course.language}",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
            if (course.isEnrolled) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Progress", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                        Text("${course.progressPercent.toInt()}%", style = MaterialTheme.typography.labelMedium, color = CourseHubPalette.AuroraLime)
                    }
                    LinearProgressIndicator(
                        progress = { (course.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = CourseHubPalette.AuroraLime,
                        trackColor = glass.glassBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}

private data class StudentChapterFolder(
    val moduleId: String,
    val moduleTitle: String,
    val lessons: List<CachedLessonEntity>,
    val docs: List<CachedDocumentEntity>
)

/**
 * Feature 1 — Demo Image 4:
 * Student Classroom with Pure Read-Only Chapter / Topic Accordion Folder View.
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

    // Admins can take screenshots; non-admin students have privacy protection enabled
    SecureScreenEffect(enabled = session?.isAdmin != true)
    val courses by viewModel.allCourses.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val course = remember(courses, courseId) { courses.firstOrNull { it.id == courseId } }
    val lessons by viewModel.observeLessons(courseId).collectAsState(initial = emptyList())
    val docs by viewModel.observeCourseDocs(courseId).collectAsState(initial = emptyList())
    val notes by viewModel.lessonNotes.collectAsState()

    var selectedLessonId by remember(courseId, initialLessonId) { mutableStateOf(initialLessonId) }
    var noteInput by remember { mutableStateOf("") }
    var currentPosSeconds by remember { mutableIntStateOf(0) }
    var focusMode by remember { mutableStateOf(false) }
    var isVideoFullscreen by remember { mutableStateOf(false) }
    var showCertificateDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = isVideoFullscreen) {
        isVideoFullscreen = false
    }

    LaunchedEffect(courseId) {
        viewModel.refreshCurriculum(courseId, showToast = false)
    }

    // Clear watching presence when leaving classroom screen
    DisposableEffect(courseId) {
        onDispose {
            viewModel.clearWatchingState()
        }
    }

    LaunchedEffect(lessons, initialLessonId) {
        if (lessons.isNotEmpty() && (selectedLessonId == null || lessons.none { it.id == selectedLessonId })) {
            val target = lessons.firstOrNull { it.id == initialLessonId }
                ?: lessons.firstOrNull { it.id == course?.lastLessonId }
                ?: lessons.firstOrNull { !it.isLocked }
                ?: lessons.first()
            selectedLessonId = target.id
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

    // Group lessons & matching PDFs into Read-Only Accordion Folders
    val chapterFolders = remember(lessons, docs) {
        val grouped = lessons.groupBy { it.moduleId }
        val folders = grouped.entries.mapIndexed { idx, (modId, modLessons) ->
            val title = modLessons.firstOrNull()?.moduleTitle?.ifBlank { "General / All Classes" } ?: "General / All Classes"
            val matchedDocs = docs.filter { it.category.equals(title, ignoreCase = true) }
            StudentChapterFolder(
                moduleId = modId,
                moduleTitle = title,
                lessons = modLessons.sortedBy { it.sortOrder },
                docs = matchedDocs
            )
        }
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
                        lessons = emptyList(),
                        docs = unmatchedDocs
                    )
                )
            }
        } else {
            folders
        }
    }

    var expandedFolderIds by remember(chapterFolders, activeLesson?.moduleId) {
        mutableStateOf(
            setOfNotNull(
                activeLesson?.moduleId ?: chapterFolders.firstOrNull()?.moduleId
            )
        )
    }

    val hasAccess = course?.isEnrolled == true || session?.isAdmin == true
    val activeIndex = lessons.indexOfFirst { it.id == activeLesson?.id }
    val completedLessonsCount = remember(lessons) { lessons.count { it.isCompleted } }
    val isBookmarked by (activeLesson?.id?.let { viewModel.isLessonBookmarked(it) } ?: flowOf(false))
        .collectAsState(initial = false)

    val descriptionFallbackYtId = remember(course?.description, lessons.size) {
        if (lessons.isEmpty()) YouTubeUtils.extractVideoId(course?.description) else null
    }

    val canPlayActiveLesson = activeLesson != null && (hasAccess || activeLesson.isPreview) && !activeLesson.isLocked
    val canPlayFallback = !canPlayActiveLesson && hasAccess && descriptionFallbackYtId != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isVideoFullscreen) Modifier.background(Color.Black) else Modifier.imePadding())
    ) {
        if (!isVideoFullscreen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
            ) {
                IconButton(onClick = onBack) {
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
                            text = "${chapterFolders.size} ${if (chapterFolders.size == 1) "Unit" else "Units"} • ${lessons.size} ${if (lessons.size == 1) "Lecture" else "Lectures"}",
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
                        currentPosSeconds = sec
                        if (hasAccess) {
                            viewModel.syncProgress(courseId, activeLesson.id, sec, activeLesson.isCompleted)
                        }
                    },
                    onLessonCompleted = {
                        if (hasAccess) {
                            viewModel.syncProgress(courseId, activeLesson.id, currentPosSeconds, true)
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
                if (canPlayActiveLesson && activeLesson != null) {
                    item(key = "lesson_meta_${activeLesson.id}") {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        activeLesson.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = glass.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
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
                                activeLesson.description?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                }
                                if (hasAccess) {
                                    PearlPrimaryButton(
                                        text = if (activeLesson.isCompleted) "Completed ✓ (Tap to Unmark)" else "Mark Lesson Complete",
                                        onClick = {
                                            viewModel.syncProgress(courseId, activeLesson.id, currentPosSeconds, !activeLesson.isCompleted)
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

                if (!focusMode) {
                    // Demo Image 4 Header: "Course Curriculum" + "2 / 8 Completed" badge
                    item(key = "curriculum_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Course Curriculum", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                            if (lessons.isNotEmpty()) {
                                GlassBadge("$completedLessonsCount / ${lessons.size} Completed", glass.accentPrimary)
                            }
                        }
                    }

                    if (chapterFolders.isEmpty()) {
                        item(key = "empty_lessons") {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "No chapters or lectures published in this course yet.",
                                    color = glass.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        // Read-Only Chapter / Topic Accordion Folder Cards (Demo Image 4)
                        items(chapterFolders, key = { "folder_${it.moduleId}" }) { folder ->
                            val isExpanded = folder.moduleId in expandedFolderIds
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                                expandedFolderIds = if (isExpanded) {
                                                    expandedFolderIds - folder.moduleId
                                                } else {
                                                    expandedFolderIds + folder.moduleId
                                                }
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = glass.accentPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.moduleTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = glass.textPrimary
                                            )
                                            Text(
                                                text = "${folder.lessons.size} ${if (folder.lessons.size == 1) "Class" else "Classes"} • ${folder.docs.size} ${if (folder.docs.size == 1) "PDF" else "PDFs"}",
                                                fontSize = 11.5.sp,
                                                color = glass.textSecondary
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.ChevronRight,
                                            contentDescription = "Expand chapter",
                                            tint = glass.textSecondary
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            folder.lessons.forEach { lesson ->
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
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(itemBg)
                                                        .waterDropletRipple(enabled = unlocked)
                                                        .border(1.dp, itemBorder, RoundedCornerShape(16.dp))
                                                        .clickable(enabled = unlocked) {
                                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                                            selectedLessonId = lesson.id
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp)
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
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = lesson.title,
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
                                                    when {
                                                        isPlayingNow -> GlassBadge("Now Playing", glass.accentPrimary)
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

                                            // Read-only Chapter PDFs inside folder
                                            if (hasAccess) {
                                                folder.docs.forEach { doc ->
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(16.dp))
                                                            .background(glass.elevatedSurface.copy(alpha = 0.48f))
                                                            .waterDropletRipple(enabled = true)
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
                                                            tint = glass.textSecondary,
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
                                                        GlassBadge(doc.fileType.uppercase(), glass.accentPrimary)
                                                        if (!doc.localFilePath.isNullOrBlank()) {
                                                            Icon(
                                                                Icons.Rounded.Check,
                                                                contentDescription = "Cached",
                                                                tint = CourseHubPalette.AuroraLime,
                                                                modifier = Modifier.size(18.dp)
                                                            )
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
