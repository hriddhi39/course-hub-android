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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StudentViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val studentRepository: StudentRepository,
    private val documentRepository: DocumentRepository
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
    onOpenCourse: (String) -> Unit,
    onOpenMarketplace: () -> Unit,
    onOpenMyCourses: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAdmin: () -> Unit,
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
    val profile = session?.profile

    val completedCourses = remember(enrolled) { enrolled.filter { it.progressPercent >= 100.0 } }
    val pendingCourses = remember(allCourses) { allCourses.filter { it.enrollmentStatus == "pending" } }
    val avgProgress = if (enrolled.isEmpty()) 0 else enrolled.map { it.progressPercent }.average().toInt()
    val totalCompletedLessons = enrolled.sumOf { it.completedLessons }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    PrismaticAvatarRing(
                        initials = profile?.fullName?.ifBlank { profile.email } ?: "CH",
                        size = 50.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "STUDENT WORKSPACE • ID ${(session?.userId ?: "").take(8).uppercase()}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CourseHubPalette.AuroraLime
                        )
                        Text(
                            text = "Welcome back, ${profile?.fullName?.ifBlank { profile.email } ?: "Learner"}",
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (session?.isAdmin == true) {
                        GlassBadge(
                            text = if (session?.isSuperAdmin == true) "Super Admin" else "Admin",
                            color = CourseHubPalette.AuroraViolet,
                            modifier = Modifier.clickable { onOpenAdmin() }
                        )
                    }
                    IconButton(onClick = onOpenNotifications) {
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

        if (refreshing) {
            item {
                LinearProgressIndicator(
                    color = CourseHubPalette.AuroraAqua,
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
                            color = CourseHubPalette.AuroraAqua,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clickable { onOpenMyCourses() }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressRing(percent = avgProgress, size = 96.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            StatMiniBox("Active Courses", "${enrolled.size}", CourseHubPalette.AuroraAqua)
                            StatMiniBox("Lessons Completed", "$totalCompletedLessons", CourseHubPalette.AuroraLime)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StatusMiniPill("${enrolled.size}", "Active", CourseHubPalette.AuroraLime, Modifier.weight(1f))
                        StatusMiniPill("${completedCourses.size}", "Done", CourseHubPalette.AuroraAqua, Modifier.weight(1f))
                        StatusMiniPill("${pendingCourses.size}", "Pending", CourseHubPalette.AuroraViolet, Modifier.weight(1f))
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
                            Text("Consistent daily momentum", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }
                        GlassBadge("Last 7 days", CourseHubPalette.AuroraAqua)
                    }
                    val activityBars = remember(totalCompletedLessons, enrolled.size) {
                        val base = (totalCompletedLessons + enrolled.size).coerceAtLeast(1).toFloat()
                        listOf(0.3f, 0.55f, 0.4f, 0.7f, 1.0f, 0.65f, 0.45f).map { it * base }
                    }
                    WeeklyActivityBarChart(values = activityBars, highlightIndex = 4)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LiquidGlassCard(onClick = onOpenChat, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = CourseHubPalette.AuroraAqua)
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
                    color = CourseHubPalette.AuroraAqua,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable { onOpenMarketplace() }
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
                CourseGlassItem(course = course, onClick = { onOpenCourse(course.id) })
            }
        }

        if (bookmarks.isNotEmpty()) {
            item {
                Text("Saved Bookmarks (${bookmarks.size})", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            items(bookmarks.take(4), key = { "bm_${it.lessonId}" }) { bm ->
                LiquidGlassCard(onClick = { onOpenCourse(bm.courseId) }, modifier = Modifier.fillMaxWidth()) {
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
                                color = if (ann.isPinned) CourseHubPalette.AuroraAmber else CourseHubPalette.AuroraAqua
                            )
                            Text(ann.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        }
                        Text(ann.content, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniBox(label: String, value: String, color: Color) {
    val glass = LocalGlassColors.current
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(glass.elevatedSurface.copy(alpha = 0.6f))
            .border(1.dp, glass.glassBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

@Composable
private fun StatusMiniPill(count: String, label: String, color: Color, modifier: Modifier = Modifier) {
    val glass = LocalGlassColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp)
    ) {
        Text(count, fontWeight = FontWeight.ExtraBold, color = color, fontSize = 15.sp)
        Text(label, fontSize = 11.sp, color = glass.textSecondary)
    }
}

@Composable
fun MyCoursesScreen(
    onOpenCourse: (String) -> Unit,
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
            items(active, key = { "active_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id) }) }
        }

        item { Text("Completed Courses (${completed.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary) }
        if (completed.isEmpty()) {
            item { LiquidGlassCard(modifier = Modifier.fillMaxWidth()) { Text("No courses in this category.", color = glass.textSecondary) } }
        } else {
            items(completed, key = { "completed_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id) }) }
        }

        item { Text("Pending Enrollments (${pending.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary) }
        if (pending.isEmpty()) {
            item { LiquidGlassCard(modifier = Modifier.fillMaxWidth()) { Text("No courses in this category.", color = glass.textSecondary) } }
        } else {
            items(pending, key = { "pending_${it.id}" }) { c -> CourseGlassItem(c, onClick = { onOpenCourse(c.id) }) }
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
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
                        color = if (selectedFilter == f) CourseHubPalette.AuroraAqua else glass.textSecondary,
                        modifier = Modifier.clickable { selectedFilter = f }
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
                        CourseHubPalette.AuroraAqua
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

@Composable
fun CourseDetailAndClassroomScreen(
    courseId: String,
    onBack: () -> Unit,
    onOpenDirectChat: () -> Unit,
    onOpenDocument: (String) -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val glass = LocalGlassColors.current
    val session by viewModel.session.collectAsState()

    // Admins can take screenshots; non-admin students have privacy protection enabled
    SecureScreenEffect(enabled = session?.isAdmin != true)
    val courses by viewModel.allCourses.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val course = remember(courses, courseId) { courses.firstOrNull { it.id == courseId } }
    val lessons by viewModel.observeLessons(courseId).collectAsState(initial = emptyList())
    val docs by viewModel.observeCourseDocs(courseId).collectAsState(initial = emptyList())
    val notes by viewModel.lessonNotes.collectAsState()

    var selectedLesson by remember { mutableStateOf<CachedLessonEntity?>(null) }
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

    LaunchedEffect(lessons) {
        if (selectedLesson == null && lessons.isNotEmpty()) {
            selectedLesson = lessons.firstOrNull { it.id == course?.lastLessonId }
                ?: lessons.firstOrNull { !it.isLocked }
                ?: lessons.first()
        }
    }

    LaunchedEffect(selectedLesson?.id) {
        selectedLesson?.let {
            currentPosSeconds = it.lastPositionSeconds
            viewModel.loadNotes(it.id)
        }
    }

    val hasAccess = course?.isEnrolled == true || session?.isAdmin == true
    val activeLesson = selectedLesson
    val activeIndex = lessons.indexOfFirst { it.id == activeLesson?.id }
    val isBookmarked by (activeLesson?.id?.let { viewModel.isLessonBookmarked(it) } ?: flowOf(false))
        .collectAsState(initial = false)

    // Fallback: if course has no lessons yet, check if a YouTube URL was pasted directly into course description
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
                Text(
                    text = course?.title ?: "Course Classroom",
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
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
                        if (activeIndex > 0) selectedLesson = lessons[activeIndex - 1]
                    },
                    onNext = {
                        if (activeIndex in 0 until lessons.lastIndex) {
                            val next = lessons[activeIndex + 1]
                            if ((hasAccess || next.isPreview) && !next.isLocked) selectedLesson = next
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
                                text = if (activeLesson.isCompleted) "Completed ✓" else "Mark Lesson Complete",
                                onClick = {
                                    viewModel.syncProgress(courseId, activeLesson.id, currentPosSeconds, true)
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
                            Text("Email $contactEmail", color = CourseHubPalette.AuroraAqua)
                        }
                    }
                }
            }
        }

        if (!focusMode) {
            item(key = "curriculum_header") {
                Text("Curriculum (${lessons.size} lessons)", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            if (lessons.isEmpty()) {
                item(key = "empty_lessons") {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No lessons added yet. In Admin → Courses & Videos, create a Module first, then add a YouTube Lesson inside it.",
                            color = glass.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(lessons, key = { "lesson_${it.id}" }) { lesson ->
                    val unlocked = (hasAccess || lesson.isPreview) && !lesson.isLocked
                    val isSelected = selectedLesson?.id == lesson.id
                    LiquidGlassCard(
                        onClick = { if (unlocked) selectedLesson = lesson },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    !unlocked -> Icons.Rounded.Lock
                                    lesson.isCompleted -> Icons.Rounded.CheckCircle
                                    isSelected -> Icons.Rounded.PlayCircle
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = null,
                                tint = when {
                                    !unlocked -> glass.textSecondary
                                    lesson.isCompleted -> CourseHubPalette.AuroraLime
                                    isSelected -> CourseHubPalette.AuroraAqua
                                    else -> glass.textPrimary
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(lesson.moduleTitle, fontSize = 11.sp, color = CourseHubPalette.AuroraViolet, fontWeight = FontWeight.SemiBold)
                                Text(lesson.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(
                                    YouTubeUtils.formatDuration(lesson.durationSeconds),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = glass.textSecondary
                                )
                            }
                            if (lesson.isPreview && !hasAccess) {
                                GlassBadge("Preview", CourseHubPalette.AuroraLime)
                            }
                        }
                    }
                }
            }

            if (hasAccess && docs.isNotEmpty()) {
                item(key = "docs_header") {
                    Text("Course Documents", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                }
                items(docs, key = { "doc_${it.id}" }) { doc ->
                    LiquidGlassCard(onClick = { onOpenDocument(doc.id) }, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = CourseHubPalette.AuroraCoral)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text("${doc.fileType.uppercase()} • ${doc.category}", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = glass.textSecondary)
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
                                    GlassBadge(YouTubeUtils.formatDuration(n.timestampSeconds), CourseHubPalette.AuroraAqua)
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
