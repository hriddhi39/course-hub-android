package com.coursehub.hriddhi.lms.feature.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.database.CachedConversationEntity
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.security.SecureScreenEffect
import com.coursehub.hriddhi.lms.data.model.*
import com.coursehub.hriddhi.lms.data.repository.AdminRepository
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdminUiState(
    val isLoading: Boolean = false,
    val students: List<AdminStudentDto> = emptyList(),
    val courses: List<CourseDto> = emptyList(),
    val modules: List<CourseModuleDto> = emptyList(),
    val lessons: List<LessonDto> = emptyList(),
    val enrollments: List<EnrollmentDto> = emptyList(),
    val documents: List<DocumentDto> = emptyList(),
    val feedback: String? = null,
    val error: String? = null
)

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val adminRepository: AdminRepository,
    private val chatRepository: ChatRepository
) : ViewModel() {

    val session = authRepository.sessionState
    val conversations: StateFlow<List<CachedConversationEntity>> = chatRepository.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        chatRepository.subscribeToAdminInbox()
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val students = adminRepository.getStudents().getOrDefault(emptyList())
            val courseBundle = adminRepository.getCoursesBundle().getOrNull()
            val enrollments = adminRepository.getEnrollments().getOrDefault(emptyList())
            val docs = adminRepository.getDocuments().getOrDefault(emptyList())
            chatRepository.refreshAdminConversations()

            _uiState.update {
                it.copy(
                    isLoading = false,
                    students = students,
                    courses = courseBundle?.courses ?: emptyList(),
                    modules = courseBundle?.modules ?: emptyList(),
                    lessons = courseBundle?.lessons ?: emptyList(),
                    enrollments = enrollments,
                    documents = docs
                )
            }
        }
    }

    fun createStudent(fullName: String, email: String, tempPassword: String) {
        viewModelScope.launch {
            adminRepository.createStudent(fullName, email, tempPassword, null)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Student created with forced password change.") }
                    refreshAll()
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun toggleSuspendStudent(userId: String, currentlySuspended: Boolean) {
        viewModelScope.launch {
            adminRepository.setStudentSuspended(userId, suspend = !currentlySuspended)
                .onSuccess {
                    _uiState.update {
                        it.copy(feedback = if (currentlySuspended) "Student activated." else "Student suspended immediately.")
                    }
                    refreshAll()
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun terminateSessions(userId: String) {
        viewModelScope.launch {
            adminRepository.terminateUserSessions(userId)
                .onSuccess { _uiState.update { it.copy(feedback = "All active sessions terminated.") } }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun resetPassword(userId: String, tempPassword: String) {
        viewModelScope.launch {
            adminRepository.resetStudentPassword(userId, tempPassword)
                .onSuccess { _uiState.update { it.copy(feedback = "Temporary password issued.") } }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun saveEnrollment(userId: String, courseId: String, status: String, notes: String) {
        viewModelScope.launch {
            adminRepository.saveEnrollment(
                AdminEnrollmentRequest(
                    userId = userId,
                    courseId = courseId,
                    status = status,
                    verificationNotes = notes
                )
            ).onSuccess {
                _uiState.update { it.copy(feedback = "Enrollment updated to $status.") }
                refreshAll()
            }.onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun createCourse(title: String, priceText: String, instructor: String, description: String) {
        viewModelScope.launch {
            adminRepository.saveCourse(
                title = title,
                subtitle = "",
                description = description,
                price = priceText.toDoubleOrNull() ?: 0.0,
                instructorName = instructor,
                level = "beginner"
            ).onSuccess {
                _uiState.update { it.copy(feedback = "Course published.") }
                refreshAll()
            }.onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun addModule(courseId: String, title: String) {
        viewModelScope.launch {
            adminRepository.createModule(courseId, title, 0)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Module created.") }
                    refreshAll()
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun addLesson(courseId: String, moduleId: String, title: String, youtubeUrl: String) {
        viewModelScope.launch {
            adminRepository.createLesson(courseId, moduleId, title, youtubeUrl, isPreview = false)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "YouTube lesson added.") }
                    refreshAll()
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun publishAnnouncement(title: String, content: String) {
        viewModelScope.launch {
            adminRepository.publishAnnouncement(title, content, targetScope = "all", courseId = null)
                .onSuccess { count ->
                    _uiState.update { it.copy(feedback = "Announcement broadcast to $count users.") }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(feedback = null, error = null) }
    }
}

@Composable
fun AdminControlCenterScreen(
    onOpenConversation: (String, String) -> Unit,
    onOpenSuperAdmin: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel()
) {
    // Protect admin PII & student management screens with FLAG_SECURE
    SecureScreenEffect(enabled = true)

    val session by viewModel.session.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val glass = LocalGlassColors.current

    if (session?.isAdmin != true) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            LiquidGlassCard {
                Text("Administrator privileges required.", color = CourseHubPalette.AuroraCoral)
            }
        }
        return
    }

    var activeTab by remember { mutableStateOf("Overview") }
    val tabs = listOf("Overview", "Inbox", "Students", "Enrollments", "Courses", "Broadcast")
    val totalUnread = conversations.sumOf { it.unreadByAdmin }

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
                Column {
                    Text("Admin Command Center", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                    Text(
                        if (session?.isSuperAdmin == true) "Super Admin Authority" else "Authorized Staff Access",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CourseHubPalette.AuroraViolet
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (session?.isSuperAdmin == true) {
                        GlassBadge(
                            text = "Super Admin",
                            color = CourseHubPalette.AuroraAmber,
                            modifier = Modifier.clickable { onOpenSuperAdmin() }
                        )
                    }
                    IconButton(onClick = { viewModel.refreshAll() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = CourseHubPalette.AuroraAqua)
                    }
                }
            }
        }

        // Section Pills
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { tab ->
                    val label = if (tab == "Inbox" && totalUnread > 0) "Inbox ($totalUnread)" else tab
                    GlassBadge(
                        text = label,
                        color = if (activeTab == tab) CourseHubPalette.AuroraAqua else glass.textSecondary,
                        modifier = Modifier.clickable { activeTab = tab }
                    )
                }
            }
        }

        state.feedback?.let { msg ->
            item {
                LiquidGlassCard(onClick = { viewModel.clearBanner() }, modifier = Modifier.fillMaxWidth()) {
                    Text(msg, color = CourseHubPalette.AuroraLime)
                }
            }
        }
        state.error?.let { err ->
            item {
                LiquidGlassCard(onClick = { viewModel.clearBanner() }, modifier = Modifier.fillMaxWidth()) {
                    Text(err, color = CourseHubPalette.AuroraCoral)
                }
            }
        }

        when (activeTab) {
            "Overview" -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassCard(modifier = Modifier.weight(1f)) {
                            Column {
                                Text("Students", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                Text("${state.students.size}", color = CourseHubPalette.AuroraAqua, style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                        LiquidGlassCard(modifier = Modifier.weight(1f)) {
                            Column {
                                Text("Unread Inbox", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                Text("$totalUnread", color = CourseHubPalette.AuroraCoral, style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassCard(modifier = Modifier.weight(1f)) {
                            Column {
                                Text("Courses", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                Text("${state.courses.size}", color = CourseHubPalette.AuroraLime, style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                        LiquidGlassCard(modifier = Modifier.weight(1f)) {
                            Column {
                                Text("Enrollments", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                Text("${state.enrollments.count { it.status == "active" }}", color = CourseHubPalette.AuroraViolet, style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    }
                }
                if (totalUnread > 0) {
                    item {
                        LiquidGlassCard(onClick = { activeTab = "Inbox" }, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MarkChatUnread, contentDescription = null, tint = CourseHubPalette.AuroraCoral)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "$totalUnread unread student message(s) awaiting admin reply.",
                                    color = glass.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            "Inbox" -> {
                if (conversations.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No student conversations yet.", color = glass.textSecondary)
                        }
                    }
                } else {
                    items(conversations, key = { it.id }) { conv ->
                        LiquidGlassCard(
                            onClick = { onOpenConversation(conv.id, conv.studentName) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PrismaticAvatarRing(initials = conv.studentName, size = 42.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(conv.studentName, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text(
                                        conv.lastMessagePreview ?: "Tap to open conversation",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (conv.unreadByAdmin > 0) {
                                    GlassBadge("${conv.unreadByAdmin} new", CourseHubPalette.AuroraCoral)
                                }
                            }
                        }
                    }
                }
            }

            "Students" -> {
                item {
                    var fullName by remember { mutableStateOf("") }
                    var email by remember { mutableStateOf("") }
                    var tempPass by remember { mutableStateOf("") }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create Student Account", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(fullName, { fullName = it }, "Full Name")
                            GlassTextField(email, { email = it }, "Email")
                            GlassTextField(tempPass, { tempPass = it }, "Temp Password (min 8 chars)", isPassword = true)
                            PrismaticPillButton(
                                text = "Create Student",
                                onClick = {
                                    viewModel.createStudent(fullName, email, tempPass)
                                    fullName = ""; email = ""; tempPass = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(state.students, key = { it.id }) { st ->
                    val suspended = st.status == "suspended"
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(st.fullName.ifBlank { st.email }, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text(st.email, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                }
                                GlassBadge(
                                    st.status.uppercase(),
                                    if (suspended) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { viewModel.toggleSuspendStudent(st.id, suspended) }) {
                                    Text(
                                        if (suspended) "Activate" else "Suspend",
                                        color = if (suspended) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraCoral
                                    )
                                }
                                TextButton(onClick = { viewModel.terminateSessions(st.id) }) {
                                    Text("Kill Sessions", color = CourseHubPalette.AuroraAmber)
                                }
                            }
                        }
                    }
                }
            }

            "Enrollments" -> {
                item {
                    var selectedStudentId by remember { mutableStateOf(state.students.firstOrNull()?.id ?: "") }
                    var selectedCourseId by remember { mutableStateOf(state.courses.firstOrNull()?.id ?: "") }
                    var notes by remember { mutableStateOf("") }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Grant / Update Manual Enrollment", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(selectedStudentId, { selectedStudentId = it }, "Student UUID")
                            GlassTextField(selectedCourseId, { selectedCourseId = it }, "Course UUID")
                            GlassTextField(notes, { notes = it }, "Verification Notes (optional)")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PrismaticPillButton(
                                    text = "Grant Active",
                                    onClick = { viewModel.saveEnrollment(selectedStudentId, selectedCourseId, "active", notes) },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { viewModel.saveEnrollment(selectedStudentId, selectedCourseId, "revoked", notes) },
                                    modifier = Modifier.weight(1f).height(52.dp)
                                ) {
                                    Text("Revoke", color = CourseHubPalette.AuroraCoral)
                                }
                            }
                        }
                    }
                }
                items(state.enrollments, key = { it.id }) { e ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(e.profiles?.fullName ?: e.userId.take(8), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(e.courses?.title ?: e.courseId.take(8), style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                            GlassBadge(
                                e.status.uppercase(),
                                if (e.status == "active") CourseHubPalette.AuroraLime else CourseHubPalette.AuroraAmber
                            )
                        }
                    }
                }
            }

            "Courses" -> {
                item {
                    var title by remember { mutableStateOf("") }
                    var price by remember { mutableStateOf("0") }
                    var instructor by remember { mutableStateOf("Course Hub Faculty") }
                    var desc by remember { mutableStateOf("") }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create Course", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(title, { title = it }, "Course Title")
                            GlassTextField(price, { price = it }, "Price (BDT)")
                            GlassTextField(instructor, { instructor = it }, "Instructor Name")
                            GlassTextField(desc, { desc = it }, "Description", singleLine = false)
                            PrismaticPillButton(
                                text = "Publish Course",
                                onClick = {
                                    viewModel.createCourse(title, price, instructor, desc)
                                    title = ""; desc = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                item {
                    var targetCourseId by remember { mutableStateOf(state.courses.firstOrNull()?.id ?: "") }
                    var moduleTitle by remember { mutableStateOf("") }
                    var targetModuleId by remember { mutableStateOf(state.modules.firstOrNull()?.id ?: "") }
                    var lessonTitle by remember { mutableStateOf("") }
                    var ytUrl by remember { mutableStateOf("") }

                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Add Module & YouTube Unlisted Lesson", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(targetCourseId, { targetCourseId = it }, "Course UUID")
                            GlassTextField(moduleTitle, { moduleTitle = it }, "New Module Title")
                            PrismaticPillButton(
                                text = "Add Module",
                                onClick = {
                                    viewModel.addModule(targetCourseId, moduleTitle)
                                    moduleTitle = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            HorizontalDivider(color = glass.glassBorder)
                            GlassTextField(targetModuleId, { targetModuleId = it }, "Module UUID")
                            GlassTextField(lessonTitle, { lessonTitle = it }, "Lesson Title")
                            GlassTextField(ytUrl, { ytUrl = it }, "YouTube Unlisted URL")
                            PrismaticPillButton(
                                text = "Add YouTube Lesson",
                                onClick = {
                                    viewModel.addLesson(targetCourseId, targetModuleId, lessonTitle, ytUrl)
                                    lessonTitle = ""; ytUrl = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(state.courses, key = { it.id }) { c ->
                    val courseModules = state.modules.filter { it.courseId == c.id }
                    val courseLessons = state.lessons.filter { it.courseId == c.id }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text(
                                "ID: ${c.id} • ${c.currency} ${c.price.toInt()} • ${courseModules.size} modules • ${courseLessons.size} lessons",
                                color = glass.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            "Broadcast" -> {
                item {
                    var annTitle by remember { mutableStateOf("") }
                    var annBody by remember { mutableStateOf("") }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Publish Global Announcement", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(annTitle, { annTitle = it }, "Announcement Title")
                            GlassTextField(annBody, { annBody = it }, "Message Content", singleLine = false)
                            PrismaticPillButton(
                                text = "Send to All Active Users",
                                icon = Icons.Rounded.Campaign,
                                onClick = {
                                    viewModel.publishAnnouncement(annTitle, annBody)
                                    annTitle = ""; annBody = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
