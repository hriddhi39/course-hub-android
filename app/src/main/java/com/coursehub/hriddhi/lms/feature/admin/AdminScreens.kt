package com.coursehub.hriddhi.lms.feature.admin

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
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
import com.coursehub.hriddhi.lms.data.repository.DocumentRepository
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdminUiState(
    val isLoading: Boolean = false,
    val isUploading: Boolean = false,
    val isSaving: Boolean = false,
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
    private val chatRepository: ChatRepository,
    private val studentRepository: StudentRepository,
    private val documentRepository: DocumentRepository
) : ViewModel() {

    val session = authRepository.sessionState
    val conversations: StateFlow<List<CachedConversationEntity>> = chatRepository.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        chatRepository.subscribeToAdminInbox()
        refreshAll(showToast = false)
    }

    private suspend fun syncLocalAppCaches() {
        val uid = session.value?.userId ?: return
        runCatching { studentRepository.refreshDashboardData(uid) }
        runCatching { documentRepository.refreshDocuments() }
    }

    fun refreshAll(showToast: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val studentsRes = adminRepository.getStudents()
            val courseBundleRes = adminRepository.getCoursesBundle()
            val enrollmentsRes = adminRepository.getEnrollments()
            val docsRes = adminRepository.getDocuments()
            chatRepository.refreshAdminConversations()
            syncLocalAppCaches()

            _uiState.update {
                it.copy(
                    isLoading = false,
                    students = studentsRes.getOrDefault(it.students),
                    courses = courseBundleRes.getOrNull()?.courses ?: it.courses,
                    modules = courseBundleRes.getOrNull()?.modules ?: it.modules,
                    lessons = courseBundleRes.getOrNull()?.lessons ?: it.lessons,
                    enrollments = enrollmentsRes.getOrDefault(it.enrollments),
                    documents = docsRes.getOrDefault(it.documents)
                )
            }
            if (showToast) {
                authRepository.emitToast("Admin data synced ✓")
            }
        }
    }

    fun createStudent(fullName: String, email: String, tempPassword: String, phone: String?) {
        if (fullName.isBlank() || email.isBlank() || tempPassword.length < 8) {
            _uiState.update { it.copy(error = "Provide name, email, and temp password (min 8 chars).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            adminRepository.createStudent(fullName, email, tempPassword, phone)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, feedback = "Student created with forced password change.") }
                    authRepository.emitToast("Student created ✓")
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun toggleSuspendStudent(userId: String, currentlySuspended: Boolean) {
        viewModelScope.launch {
            adminRepository.setStudentSuspended(userId, suspend = !currentlySuspended)
                .onSuccess {
                    val msg = if (currentlySuspended) "Student activated." else "Student suspended."
                    _uiState.update { it.copy(feedback = msg) }
                    authRepository.emitToast(msg)
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun terminateSessions(userId: String) {
        viewModelScope.launch {
            adminRepository.terminateUserSessions(userId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "All active sessions terminated.") }
                    authRepository.emitToast("Sessions terminated ✓")
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun resetPassword(userId: String, tempPassword: String) {
        if (tempPassword.length < 8) {
            _uiState.update { it.copy(error = "Temp password must be at least 8 characters.") }
            return
        }
        viewModelScope.launch {
            adminRepository.resetStudentPassword(userId, tempPassword)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Temporary password issued.") }
                    authRepository.emitToast("Temporary password issued ✓")
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun deleteStudent(userId: String) {
        viewModelScope.launch {
            adminRepository.deleteStudent(userId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Student account deleted.") }
                    authRepository.emitToast("Student deleted")
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun saveEnrollment(
        userId: String,
        courseId: String,
        status: String,
        isFreeGrant: Boolean,
        amountText: String,
        notes: String
    ) {
        if (userId.isBlank() || courseId.isBlank()) {
            _uiState.update { it.copy(error = "Select both a student and a course.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            adminRepository.saveEnrollment(
                AdminEnrollmentRequest(
                    userId = userId,
                    courseId = courseId,
                    status = status,
                    isFreeGrant = isFreeGrant,
                    amountRecorded = amountText.toDoubleOrNull() ?: 0.0,
                    verificationNotes = notes
                )
            ).onSuccess {
                _uiState.update { it.copy(isSaving = false, feedback = "Enrollment updated to ${status.uppercase()}.") }
                authRepository.emitToast("Enrollment ${status.uppercase()} ✓")
                refreshAll(showToast = false)
            }.onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun uploadThumbnail(uri: Uri, onUrlReady: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true) }
            adminRepository.uploadThumbnailImage(uri)
                .onSuccess { url ->
                    onUrlReady(url)
                    _uiState.update { it.copy(isUploading = false, feedback = "Thumbnail uploaded!") }
                    authRepository.emitToast("Thumbnail uploaded ✓")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isUploading = false, error = e.message ?: "Thumbnail upload failed.") }
                }
        }
    }

    fun saveCourse(
        title: String,
        subtitle: String,
        priceText: String,
        instructor: String,
        level: String,
        thumbnailUrl: String,
        description: String
    ) {
        if (title.isBlank()) {
            _uiState.update { it.copy(error = "Course title is required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.saveCourse(
                title = title,
                subtitle = subtitle,
                description = description,
                price = priceText.toDoubleOrNull() ?: 0.0,
                instructorName = instructor,
                level = level,
                thumbnailUrl = thumbnailUrl.ifBlank { null }
            ).onSuccess {
                _uiState.update { it.copy(isSaving = false, feedback = "Course published & synced everywhere!") }
                authRepository.emitToast("Course published ✓")
                refreshAll(showToast = false)
            }.onFailure { e ->
                _uiState.update { it.copy(isSaving = false, error = e.message) }
            }
        }
    }

    fun deleteCourse(courseId: String) {
        viewModelScope.launch {
            adminRepository.deleteCourse(courseId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Course deleted.") }
                    authRepository.emitToast("Course deleted")
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun addModule(courseId: String, title: String) {
        if (courseId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Select a course and enter module title.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            adminRepository.createModule(courseId, title, 0)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, feedback = "Module created.") }
                    authRepository.emitToast("Module created ✓")
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun addLesson(courseId: String, moduleId: String, title: String, youtubeUrl: String, isPreview: Boolean) {
        if (courseId.isBlank() || moduleId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Select course, module, and enter lesson title.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            adminRepository.createLesson(courseId, moduleId, title, youtubeUrl, isPreview)
                .onSuccess {
                    session.value?.userId?.let { uid ->
                        runCatching { studentRepository.refreshCourseCurriculum(uid, courseId) }
                    }
                    _uiState.update { it.copy(isSaving = false, feedback = "YouTube lesson added & synced!") }
                    authRepository.emitToast("YouTube lesson added ✓")
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun toggleLessonLock(lessonId: String, currentlyLocked: Boolean) {
        viewModelScope.launch {
            adminRepository.toggleLessonLock(lessonId, !currentlyLocked)
                .onSuccess {
                    val msg = if (currentlyLocked) "Lesson unlocked." else "Lesson locked."
                    _uiState.update { it.copy(feedback = msg) }
                    authRepository.emitToast(msg)
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun uploadDocument(
        uri: Uri,
        fileName: String,
        courseId: String,
        title: String,
        category: String,
        allowDownload: Boolean
    ) {
        if (courseId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Select a course and enter document title.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, error = null) }
            adminRepository.uploadDocument(uri, fileName, courseId, title, category, allowDownload)
                .onSuccess {
                    _uiState.update { it.copy(isUploading = false, feedback = "Document uploaded to Protected Vault!") }
                    authRepository.emitToast("Document uploaded ✓")
                    refreshAll(showToast = false)
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isUploading = false, error = e.message ?: "Document upload failed.") }
                }
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            adminRepository.deleteDocument(docId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Document removed from vault.") }
                    authRepository.emitToast("Document deleted")
                    refreshAll(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun publishAnnouncement(title: String, content: String, targetScope: String, courseId: String?) {
        if (title.isBlank() || content.isBlank()) {
            _uiState.update { it.copy(error = "Enter announcement title and content.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            adminRepository.publishAnnouncement(title, content, targetScope, courseId)
                .onSuccess { count ->
                    _uiState.update { it.copy(isSaving = false, feedback = "Announcement broadcast to $count users.") }
                    authRepository.emitToast("Broadcast sent to $count users ✓")
                    syncLocalAppCaches()
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(feedback = null, error = null) }
    }
}

@Composable
fun AdminControlCenterScreen(
    initialTab: String = "Analytics",
    onOpenConversation: (String, String) -> Unit,
    onOpenSuperAdmin: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel()
) {
    // Admins are allowed to take screenshots
    SecureScreenEffect(enabled = false)

    val context = LocalContext.current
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

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val tabs = listOf("Analytics", "Students", "Enrollments", "Courses & Videos", "PDF & DOCX Vault", "Inbox", "Announcements")
    val totalUnread = conversations.sumOf { it.unreadByAdmin }

    var resetTargetStudent by remember { mutableStateOf<AdminStudentDto?>(null) }
    var resetTempPass by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().imePadding()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "REAL-TIME CONTROL CENTER",
                        style = MaterialTheme.typography.labelMedium,
                        color = CourseHubPalette.AuroraAmber
                    )
                    Text("Course Hub Admin", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (session?.isSuperAdmin == true) {
                        GlassBadge(
                            text = "Roles & Settings",
                            color = CourseHubPalette.AuroraViolet,
                            modifier = Modifier.clickable { onOpenSuperAdmin() }
                        )
                    }
                    AnimatedRefreshButton(
                        isRefreshing = state.isLoading,
                        onClick = { viewModel.refreshAll(showToast = true) }
                    )
                }
            }
        }

        if (state.isLoading) {
            item {
                LinearProgressIndicator(
                    color = CourseHubPalette.AuroraAqua,
                    trackColor = glass.glassBorder,
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp))
                )
            }
        }

        item {
            PrismaticPillButton(
                text = "+ Grant Manual Enrollment",
                icon = Icons.Rounded.Key,
                onClick = { activeTab = "Enrollments" },
                modifier = Modifier.fillMaxWidth()
            )
        }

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
            "Analytics" -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassCard(
                            onClick = { activeTab = "Students" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Total Students", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraAqua, modifier = Modifier.size(15.dp))
                                }
                                Text("${state.students.size}", color = CourseHubPalette.AuroraAqua, style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    "${state.students.count { it.status == "active" }} active • ${state.students.count { it.status == "suspended" }} suspended",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                        LiquidGlassCard(
                            onClick = { activeTab = "Courses & Videos" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Published Courses", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraLime, modifier = Modifier.size(15.dp))
                                }
                                Text("${state.courses.size}", color = CourseHubPalette.AuroraLime, style = MaterialTheme.typography.headlineMedium)
                                Text("${state.lessons.size} lessons", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassCard(
                            onClick = { activeTab = "Enrollments" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Active Enrollments", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraViolet, modifier = Modifier.size(15.dp))
                                }
                                Text(
                                    "${state.enrollments.count { it.status == "active" }}",
                                    color = CourseHubPalette.AuroraViolet,
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text("Verified seats", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                        }
                        LiquidGlassCard(
                            onClick = { activeTab = "Inbox" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Unread Chats", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(15.dp))
                                }
                                Text("$totalUnread", color = CourseHubPalette.AuroraCoral, style = MaterialTheme.typography.headlineMedium)
                                Text("${conversations.size} open threads", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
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
                                    Text("Enrollment Growth Trajectory", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text("Live verified student access", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                }
                                GlassBadge("Live DB", CourseHubPalette.AuroraAmber)
                            }
                            val activeCount = state.enrollments.count { it.status == "active" }.coerceAtLeast(1).toFloat()
                            EnrollmentGrowthLineChart(
                                points = listOf(0.2f, activeCount * 0.6f, activeCount * 0.45f, activeCount * 1.1f, activeCount)
                            )
                        }
                    }
                }
            }

            "Students" -> {
                item {
                    var fullName by remember { mutableStateOf("") }
                    var email by remember { mutableStateOf("") }
                    var phone by remember { mutableStateOf("") }
                    var tempPass by remember { mutableStateOf("") }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create Student Account", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(fullName, { fullName = it }, "Full Name")
                            GlassTextField(email, { email = it }, "Email")
                            GlassTextField(phone, { phone = it }, "Phone (optional)")
                            GlassTextField(tempPass, { tempPass = it }, "Temp Password (min 8 chars)", isPassword = true)
                            PearlPrimaryButton(
                                text = "Create Student",
                                loading = state.isSaving,
                                onClick = {
                                    viewModel.createStudent(fullName, email, tempPass, phone)
                                    fullName = ""; email = ""; phone = ""; tempPass = ""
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
                                    Text("${st.email} • ${st.activeCoursesCount} courses", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                }
                                GlassBadge(
                                    st.status.uppercase(),
                                    if (suspended) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                item {
                                    TextButton(onClick = { viewModel.toggleSuspendStudent(st.id, suspended) }) {
                                        Text(
                                            if (suspended) "Activate" else "Suspend",
                                            color = if (suspended) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraCoral
                                        )
                                    }
                                }
                                item {
                                    TextButton(onClick = { resetTargetStudent = st; resetTempPass = "" }) {
                                        Text("Reset Pass", color = CourseHubPalette.AuroraAqua)
                                    }
                                }
                                item {
                                    TextButton(onClick = { viewModel.terminateSessions(st.id) }) {
                                        Text("Kill Sessions", color = CourseHubPalette.AuroraAmber)
                                    }
                                }
                                if (session?.isSuperAdmin == true) {
                                    item {
                                        TextButton(onClick = { viewModel.deleteStudent(st.id) }) {
                                            Text("Delete", color = CourseHubPalette.AuroraCoral)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Enrollments" -> {
                item {
                    var selectedStudent by remember(state.students) { mutableStateOf(state.students.firstOrNull()) }
                    var selectedCourse by remember(state.courses) { mutableStateOf(state.courses.firstOrNull()) }
                    var isFreeGrant by remember { mutableStateOf(false) }
                    var amountText by remember { mutableStateOf("0") }
                    var notes by remember { mutableStateOf("") }

                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Grant / Revoke Manual Enrollment", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassDropdownSelector(
                                label = "Select Student",
                                items = state.students,
                                selectedItem = selectedStudent,
                                itemLabel = { "${it.fullName.ifBlank { "Student" }} (${it.email})" },
                                onSelect = { selectedStudent = it }
                            )
                            GlassDropdownSelector(
                                label = "Select Course",
                                items = state.courses,
                                selectedItem = selectedCourse,
                                itemLabel = { "${it.title} (${it.currency} ${it.price.toInt()})" },
                                onSelect = { selectedCourse = it }
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Free Grant (Scholarship)", color = glass.textPrimary)
                                Switch(checked = isFreeGrant, onCheckedChange = { isFreeGrant = it })
                            }
                            if (!isFreeGrant) {
                                GlassTextField(amountText, { amountText = it }, "Amount Recorded (BDT)")
                            }
                            GlassTextField(notes, { notes = it }, "Verification Notes (e.g. Verified via chat)")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PearlPrimaryButton(
                                    text = "Grant Active",
                                    loading = state.isSaving,
                                    onClick = {
                                        viewModel.saveEnrollment(
                                            userId = selectedStudent?.id.orEmpty(),
                                            courseId = selectedCourse?.id.orEmpty(),
                                            status = "active",
                                            isFreeGrant = isFreeGrant,
                                            amountText = if (isFreeGrant) "0" else amountText,
                                            notes = notes
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        viewModel.saveEnrollment(
                                            userId = selectedStudent?.id.orEmpty(),
                                            courseId = selectedCourse?.id.orEmpty(),
                                            status = "revoked",
                                            isFreeGrant = false,
                                            amountText = "0",
                                            notes = notes
                                        )
                                    },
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

            "Courses & Videos" -> {
                item {
                    var title by remember { mutableStateOf("") }
                    var subtitle by remember { mutableStateOf("") }
                    var price by remember { mutableStateOf("0") }
                    var instructor by remember { mutableStateOf("Course Hub Faculty") }
                    var level by remember { mutableStateOf("beginner") }
                    var thumbUrl by remember { mutableStateOf("") }
                    var desc by remember { mutableStateOf("") }

                    val thumbPicker = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.PickVisualMedia()
                    ) { uri ->
                        if (uri != null) {
                            viewModel.uploadThumbnail(uri) { uploadedUrl -> thumbUrl = uploadedUrl }
                        }
                    }

                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create & Publish Course", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassTextField(title, { title = it }, "Course Title")
                            GlassTextField(subtitle, { subtitle = it }, "Subtitle (optional)")
                            GlassTextField(price, { price = it }, "Price (BDT)")
                            GlassTextField(instructor, { instructor = it }, "Instructor Name")
                            GlassDropdownSelector(
                                label = "Difficulty Level",
                                items = listOf("beginner", "intermediate", "advanced"),
                                selectedItem = level,
                                itemLabel = { it.uppercase() },
                                onSelect = { level = it }
                            )
                            GlassTextField(thumbUrl, { thumbUrl = it }, "Thumbnail URL (or upload below)")
                            OutlinedButton(
                                enabled = !state.isUploading,
                                onClick = {
                                    thumbPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = CourseHubPalette.AuroraAqua)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (state.isUploading) "Uploading Thumbnail..." else "Upload Course Thumbnail Image",
                                    color = CourseHubPalette.AuroraAqua
                                )
                            }
                            GlassTextField(desc, { desc = it }, "Description", singleLine = false)
                            PearlPrimaryButton(
                                text = "Publish Course",
                                loading = state.isSaving,
                                onClick = {
                                    viewModel.saveCourse(title, subtitle, price, instructor, level, thumbUrl, desc)
                                    title = ""; subtitle = ""; desc = ""; thumbUrl = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item {
                    var selectedCourse by remember(state.courses) { mutableStateOf(state.courses.firstOrNull()) }
                    var moduleTitle by remember { mutableStateOf("") }
                    val courseModules = remember(state.modules, selectedCourse) {
                        state.modules.filter { it.courseId == selectedCourse?.id }
                    }
                    var selectedModule by remember(courseModules) { mutableStateOf(courseModules.firstOrNull()) }
                    var lessonTitle by remember { mutableStateOf("") }
                    var ytUrl by remember { mutableStateOf("") }
                    var isPreview by remember { mutableStateOf(false) }

                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Add Module & YouTube Unlisted Lesson", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassDropdownSelector(
                                label = "Target Course",
                                items = state.courses,
                                selectedItem = selectedCourse,
                                itemLabel = { it.title },
                                onSelect = { selectedCourse = it }
                            )
                            GlassTextField(moduleTitle, { moduleTitle = it }, "New Module Title")
                            PrismaticPillButton(
                                text = "Add Module",
                                loading = state.isSaving,
                                onClick = {
                                    viewModel.addModule(selectedCourse?.id.orEmpty(), moduleTitle)
                                    moduleTitle = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            HorizontalDivider(color = glass.glassBorder)
                            GlassDropdownSelector(
                                label = "Target Module",
                                items = courseModules,
                                selectedItem = selectedModule,
                                itemLabel = { it.title },
                                onSelect = { selectedModule = it }
                            )
                            GlassTextField(lessonTitle, { lessonTitle = it }, "Lesson Title")
                            GlassTextField(ytUrl, { ytUrl = it }, "YouTube Unlisted URL")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Free Preview Lesson", color = glass.textPrimary)
                                Switch(checked = isPreview, onCheckedChange = { isPreview = it })
                            }
                            PearlPrimaryButton(
                                text = "Add YouTube Lesson",
                                loading = state.isSaving,
                                onClick = {
                                    viewModel.addLesson(
                                        courseId = selectedCourse?.id.orEmpty(),
                                        moduleId = selectedModule?.id.orEmpty(),
                                        title = lessonTitle,
                                        youtubeUrl = ytUrl,
                                        isPreview = isPreview
                                    )
                                    lessonTitle = ""; ytUrl = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                items(state.courses, key = { it.id }) { c ->
                    val courseLessons = state.lessons.filter { it.courseId == c.id }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(c.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.deleteCourse(c.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete course", tint = CourseHubPalette.AuroraCoral)
                                }
                            }
                            Text("${c.currency} ${c.price.toInt()} • ${courseLessons.size} lessons", color = glass.textSecondary, style = MaterialTheme.typography.bodyMedium)
                            courseLessons.take(6).forEach { l ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "• ${l.title}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { viewModel.toggleLessonLock(l.id, l.isLocked) }) {
                                        Text(
                                            if (l.isLocked) "Unlock" else "Lock",
                                            color = if (l.isLocked) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraAmber
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "PDF & DOCX Vault" -> {
                item {
                    var selectedCourse by remember(state.courses) { mutableStateOf(state.courses.firstOrNull()) }
                    var docTitle by remember { mutableStateOf("") }
                    var category by remember { mutableStateOf("Lecture Notes") }
                    var allowDownload by remember { mutableStateOf(false) }
                    var pickedUri by remember { mutableStateOf<Uri?>(null) }
                    var pickedFileName by remember { mutableStateOf("") }

                    val docPicker = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            pickedUri = uri
                            var name = "document.pdf"
                            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (cursor.moveToFirst() && idx >= 0) {
                                    name = cursor.getString(idx) ?: name
                                }
                            }
                            pickedFileName = name
                            if (docTitle.isBlank()) docTitle = name.substringBeforeLast(".")
                        }
                    }

                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Upload Protected PDF / DOCX", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassDropdownSelector(
                                label = "Target Course",
                                items = state.courses,
                                selectedItem = selectedCourse,
                                itemLabel = { it.title },
                                onSelect = { selectedCourse = it }
                            )
                            GlassTextField(docTitle, { docTitle = it }, "Document Title")
                            GlassTextField(category, { category = it }, "Category (e.g. Lecture Notes, Sheet)")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow Offline In-App Cache", color = glass.textPrimary)
                                Switch(checked = allowDownload, onCheckedChange = { allowDownload = it })
                            }
                            OutlinedButton(
                                onClick = {
                                    docPicker.launch(
                                        arrayOf(
                                            "application/pdf",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = CourseHubPalette.AuroraAqua)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    pickedFileName.ifBlank { "Choose PDF or DOCX from Phone" },
                                    color = CourseHubPalette.AuroraAqua,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PearlPrimaryButton(
                                text = if (state.isUploading) "Uploading..." else "Upload to Vault",
                                loading = state.isUploading,
                                enabled = pickedUri != null && selectedCourse != null,
                                onClick = {
                                    val uri = pickedUri ?: return@PearlPrimaryButton
                                    viewModel.uploadDocument(
                                        uri = uri,
                                        fileName = pickedFileName.ifBlank { "document.pdf" },
                                        courseId = selectedCourse?.id.orEmpty(),
                                        title = docTitle,
                                        category = category,
                                        allowDownload = allowDownload
                                    )
                                    pickedUri = null; pickedFileName = ""; docTitle = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(state.documents, key = { it.id }) { doc ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text("${doc.fileType.uppercase()} • ${doc.category}", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                            IconButton(onClick = { viewModel.deleteDocument(doc.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete document", tint = CourseHubPalette.AuroraCoral)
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

            "Announcements" -> {
                item {
                    var annTitle by remember { mutableStateOf("") }
                    var annBody by remember { mutableStateOf("") }
                    var targetCourse by remember { mutableStateOf<CourseDto?>(null) }

                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Publish Announcement", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            GlassDropdownSelector(
                                label = "Target Audience",
                                items = listOf<CourseDto?>(null) + state.courses,
                                selectedItem = targetCourse,
                                itemLabel = { it?.title ?: "All Active Users (Global)" },
                                onSelect = { targetCourse = it }
                            )
                            GlassTextField(annTitle, { annTitle = it }, "Announcement Title")
                            GlassTextField(annBody, { annBody = it }, "Message Content", singleLine = false)
                            PearlPrimaryButton(
                                text = "Broadcast Announcement",
                                loading = state.isSaving,
                                icon = Icons.Rounded.Campaign,
                                onClick = {
                                    viewModel.publishAnnouncement(
                                        title = annTitle,
                                        content = annBody,
                                        targetScope = if (targetCourse == null) "all" else "course",
                                        courseId = targetCourse?.id
                                    )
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

    resetTargetStudent?.let { st ->
        AlertDialog(
            onDismissRequest = { resetTargetStudent = null },
            title = { Text("Reset Password • ${st.fullName.ifBlank { st.email }}") },
            text = {
                GlassTextField(
                    value = resetTempPass,
                    onValueChange = { resetTempPass = it },
                    label = "New Temp Password (min 8 chars)",
                    isPassword = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.resetPassword(st.id, resetTempPass)
                    resetTargetStudent = null
                }) { Text("Issue Temp Password") }
            },
            dismissButton = {
                TextButton(onClick = { resetTargetStudent = null }) { Text("Cancel") }
            }
        )
    }
}
