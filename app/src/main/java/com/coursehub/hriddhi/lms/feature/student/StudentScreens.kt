package com.coursehub.hriddhi.lms.feature.student

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
    val announcements: StateFlow<List<CachedAnnouncementEntity>> = studentRepository.observeAnnouncements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _lessonNotes = MutableStateFlow<List<StudentNoteDto>>(emptyList())
    val lessonNotes: StateFlow<List<StudentNoteDto>> = _lessonNotes.asStateFlow()

    init {
        refresh()
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun refresh() {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            studentRepository.refreshDashboardData(uid)
            documentRepository.refreshDocuments()
            _isRefreshing.value = false
        }
    }

    fun observeLessons(courseId: String): Flow<List<CachedLessonEntity>> =
        studentRepository.observeCourseLessons(courseId)

    fun observeCourseDocs(courseId: String): Flow<List<CachedDocumentEntity>> =
        documentRepository.observeCourseDocuments(courseId)

    fun refreshCurriculum(courseId: String) {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            studentRepository.refreshCourseCurriculum(uid, courseId)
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
            loadNotes(lessonId)
        }
    }
}

@Composable
fun StudentDashboardScreen(
    onOpenCourse: (String) -> Unit,
    onOpenMarketplace: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAdmin: () -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsState()
    val enrolled by viewModel.enrolledCourses.collectAsState()
    val announcements by viewModel.announcements.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    val profile = session?.profile

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Header Row with Prismatic Ring
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrismaticAvatarRing(
                        initials = profile?.fullName?.ifBlank { profile.email } ?: "CH",
                        size = 48.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Welcome back,",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        Text(
                            text = profile?.fullName?.ifBlank { profile.email } ?: "Learner",
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (session?.isAdmin == true) {
                        GlassBadge(
                            text = if (session?.isSuperAdmin == true) "Super Admin" else "Admin",
                            color = CourseHubPalette.AuroraViolet,
                            modifier = Modifier.clickable { onOpenAdmin() }
                        )
                    }
                    IconButton(onClick = onOpenNotifications) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = glass.textPrimary)
                    }
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = CourseHubPalette.AuroraAqua)
                    }
                }
            }
        }

        // Announcement Banner from platform_settings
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

        // Stats Row
        item {
            val avgProgress = if (enrolled.isEmpty()) 0 else enrolled.map { it.progressPercent }.average().toInt()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                LiquidGlassCard(modifier = Modifier.weight(1f)) {
                    Column {
                        Text("Enrolled", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text("${enrolled.size}", style = MaterialTheme.typography.headlineMedium, color = CourseHubPalette.AuroraAqua)
                        Text("Active Courses", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                    }
                }
                LiquidGlassCard(modifier = Modifier.weight(1f)) {
                    Column {
                        Text("Avg Progress", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text("$avgProgress%", style = MaterialTheme.typography.headlineMedium, color = CourseHubPalette.AuroraLime)
                        Text("Completion", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                    }
                }
            }
        }

        // Quick Action Row
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LiquidGlassCard(onClick = onOpenMarketplace, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Explore, contentDescription = null, tint = CourseHubPalette.AuroraAqua)
                        Spacer(Modifier.width(8.dp))
                        Text("Marketplace", color = glass.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
                LiquidGlassCard(onClick = onOpenDocuments, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = CourseHubPalette.AuroraViolet)
                        Spacer(Modifier.width(8.dp))
                        Text("Doc Vault", color = glass.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Enrolled Courses Section
        item {
            Text("Continue Learning", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
        }

        if (refreshing && enrolled.isEmpty()) {
            items(2) { GlassShimmerSkeleton(height = 128.dp) }
        } else if (enrolled.isEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No Active Enrollments Yet", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        Text(
                            "Browse the Course Hub Marketplace and contact our admin team via Direct Chat or email to unlock your first course.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        PrismaticPillButton(
                            text = "Explore Courses",
                            icon = Icons.Rounded.Explore,
                            onClick = onOpenMarketplace,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            items(enrolled, key = { it.id }) { course ->
                CourseGlassItem(course = course, onClick = { onOpenCourse(course.id) })
            }
        }

        // Latest Announcements
        if (announcements.isNotEmpty()) {
            item {
                Text("Announcements", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            items(announcements.take(4), key = { it.id }) { ann ->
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
fun MarketplaceScreen(
    onOpenCourseDetail: (String) -> Unit,
    viewModel: StudentViewModel = hiltViewModel()
) {
    val courses by viewModel.allCourses.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val glass = LocalGlassColors.current
    var selectedFilter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Enrolled", "Featured", "Beginner", "Advanced")

    val filtered = remember(courses, query, selectedFilter) {
        courses.filter { c ->
            val matchesQuery = query.isBlank() ||
                c.title.contains(query, ignoreCase = true) ||
                c.instructorName.contains(query, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "Enrolled" -> c.isEnrolled
                "Featured" -> c.isFeatured
                "Beginner" -> c.level.equals("beginner", ignoreCase = true)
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
            Text("Course Marketplace", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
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
        items(filtered, key = { it.id }) { course ->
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!course.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = course.thumbnailUrl,
                        contentDescription = course.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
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
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${course.instructorName} • ${course.durationLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }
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
    // Protect video classroom & private course lessons against casual screenshots/recordings
    SecureScreenEffect(enabled = true)

    val context = LocalContext.current
    val glass = LocalGlassColors.current
    val session by viewModel.session.collectAsState()
    val courses by viewModel.allCourses.collectAsState()
    val course = remember(courses, courseId) { courses.firstOrNull { it.id == courseId } }
    val lessons by viewModel.observeLessons(courseId).collectAsState(initial = emptyList())
    val docs by viewModel.observeCourseDocs(courseId).collectAsState(initial = emptyList())
    val notes by viewModel.lessonNotes.collectAsState()

    var selectedLesson by remember { mutableStateOf<CachedLessonEntity?>(null) }
    var noteInput by remember { mutableStateOf("") }
    var currentPosSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(courseId) {
        viewModel.refreshCurriculum(courseId)
    }

    LaunchedEffect(lessons) {
        if (selectedLesson == null && lessons.isNotEmpty()) {
            selectedLesson = lessons.firstOrNull { !it.isLocked } ?: lessons.first()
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

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
            }
        }

        // Video Player (Unlocked or Preview Lesson)
        if (activeLesson != null && (hasAccess || activeLesson.isPreview) && !activeLesson.isLocked) {
            item(key = activeLesson.id) {
                val ytId = activeLesson.youtubeVideoId ?: YouTubeUtils.extractVideoId(activeLesson.youtubeUrl)
                val directUrl = activeLesson.youtubeUrl?.takeIf { ytId == null && it.startsWith("https://") }
                CourseVideoPlayer(
                    youtubeVideoId = ytId,
                    directStreamUrl = directUrl,
                    startPositionSeconds = activeLesson.lastPositionSeconds,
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
                    }
                )
            }
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(activeLesson.title, style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                        activeLesson.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }
                        if (hasAccess) {
                            PrismaticPillButton(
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
            // Manual Contact-to-Enroll Card (Zero Payment Gateways — mirrors website)
            item {
                val contactEmail = session?.settings?.contactEmail ?: "accccssss09@gmail.com"
                val instructions = session?.settings?.enrollInstructions?.ifBlank {
                    "Contact $contactEmail or message our admin directly in-app to verify and unlock this course."
                } ?: "Contact $contactEmail to enroll."

                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassBadge("Manual Enrollment • Instant Unlock", CourseHubPalette.AuroraAmber)
                        Text(course?.title ?: "Course", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                        Text(instructions, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        PrismaticPillButton(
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

        // Curriculum List
        item {
            Text("Lessons (${lessons.size})", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
        }
        items(lessons, key = { it.id }) { lesson ->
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

        // Attached Documents
        if (hasAccess && docs.isNotEmpty()) {
            item {
                Text("Course Documents", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }
            items(docs, key = { it.id }) { doc ->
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

        // Personal Timestamped Notes
        if (hasAccess && activeLesson != null) {
            item {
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
                                    .background(Color.White.copy(alpha = 0.05f))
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
