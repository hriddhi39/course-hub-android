package com.coursehub.hriddhi.lms.feature.admin

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.database.CachedConversationEntity
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.data.model.*
import com.coursehub.hriddhi.lms.data.repository.AdminRepository
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.ChatRepository
import com.coursehub.hriddhi.lms.data.repository.DocumentRepository
import com.coursehub.hriddhi.lms.data.repository.PresenceRepository
import com.coursehub.hriddhi.lms.data.repository.PresenceTimeFormatter
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class AdminUiState(
    val isLoading: Boolean = false,
    val isRefreshingCourses: Boolean = false,
    val isRefreshingDocs: Boolean = false,
    val isRefreshingLive: Boolean = false,
    val isUploading: Boolean = false,
    val isSaving: Boolean = false,
    val students: List<AdminStudentDto> = emptyList(),
    val courses: List<CourseDto> = emptyList(),
    val subjects: List<CourseSubjectDto> = emptyList(),
    val modules: List<CourseModuleDto> = emptyList(),
    val lessons: List<LessonDto> = emptyList(),
    val enrollments: List<EnrollmentDto> = emptyList(),
    val documents: List<DocumentDto> = emptyList(),
    val liveActivities: List<StudentLiveActivityDto> = emptyList(),
    val feedback: String? = null,
    val error: String? = null
)

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val adminRepository: AdminRepository,
    private val chatRepository: ChatRepository,
    private val studentRepository: StudentRepository,
    private val documentRepository: DocumentRepository,
    private val presenceRepository: PresenceRepository
) : ViewModel() {

    val session = authRepository.sessionState
    val conversations: StateFlow<List<CachedConversationEntity>> = chatRepository.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        if (session.value?.canAccessInbox == true) {
            chatRepository.subscribeToAdminInbox()
        }
        refreshAll(showToast = false)
    }

    private fun syncLocalAppCachesInBackground() {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            coroutineScope {
                launch { runCatching { studentRepository.refreshDashboardData(uid) } }
                launch { runCatching { documentRepository.refreshDocuments(userId = uid, isAdminOverride = session.value?.isAdmin) } }
            }
        }
    }

    fun refreshAll(showToast: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val s = session.value
            coroutineScope {
                val studentsDef = async {
                    if (s?.canViewStudents == true || s?.canViewAnalytics == true || s?.canEditEnrollments == true) {
                        adminRepository.getStudents()
                    } else null
                }
                val courseBundleDef = async {
                    if (s?.canManageCourses == true || s?.canViewAnalytics == true || s?.canViewEnrollments == true || s?.canPublishAnnouncements == true) {
                        adminRepository.getCoursesBundle()
                    } else null
                }
                val enrollmentsDef = async {
                    if (s?.canViewEnrollments == true || s?.canViewAnalytics == true) {
                        adminRepository.getEnrollments()
                    } else null
                }
                val docsDef = async {
                    if (s?.canManageDocuments == true || s?.canManageCourses == true) {
                        adminRepository.getDocuments()
                    } else null
                }
                val liveDef = async {
                    if (s?.canViewLiveActivity == true) {
                        presenceRepository.fetchAllLiveActivities()
                    } else null
                }
                val inboxDef = async {
                    if (s?.canAccessInbox == true) {
                        runCatching { chatRepository.refreshAdminConversations() }
                    }
                }

                val studentsRes = studentsDef.await()
                val courseBundleRes = courseBundleDef.await()
                val enrollmentsRes = enrollmentsDef.await()
                val docsRes = docsDef.await()
                val liveRes = liveDef.await()
                inboxDef.await()

                val syncError = studentsRes?.exceptionOrNull()?.message
                    ?: enrollmentsRes?.exceptionOrNull()?.message
                    ?: courseBundleRes?.exceptionOrNull()?.message

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        students = studentsRes?.getOrDefault(it.students) ?: it.students,
                        courses = courseBundleRes?.getOrNull()?.courses ?: it.courses,
                        subjects = courseBundleRes?.getOrNull()?.subjects ?: it.subjects,
                        modules = courseBundleRes?.getOrNull()?.modules ?: it.modules,
                        lessons = courseBundleRes?.getOrNull()?.lessons ?: it.lessons,
                        enrollments = enrollmentsRes?.getOrDefault(it.enrollments) ?: it.enrollments,
                        documents = docsRes?.getOrDefault(it.documents) ?: it.documents,
                        liveActivities = liveRes?.getOrDefault(it.liveActivities) ?: it.liveActivities,
                        error = syncError
                    )
                }
            }
            syncLocalAppCachesInBackground()
            if (showToast) {
                authRepository.emitToast("Admin data synced ✓")
            }
        }
    }

    fun refreshCoursesOnly(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingCourses = true, error = null) }
            val bundleRes = adminRepository.getCoursesBundle()
            _uiState.update {
                val bundle = bundleRes.getOrNull()
                it.copy(
                    isRefreshingCourses = false,
                    courses = bundle?.courses ?: it.courses,
                    subjects = bundle?.subjects ?: it.subjects,
                    modules = bundle?.modules ?: it.modules,
                    lessons = bundle?.lessons ?: it.lessons
                )
            }
            syncLocalAppCachesInBackground()
            if (showToast) {
                bundleRes
                    .onSuccess { authRepository.emitToast("Courses synced ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
    }

    fun refreshDocumentsOnly(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingDocs = true, error = null) }
            val docsRes = adminRepository.getDocuments()
            _uiState.update {
                it.copy(
                    isRefreshingDocs = false,
                    documents = docsRes.getOrDefault(it.documents)
                )
            }
            viewModelScope.launch { runCatching { documentRepository.refreshDocuments(userId = session.value?.userId, isAdminOverride = session.value?.isAdmin) } }
            if (showToast) {
                docsRes
                    .onSuccess { authRepository.emitToast("Documents synced ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
    }

    fun refreshStudentsOnly() {
        viewModelScope.launch {
            adminRepository.getStudents().onSuccess { list ->
                _uiState.update { it.copy(students = list) }
            }
        }
    }

    fun refreshEnrollmentsOnly() {
        viewModelScope.launch {
            adminRepository.getEnrollments().onSuccess { list ->
                _uiState.update { it.copy(enrollments = list) }
            }
            syncLocalAppCachesInBackground()
        }
    }

    fun refreshLiveActivityOnly(showToast: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingLive = true) }
            val res = presenceRepository.fetchAllLiveActivities()
            _uiState.update {
                it.copy(
                    isRefreshingLive = false,
                    liveActivities = res.getOrDefault(it.liveActivities)
                )
            }
            if (showToast) {
                res.onSuccess { authRepository.emitToast("Live activity refreshed ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
    }

    fun createStudent(
        fullName: String,
        email: String,
        tempPassword: String,
        phone: String?,
        onSuccess: () -> Unit = {}
    ) {
        if (fullName.isBlank() || email.isBlank() || tempPassword.length < 8) {
            _uiState.update { it.copy(error = "Provide name, email, and temp password (min 8 chars).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.createStudent(fullName, email, tempPassword, phone)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, feedback = "Student created with forced password change.") }
                    authRepository.emitToast("Student created ✓")
                    onSuccess()
                    refreshStudentsOnly()
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun toggleSuspendStudent(userId: String, currentlySuspended: Boolean) {
        val nextStatus = if (currentlySuspended) "active" else "suspended"
        _uiState.update { st ->
            st.copy(students = st.students.map { if (it.id == userId) it.copy(status = nextStatus) else it })
        }
        viewModelScope.launch {
            adminRepository.setStudentSuspended(userId, suspend = !currentlySuspended)
                .onSuccess {
                    val msg = if (currentlySuspended) "Student activated." else "Student suspended."
                    _uiState.update { it.copy(feedback = msg) }
                    authRepository.emitToast(msg)
                }
                .onFailure { e ->
                    _uiState.update { it.copy(error = e.message) }
                    refreshStudentsOnly()
                }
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
        val previous = _uiState.value.students
        _uiState.update { it.copy(students = it.students.filterNot { s -> s.id == userId }) }
        viewModelScope.launch {
            adminRepository.deleteStudent(userId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Student account deleted.") }
                    authRepository.emitToast("Student deleted")
                }
                .onFailure { e ->
                    _uiState.update { it.copy(students = previous, error = e.message) }
                }
        }
    }

    fun updateUserRole(userId: String, role: String, mode: String) {
        if (userId.isBlank() || role.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.updateUserRole(userId, role, mode)
                .onSuccess {
                    val msg = if (mode == "remove") "Role '$role' removed." else "Role '$role' assigned."
                    _uiState.update { it.copy(isSaving = false, feedback = msg) }
                    authRepository.emitToast(msg)
                    refreshAll()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isSaving = false, error = e.message ?: "Role update failed") }
                }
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
            _uiState.update { it.copy(isSaving = true, error = null) }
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
                refreshEnrollmentsOnly()
            }.onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun uploadThumbnail(uri: Uri, onUrlReady: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, error = null) }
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
        courseId: String? = null,
        title: String,
        subtitle: String,
        priceText: String,
        instructor: String,
        level: String,
        thumbnailUrl: String,
        description: String,
        structureType: String = "single_subject",
        isFree: Boolean = false,
        publicationStatus: String = "published",
        createDefaultChapter: Boolean = true,
        onSuccess: () -> Unit = {}
    ) {
        if (title.isBlank()) {
            _uiState.update { it.copy(error = "Course title is required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.saveCourse(
                id = courseId,
                title = title,
                subtitle = subtitle,
                description = description,
                price = priceText.toDoubleOrNull() ?: 0.0,
                instructorName = instructor,
                level = level,
                thumbnailUrl = thumbnailUrl.ifBlank { null },
                structureType = structureType,
                isFree = isFree,
                publicationStatus = publicationStatus
            ).onSuccess { createdId ->
                if (courseId == null && createDefaultChapter && structureType == "single_subject" && !createdId.isNullOrBlank()) {
                    runCatching { adminRepository.createModule(createdId, "General / All Classes", 0, null) }
                }
                val msg = if (courseId == null) "Course published ✓" else "Course updated ✓"
                _uiState.update { it.copy(isSaving = false, feedback = msg) }
                authRepository.emitToast(msg)
                onSuccess()
                refreshCoursesOnly(showToast = false)
            }.onFailure { e ->
                _uiState.update { it.copy(isSaving = false, error = e.message) }
            }
        }
    }

    fun toggleCourseFree(courseId: String, nextIsFree: Boolean) {
        val prev = _uiState.value.courses
        _uiState.update { st ->
            st.copy(courses = st.courses.map { if (it.id == courseId) it.copy(isFree = nextIsFree) else it })
        }
        viewModelScope.launch {
            adminRepository.toggleCourseFree(courseId, nextIsFree)
                .onSuccess {
                    val msg = if (nextIsFree) "Course set to FREE ✓" else "Course set to PAID ✓"
                    _uiState.update { it.copy(feedback = msg) }
                    authRepository.emitToast(msg)
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(courses = prev, error = e.message) }
                }
        }
    }

    fun toggleCourseVisibility(courseId: String, nextStatus: String) {
        val prev = _uiState.value.courses
        _uiState.update { st ->
            st.copy(courses = st.courses.map { if (it.id == courseId) it.copy(publicationStatus = nextStatus) else it })
        }
        viewModelScope.launch {
            adminRepository.toggleCourseVisibility(courseId, nextStatus)
                .onSuccess {
                    val msg = if (nextStatus == "draft") "Course hidden ✓" else "Course visible ✓"
                    _uiState.update { it.copy(feedback = msg) }
                    authRepository.emitToast(msg)
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(courses = prev, error = e.message) }
                }
        }
    }

    fun deleteCourse(courseId: String) {
        val prev = _uiState.value
        // Instant optimistic removal from Admin UI
        _uiState.update { st ->
            st.copy(
                courses = st.courses.filterNot { it.id == courseId },
                subjects = st.subjects.filterNot { it.courseId == courseId },
                modules = st.modules.filterNot { it.courseId == courseId },
                lessons = st.lessons.filterNot { it.courseId == courseId },
                documents = st.documents.filterNot { it.courseId == courseId },
                enrollments = st.enrollments.filterNot { it.courseId == courseId }
            )
        }
        viewModelScope.launch {
            adminRepository.deleteCourse(courseId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Course deleted.") }
                    authRepository.emitToast("Course deleted ✓")
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            courses = prev.courses,
                            subjects = prev.subjects,
                            modules = prev.modules,
                            lessons = prev.lessons,
                            documents = prev.documents,
                            enrollments = prev.enrollments,
                            error = e.message
                        )
                    }
                }
        }
    }

    fun addSubject(courseId: String, title: String, onSuccess: () -> Unit = {}) {
        if (courseId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Enter a subject title (e.g. Physics, Chemistry).") }
            return
        }
        val nextOrder = _uiState.value.subjects.count { it.courseId == courseId }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.createSubject(courseId, title, nextOrder)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, feedback = "Subject created.") }
                    authRepository.emitToast("Subject added ✓")
                    onSuccess()
                    refreshCoursesOnly(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun updateSubject(subjectId: String, title: String, onSuccess: () -> Unit = {}) {
        if (subjectId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Subject title cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.updateSubject(subjectId, title)
                .onSuccess {
                    _uiState.update { st ->
                        st.copy(
                            isSaving = false,
                            subjects = st.subjects.map { if (it.id == subjectId) it.copy(title = title.trim()) else it },
                            feedback = "Subject renamed."
                        )
                    }
                    authRepository.emitToast("Subject updated ✓")
                    onSuccess()
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun deleteSubject(subjectId: String) {
        val prevSubjects = _uiState.value.subjects
        val prevModules = _uiState.value.modules
        val removedModuleIds = prevModules.filter { it.subjectId == subjectId }.map { it.id }.toSet()
        val prevLessons = _uiState.value.lessons
        _uiState.update { st ->
            st.copy(
                subjects = st.subjects.filterNot { it.id == subjectId },
                modules = st.modules.filterNot { it.subjectId == subjectId },
                lessons = st.lessons.filterNot { it.moduleId in removedModuleIds }
            )
        }
        viewModelScope.launch {
            adminRepository.deleteSubject(subjectId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Subject deleted.") }
                    authRepository.emitToast("Subject deleted ✓")
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(subjects = prevSubjects, modules = prevModules, lessons = prevLessons, error = e.message)
                    }
                }
        }
    }

    fun addModule(
        courseId: String,
        title: String,
        subjectId: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (courseId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Enter a chapter/topic title.") }
            return
        }
        val nextOrder = _uiState.value.modules.count { it.courseId == courseId && it.subjectId == subjectId }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.createModule(courseId, title, nextOrder, subjectId)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, feedback = "Chapter created.") }
                    authRepository.emitToast("Chapter added ✓")
                    onSuccess()
                    refreshCoursesOnly(showToast = false)
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun updateModule(moduleId: String, title: String, onSuccess: () -> Unit = {}) {
        if (moduleId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Chapter title cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.updateModule(moduleId, title)
                .onSuccess {
                    _uiState.update { st ->
                        st.copy(
                            isSaving = false,
                            modules = st.modules.map { if (it.id == moduleId) it.copy(title = title.trim()) else it },
                            feedback = "Chapter renamed."
                        )
                    }
                    authRepository.emitToast("Chapter updated ✓")
                    onSuccess()
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e -> _uiState.update { it.copy(isSaving = false, error = e.message) } }
        }
    }

    fun deleteModule(moduleId: String) {
        val prevModules = _uiState.value.modules
        val prevLessons = _uiState.value.lessons
        _uiState.update { st ->
            st.copy(
                modules = st.modules.filterNot { it.id == moduleId },
                lessons = st.lessons.filterNot { it.moduleId == moduleId }
            )
        }
        viewModelScope.launch {
            adminRepository.deleteModule(moduleId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Chapter deleted.") }
                    authRepository.emitToast("Chapter deleted ✓")
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(modules = prevModules, lessons = prevLessons, error = e.message) }
                }
        }
    }

    fun addLesson(
        courseId: String,
        moduleId: String,
        title: String,
        youtubeUrl: String,
        isPreview: Boolean,
        description: String? = null,
        slideUrl: String? = null,
        slideTitle: String? = null,
        slidePdfUri: Uri? = null,
        slidePdfName: String = "",
        chapterTitle: String = "Lecture Notes",
        onSuccess: () -> Unit = {}
    ) {
        if (courseId.isBlank() || moduleId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Enter a lecture title.") }
            return
        }
        val nextOrder = _uiState.value.lessons.count { it.moduleId == moduleId }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            var attachedDocId: String? = null
            if (slidePdfUri != null) {
                val docTitle = slideTitle?.trim()?.ifBlank { null } ?: "$title — Slide"
                val uploadRes = adminRepository.uploadDocumentAndReturnId(
                    uri = slidePdfUri,
                    fileName = slidePdfName.ifBlank { "slide.pdf" },
                    courseId = courseId,
                    title = docTitle,
                    category = chapterTitle
                )
                if (uploadRes.isFailure) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = uploadRes.exceptionOrNull()?.message ?: "Slide PDF upload failed."
                        )
                    }
                    return@launch
                }
                attachedDocId = uploadRes.getOrNull()
            }
            adminRepository.createLesson(
                courseId = courseId,
                moduleId = moduleId,
                title = title,
                youtubeUrl = youtubeUrl,
                isPreview = isPreview,
                sortOrder = nextOrder,
                description = description,
                slideUrl = slideUrl,
                slideTitle = slideTitle,
                documentId = attachedDocId
            ).onSuccess {
                _uiState.update { it.copy(isSaving = false, feedback = "Lecture saved ✓") }
                authRepository.emitToast("Lecture saved ✓")
                onSuccess()
                refreshCoursesOnly(showToast = false)
                session.value?.userId?.let { uid ->
                    viewModelScope.launch { runCatching { studentRepository.refreshCourseCurriculum(uid, courseId) } }
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isSaving = false, error = e.message) }
            }
        }
    }

    fun updateLesson(
        courseId: String,
        lessonId: String,
        title: String,
        youtubeUrl: String,
        isPreview: Boolean,
        description: String? = null,
        slideUrl: String? = null,
        slideTitle: String? = null,
        existingDocumentId: String? = null,
        slidePdfUri: Uri? = null,
        slidePdfName: String = "",
        chapterTitle: String = "Lecture Notes",
        onSuccess: () -> Unit = {}
    ) {
        if (lessonId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Lecture title cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            var attachedDocId: String? = existingDocumentId
            if (slidePdfUri != null) {
                val docTitle = slideTitle?.trim()?.ifBlank { null } ?: "$title — Slide"
                val uploadRes = adminRepository.uploadDocumentAndReturnId(
                    uri = slidePdfUri,
                    fileName = slidePdfName.ifBlank { "slide.pdf" },
                    courseId = courseId,
                    title = docTitle,
                    category = chapterTitle
                )
                if (uploadRes.isFailure) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = uploadRes.exceptionOrNull()?.message ?: "Slide PDF upload failed."
                        )
                    }
                    return@launch
                }
                attachedDocId = uploadRes.getOrNull()
            }
            adminRepository.updateLesson(
                lessonId = lessonId,
                title = title,
                youtubeUrl = youtubeUrl,
                isPreview = isPreview,
                description = description,
                slideUrl = slideUrl,
                slideTitle = slideTitle,
                documentId = attachedDocId
            ).onSuccess {
                _uiState.update { it.copy(isSaving = false, feedback = "Lecture updated ✓") }
                authRepository.emitToast("Lecture updated ✓")
                onSuccess()
                refreshCoursesOnly(showToast = false)
                session.value?.userId?.let { uid ->
                    viewModelScope.launch { runCatching { studentRepository.refreshCourseCurriculum(uid, courseId) } }
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isSaving = false, error = e.message) }
            }
        }
    }

    fun deleteLesson(courseId: String, lessonId: String) {
        val prevLessons = _uiState.value.lessons
        _uiState.update { st -> st.copy(lessons = st.lessons.filterNot { it.id == lessonId }) }
        viewModelScope.launch {
            adminRepository.deleteLesson(lessonId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Lesson deleted.") }
                    authRepository.emitToast("Lesson deleted ✓")
                    session.value?.userId?.let { uid ->
                        viewModelScope.launch { runCatching { studentRepository.refreshCourseCurriculum(uid, courseId) } }
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(lessons = prevLessons, error = e.message) }
                }
        }
    }

    fun moveLesson(courseId: String, chapterLessons: List<LessonDto>, index: Int, moveUp: Boolean) {
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (index !in chapterLessons.indices || targetIndex !in chapterLessons.indices) return
        val first = chapterLessons[index]
        val second = chapterLessons[targetIndex]
        val firstOrder = if (first.sortOrder == second.sortOrder) index else first.sortOrder
        val secondOrder = if (first.sortOrder == second.sortOrder) targetIndex else second.sortOrder
        // Instant optimistic reorder
        _uiState.update { st ->
            st.copy(
                lessons = st.lessons.map { l ->
                    when (l.id) {
                        first.id -> l.copy(sortOrder = secondOrder)
                        second.id -> l.copy(sortOrder = firstOrder)
                        else -> l
                    }
                }
            )
        }
        viewModelScope.launch {
            adminRepository.swapLessonOrder(first.id, secondOrder, second.id, firstOrder)
                .onSuccess {
                    authRepository.emitToast("Order updated ✓")
                    session.value?.userId?.let { uid ->
                        viewModelScope.launch { runCatching { studentRepository.refreshCourseCurriculum(uid, courseId) } }
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(error = e.message) }
                    refreshCoursesOnly(showToast = false)
                }
        }
    }

    fun toggleLessonLock(lessonId: String, currentlyLocked: Boolean) {
        _uiState.update { st ->
            st.copy(lessons = st.lessons.map { if (it.id == lessonId) it.copy(isLocked = !currentlyLocked) else it })
        }
        viewModelScope.launch {
            adminRepository.toggleLessonLock(lessonId, !currentlyLocked)
                .onSuccess {
                    val msg = if (currentlyLocked) "Lesson unlocked." else "Lesson locked."
                    _uiState.update { it.copy(feedback = msg) }
                    authRepository.emitToast(msg)
                }
                .onFailure { e ->
                    _uiState.update { it.copy(error = e.message) }
                    refreshCoursesOnly(showToast = false)
                }
        }
    }

    fun uploadDocument(
        uri: Uri,
        fileName: String,
        courseId: String,
        title: String,
        category: String,
        isHidden: Boolean = false,
        accessMode: String = "course_enrolled",
        allowedStudentIds: List<String> = emptyList(),
        onSuccess: () -> Unit = {}
    ) {
        if (courseId.isBlank() || title.isBlank()) {
            _uiState.update { it.copy(error = "Select a course and enter document title.") }
            return
        }
        if (accessMode == "selected_students" && allowedStudentIds.isEmpty()) {
            _uiState.update { it.copy(error = "Select at least 1 student for Specific Student access mode.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, error = null) }
            adminRepository.uploadDocument(
                uri = uri,
                fileName = fileName,
                courseId = courseId,
                title = title,
                category = category,
                isHidden = isHidden,
                accessMode = accessMode,
                allowedStudentIds = allowedStudentIds
            )
                .onSuccess {
                    _uiState.update { it.copy(isUploading = false, feedback = "View-only document uploaded to Vault!") }
                    authRepository.emitToast("Document uploaded ✓")
                    onSuccess()
                    refreshDocumentsOnly(showToast = false)
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isUploading = false, error = e.message ?: "Document upload failed.") }
                }
        }
    }

    fun updateDocument(
        docId: String,
        title: String,
        category: String,
        courseId: String,
        isHidden: Boolean = false,
        accessMode: String = "course_enrolled",
        allowedStudentIds: List<String> = emptyList(),
        onSuccess: () -> Unit = {}
    ) {
        if (docId.isBlank() || title.isBlank() || courseId.isBlank()) {
            _uiState.update { it.copy(error = "Document title and course are required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            adminRepository.updateDocument(
                docId = docId,
                title = title,
                category = category,
                courseId = courseId,
                isHidden = isHidden,
                accessMode = accessMode,
                allowedStudentIds = allowedStudentIds
            )
                .onSuccess {
                    _uiState.update { st ->
                        st.copy(
                            isSaving = false,
                            documents = st.documents.map {
                                if (it.id == docId) it.copy(
                                    title = title.trim(),
                                    category = category.trim().ifBlank { "Lecture Notes" },
                                    courseId = courseId,
                                    allowDownload = false,
                                    isHidden = isHidden,
                                    accessMode = accessMode,
                                    allowedStudentIds = if (accessMode == "selected_students") allowedStudentIds else emptyList()
                                ) else it
                            },
                            feedback = "Document updated ✓"
                        )
                    }
                    authRepository.emitToast("Document updated ✓")
                    onSuccess()
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isSaving = false, error = e.message ?: "Could not update document.") }
                }
        }
    }

    fun toggleDocumentVisibility(docId: String, nextHidden: Boolean) {
        val prevDocs = _uiState.value.documents
        _uiState.update { st ->
            st.copy(documents = st.documents.map { if (it.id == docId) it.copy(isHidden = nextHidden) else it })
        }
        viewModelScope.launch {
            adminRepository.toggleDocumentVisibility(docId, nextHidden)
                .onSuccess {
                    val label = if (nextHidden) "Document hidden from students ✓" else "Document visible to students ✓"
                    _uiState.update { it.copy(feedback = label) }
                    authRepository.emitToast(label)
                    syncLocalAppCachesInBackground()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(documents = prevDocs, error = e.message) }
                }
        }
    }

    fun deleteDocument(docId: String) {
        val prevDocs = _uiState.value.documents
        _uiState.update { st -> st.copy(documents = st.documents.filterNot { it.id == docId }) }
        viewModelScope.launch {
            adminRepository.deleteDocument(docId)
                .onSuccess {
                    _uiState.update { it.copy(feedback = "Document removed from vault.") }
                    authRepository.emitToast("Document deleted ✓")
                    viewModelScope.launch { runCatching { documentRepository.refreshDocuments(userId = session.value?.userId, isAdminOverride = session.value?.isAdmin) } }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(documents = prevDocs, error = e.message) }
                }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(feedback = null, error = null) }
    }
}

private fun computeRealEnrollmentGrowth(enrollments: List<EnrollmentDto>): Pair<List<Float>, List<String>> {
    val active = enrollments.filter { it.status == "active" }
    val labels = listOf("4w ago", "3w ago", "2w ago", "Last wk", "Now")
    if (active.isEmpty()) return listOf(0f, 0f, 0f, 0f, 0f) to labels

    val now = Instant.now()
    val cutoffs = listOf(
        now.minus(28, ChronoUnit.DAYS),
        now.minus(21, ChronoUnit.DAYS),
        now.minus(14, ChronoUnit.DAYS),
        now.minus(7, ChronoUnit.DAYS),
        now
    )
    val parsedTimes = active.mapNotNull { e ->
        runCatching { Instant.parse(e.createdAt) }.getOrNull()
    }
    if (parsedTimes.isEmpty()) {
        val total = active.size.toFloat()
        return listOf(total, total, total, total, total) to labels
    }
    val points = cutoffs.map { cutoff ->
        parsedTimes.count { !it.isAfter(cutoff) }.toFloat()
    }
    return points to labels
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminControlCenterScreen(
    initialTab: String = "Analytics",
    onOpenConversation: (String, String) -> Unit,
    onOpenSuperAdmin: () -> Unit,
    onOpenCourseCurriculum: (String) -> Unit = {},
    onTogglePrivacyBlur: (() -> Unit)? = null,
    viewModel: AdminViewModel = hiltViewModel(),
    enterpriseViewModel: EnterpriseAdminViewModel = hiltViewModel()
) {

    val context = LocalContext.current
    val session by viewModel.session.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val enterpriseState by enterpriseViewModel.uiState.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val glass = LocalGlassColors.current
    val privacyBlur = LocalPrivacyBlur.current
    val triggerHaptic = rememberSafeHaptic()

    val activeSession = session
    if (activeSession?.isAdmin != true) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            LiquidGlassCard {
                Text("Staff or Administrator privileges required.", color = CourseHubPalette.AuroraCoral)
            }
        }
        return
    }

    val tabs = remember(activeSession.roles) {
        buildList {
            if (activeSession.canViewAnalytics) add("Analytics")
            if (activeSession.canViewLiveActivity) add("Live Activity")
            if (activeSession.canViewStudents) {
                add("Students")
                add("Staff")
            }
            if (activeSession.isAdmin) add("Staff Activity")
            if (activeSession.canViewEnrollments) add("Enrollments")
            if (activeSession.canManageCourses) add("Courses & Videos")
            if (activeSession.canManageDocuments) add("PDF & DOCX Vault")
            if (activeSession.canAccessInbox) add("Inbox")
            if (activeSession.canPublishAnnouncements) add("Announcements")
            if (activeSession.isFullAdmin) add("Custom Roles")
            if (activeSession.isSuperAdmin) add("App Updates")
        }
    }
    var activeTab by remember(initialTab, tabs) {
        mutableStateOf(if (initialTab in tabs) initialTab else tabs.firstOrNull().orEmpty())
    }
    LaunchedEffect(tabs) {
        if (activeTab !in tabs && tabs.isNotEmpty()) {
            activeTab = tabs.first()
        }
    }
    val totalUnread = conversations.sumOf { it.unreadByAdmin }

    val onlineCount = remember(state.liveActivities) {
        state.liveActivities.count { it.isOnline && PresenceTimeFormatter.isRecentlyActive(it.lastActiveAt) }
    }
    val watchingCount = remember(state.liveActivities) {
        state.liveActivities.count { it.isOnline && it.isWatching && PresenceTimeFormatter.isRecentlyActive(it.lastActiveAt) }
    }

    var resetTargetStudent by remember { mutableStateOf<AdminStudentDto?>(null) }
    var resetTempPass by remember { mutableStateOf("") }

    var showCourseSheet by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<CourseDto?>(null) }
    var courseSearchQuery by remember { mutableStateOf("") }
    var showCourseSearch by remember { mutableStateOf(false) }
    var studentSearchQuery by remember { mutableStateOf("") }
    var studentAccountFilter by remember { mutableStateOf("All") }
    var staffSearchQuery by remember { mutableStateOf("") }
    var staffRoleFilter by remember { mutableStateOf("all") }
    var liveFilter by remember { mutableStateOf("All") }
    var pendingConfirm by remember { mutableStateOf<PendingConfirmAction?>(null) }
    var editingDocument by remember { mutableStateOf<DocumentDto?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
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
                        "${activeSession.primaryRoleLabel.uppercase()} • CONTROL CENTER",
                        style = MaterialTheme.typography.labelMedium,
                        color = CourseHubPalette.AuroraAmber
                    )
                    Text("Course Hub ${activeSession.primaryRoleLabel}", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (activeTab == "Courses & Videos") {
                        LiquidGlassIconButton(onClick = {
                            showCourseSearch = !showCourseSearch
                            if (!showCourseSearch) courseSearchQuery = ""
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search courses", tint = glass.textPrimary)
                        }
                    }
                    if (onTogglePrivacyBlur != null) {
                        LiquidGlassIconButton(onClick = {
                            onTogglePrivacyBlur()
                        }) {
                            Icon(
                                imageVector = if (privacyBlur) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle Privacy Blur",
                                tint = if (privacyBlur) CourseHubPalette.AuroraAmber else glass.textSecondary
                            )
                        }
                    }
                    if (session?.isSuperAdmin == true) {
                        GlassBadge(
                            text = "Roles",
                            color = CourseHubPalette.AuroraViolet,
                            modifier = Modifier.clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenSuperAdmin()
                            }
                        )
                    }
                    AnimatedRefreshButton(
                        isRefreshing = state.isLoading || state.isRefreshingCourses || state.isRefreshingDocs || state.isRefreshingLive ||
                            enterpriseState.isLoadingStaffActivity || enterpriseState.isLoadingAnnouncements ||
                            enterpriseState.isLoadingRbac || enterpriseState.isLoadingUpdates,
                        onClick = {
                            when (activeTab) {
                                "Courses & Videos" -> viewModel.refreshCoursesOnly(showToast = true)
                                "PDF & DOCX Vault" -> viewModel.refreshDocumentsOnly(showToast = true)
                                "Live Activity" -> viewModel.refreshLiveActivityOnly(showToast = true)
                                "Staff Activity" -> enterpriseViewModel.loadStaffActivity(showToast = true)
                                "Announcements" -> enterpriseViewModel.loadAnnouncements(showToast = true)
                                "Custom Roles" -> enterpriseViewModel.loadRbac(showToast = true)
                                "App Updates" -> enterpriseViewModel.loadUpdates(showToast = true)
                                else -> viewModel.refreshAll(showToast = true)
                            }
                        }
                    )
                }
            }
        }

        if (state.isLoading) {
            item {
                LinearProgressIndicator(
                    color = glass.accentPrimary,
                    trackColor = glass.glassBorder,
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp))
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { tab ->
                    val label = when {
                        tab == "Inbox" && totalUnread > 0 -> "Inbox ($totalUnread)"
                        tab == "Live Activity" && onlineCount > 0 -> "Live ($onlineCount)"
                        tab == "Staff" -> "Staff (${state.students.count { it.isStaffAccount() }})"
                        else -> tab
                    }
                    val selected = activeTab == tab
                    GlassBadge(
                        text = label,
                        color = if (selected) glass.accentPrimary else glass.textSecondary,
                        modifier = Modifier.clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            activeTab = tab
                            if (tab == "Live Activity") viewModel.refreshLiveActivityOnly()
                        }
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
                if (activeSession.canEditEnrollments) {
                    item {
                        PrismaticPillButton(
                            text = "+ Grant Manual Enrollment",
                            icon = Icons.Rounded.Key,
                            onClick = { if ("Enrollments" in tabs) activeTab = "Enrollments" },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        val studentOnlyList = remember(state.students) { state.students.filterNot { it.isStaffAccount() } }
                        val publishedCoursesCount = remember(state.courses) { state.courses.count { it.publicationStatus.equals("published", ignoreCase = true) } }
                        val draftCoursesCount = remember(state.courses) { state.courses.size - publishedCoursesCount }
                        LiquidGlassCard(
                            onClick = { if ("Students" in tabs) activeTab = "Students" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Total Students", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = glass.accentPrimary, modifier = Modifier.size(15.dp))
                                }
                                AnimatedStatNumber(value = studentOnlyList.size, color = glass.accentPrimary)
                                Text(
                                    "${studentOnlyList.count { it.status == "active" }} active • ${studentOnlyList.count { it.status == "suspended" }} suspended",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                        LiquidGlassCard(
                            onClick = { if ("Courses & Videos" in tabs) activeTab = "Courses & Videos" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Published Courses", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraLime, modifier = Modifier.size(15.dp))
                                }
                                AnimatedStatNumber(value = publishedCoursesCount, color = CourseHubPalette.AuroraLime)
                                Text(
                                    if (draftCoursesCount > 0) "${state.lessons.size} lectures • $draftCoursesCount hidden"
                                    else "${state.lessons.size} lectures",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassCard(
                            onClick = { if ("Enrollments" in tabs) activeTab = "Enrollments" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Active Enrollments", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraViolet, modifier = Modifier.size(15.dp))
                                }
                                val activeNonExpiredEnrollments = remember(state.enrollments) {
                                    val nowTs = Instant.now()
                                    state.enrollments.count { e ->
                                        e.status == "active" && (
                                            e.expiresAt.isNullOrBlank() || runCatching {
                                                Instant.parse(e.expiresAt).isAfter(nowTs)
                                            }.getOrDefault(true)
                                        )
                                    }
                                }
                                AnimatedStatNumber(
                                    value = activeNonExpiredEnrollments,
                                    color = CourseHubPalette.AuroraViolet
                                )
                                Text("Verified seats", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                        }
                        LiquidGlassCard(
                            onClick = { if ("Live Activity" in tabs) activeTab = "Live Activity" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Online Now", color = glass.textSecondary, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = CourseHubPalette.AuroraMint, modifier = Modifier.size(15.dp))
                                }
                                AnimatedStatNumber(value = onlineCount, color = CourseHubPalette.AuroraMint)
                                Text("$watchingCount watching class", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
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
                                    Text("Real timeline from verified enrollments", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                }
                                GlassBadge("Live DB", CourseHubPalette.AuroraAmber)
                            }
                            val (realPoints, realLabels) = remember(state.enrollments) {
                                computeRealEnrollmentGrowth(state.enrollments)
                            }
                            EnrollmentGrowthLineChart(
                                points = realPoints,
                                labels = realLabels
                            )
                        }
                    }
                }
            }

            "Live Activity" -> {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (onlineCount > 0) CourseHubPalette.AuroraLime else glass.textSecondary)
                                )
                                Text(
                                    text = "$onlineCount Online • $watchingCount Watching Class",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary
                                )
                            }
                            AnimatedRefreshButton(
                                isRefreshing = state.isRefreshingLive,
                                onClick = { viewModel.refreshLiveActivityOnly(showToast = true) }
                            )
                        }
                    }
                }
                val mergedActivities = remember(state.liveActivities, state.students) {
                    val activityByUser = state.liveActivities.associateBy { it.userId }
                    val studentFallbackMap = state.students.associateBy { it.id }
                    val enrichedExisting = state.liveActivities.map { act ->
                        val stu = studentFallbackMap[act.userId]
                        if (act.lastLoginAt.isNullOrBlank() && !stu?.lastLoginAt.isNullOrBlank()) {
                            act.copy(lastLoginAt = stu?.lastLoginAt)
                        } else act
                    }
                    val neverLoggedInRows = state.students
                        .filter { !it.isStaffAccount() && it.id !in activityByUser }
                        .map { stu ->
                            StudentLiveActivityDto(
                                userId = stu.id,
                                isOnline = false,
                                isWatching = false,
                                lastActiveAt = "",
                                lastLoginAt = stu.lastLoginAt,
                                profiles = ProfileMiniDto(
                                    id = stu.id,
                                    fullName = stu.fullName,
                                    email = stu.email,
                                    status = stu.status
                                )
                            )
                        }
                    enrichedExisting + neverLoggedInRows
                }

                item {
                    val neverCount = mergedActivities.count { it.lastLoginAt.isNullOrBlank() && it.lastActiveAt.isBlank() }
                    val filters = listOf("All", "Online Now", "In Class", "Never Logged In")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filters) { f ->
                            val label = if (f == "Never Logged In" && neverCount > 0) "$f ($neverCount)" else f
                            GlassBadge(
                                text = label,
                                color = if (liveFilter == f) glass.accentPrimary else glass.textSecondary,
                                modifier = Modifier.clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    liveFilter = f
                                }
                            )
                        }
                    }
                }

                val filteredActivities = mergedActivities.filter { act ->
                    val isLive = act.isOnline && PresenceTimeFormatter.isRecentlyActive(act.lastActiveAt)
                    val isNeverLoggedIn = act.lastLoginAt.isNullOrBlank() && act.lastActiveAt.isBlank()
                    when (liveFilter) {
                        "Online Now" -> isLive
                        "In Class" -> isLive && act.isWatching
                        "Never Logged In" -> isNeverLoggedIn
                        else -> true
                    }
                }

                if (filteredActivities.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("No student activity found", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(
                                    "Students appear here automatically once they open the app (after running 005_live_student_activity.sql in Supabase).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(filteredActivities, key = { "live_${it.userId}" }) { act ->
                        val isLive = act.isOnline && PresenceTimeFormatter.isRecentlyActive(act.lastActiveAt)
                        val isWatchingNow = isLive && act.isWatching && !act.currentLessonTitle.isNullOrBlank()
                        val displayName = act.profiles?.fullName?.ifBlank { act.profiles.email } ?: "Student ${act.userId.take(6)}"
                        val displayEmail = act.profiles?.email.orEmpty()

                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        PrismaticAvatarRing(initials = displayName, size = 40.dp)
                                        Spacer(Modifier.width(10.dp))
                                        val shortUid = "ID:${act.userId.take(8).uppercase()}"
                                        Column {
                                            Text(displayName, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = if (displayEmail.isNotBlank()) "$shortUid • $displayEmail" else shortUid,
                                                fontSize = 11.5.sp,
                                                color = glass.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val neverLoggedIn = act.lastLoginAt.isNullOrBlank() && act.lastActiveAt.isBlank()
                                    val statusColor = when {
                                        isWatchingNow -> glass.accentPrimary
                                        isLive -> CourseHubPalette.AuroraLime
                                        neverLoggedIn -> CourseHubPalette.AuroraAmber
                                        else -> glass.textSecondary
                                    }
                                    val statusLabel = when {
                                        isWatchingNow -> "● Watching Class"
                                        isLive -> "● Active Now"
                                        neverLoggedIn -> "Never Logged In"
                                        else -> "Offline"
                                    }
                                    GlassBadge(statusLabel, statusColor)
                                }

                                if (isWatchingNow) {
                                    val chapterPart = act.currentChapterTitle?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(glass.accentPrimary.copy(alpha = 0.14f))
                                            .border(1.dp, glass.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = glass.accentPrimary, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Watching: ${act.currentCourseTitle ?: "Course"}$chapterPart • ${act.currentLessonTitle}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = glass.textPrimary
                                        )
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Last login: ${if (act.lastLoginAt.isNullOrBlank()) "Never logged in" else PresenceTimeFormatter.formatRelativeTime(act.lastLoginAt)}",
                                            fontSize = 12.sp,
                                            color = if (act.lastLoginAt.isNullOrBlank()) CourseHubPalette.AuroraAmber else glass.textSecondary
                                        )
                                        if (act.lastActiveAt.isNotBlank()) {
                                            Text(
                                                text = "Last active: ${PresenceTimeFormatter.formatRelativeTime(act.lastActiveAt)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = glass.textSecondary
                                            )
                                        }
                                        if (!act.lastWatchedLessonTitle.isNullOrBlank()) {
                                            Text(
                                                text = "Last watched: ${act.lastWatchedCourseTitle ?: "Course"} • ${act.lastWatchedLessonTitle} (${PresenceTimeFormatter.formatRelativeTime(act.lastWatchedAt)})",
                                                fontSize = 12.sp,
                                                color = glass.accentPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Students" -> {
                if (activeSession.canCreateStudent) {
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
                                    viewModel.createStudent(fullName, email, tempPass, phone) {
                                        fullName = ""; email = ""; phone = ""; tempPass = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                }
                item {
                    GlassTextField(
                        value = studentSearchQuery,
                        onValueChange = { studentSearchQuery = it },
                        label = "Search by Name, Email, or Student ID",
                        placeholder = "e.g. B9DBD4DE",
                        leadingIcon = Icons.Rounded.Search
                    )
                }
                item {
                    val staffTotal = state.students.count { it.isStaffAccount() }
                    val studentOnlyTotal = state.students.size - staffTotal
                    val neverLoggedTotal = state.students.count { it.neverLoggedIn == true || it.lastLoginAt.isNullOrBlank() }
                    val filterOptions = listOf(
                        "All" to "All (${state.students.size})",
                        "Students" to "Students Only ($studentOnlyTotal)",
                        "Staff" to "Staff Only ($staffTotal)",
                        "NeverLoggedIn" to "Never Logged In ($neverLoggedTotal)"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filterOptions) { (key, label) ->
                            val selected = studentAccountFilter == key
                            GlassBadge(
                                text = label,
                                color = if (selected) glass.accentPrimary else glass.textSecondary,
                                modifier = Modifier.clickable {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    studentAccountFilter = key
                                }
                            )
                        }
                    }
                }
                val filteredStudents = state.students.filter { st ->
                    val matchesType = when (studentAccountFilter) {
                        "Staff" -> st.isStaffAccount()
                        "Students" -> !st.isStaffAccount()
                        "NeverLoggedIn" -> st.neverLoggedIn == true || st.lastLoginAt.isNullOrBlank()
                        else -> true
                    }
                    if (!matchesType) false
                    else {
                        val q = studentSearchQuery.trim()
                        if (q.isBlank()) true
                        else {
                            val shortId = st.id.take(8)
                            st.fullName.contains(q, ignoreCase = true) ||
                                st.email.contains(q, ignoreCase = true) ||
                                shortId.contains(q.removePrefix("ID:").removePrefix("id:"), ignoreCase = true) ||
                                st.id.contains(q, ignoreCase = true) ||
                                st.roles.any { it.contains(q, ignoreCase = true) }
                        }
                    }
                }
                items(filteredStudents, key = { it.id }) { st ->
                    val suspended = st.status == "suspended"
                    val studentShortId = "ID:${st.id.take(8).uppercase()}"
                    val displayRoles = st.roles.ifEmpty { listOf("student") }
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(st.fullName.ifBlank { st.email }, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GlassBadge(studentShortId, glass.accentPrimary)
                                        Text(
                                            "${st.activeCoursesCount} courses",
                                            fontSize = 11.5.sp,
                                            color = glass.textSecondary
                                        )
                                    }
                                    Text(st.email, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val isNeverLogged = st.neverLoggedIn == true || st.lastLoginAt.isNullOrBlank()
                                    Text(
                                        text = if (isNeverLogged) "Last login: Never logged in" else "Last login: ${PresenceTimeFormatter.formatRelativeTime(st.lastLoginAt)}",
                                        fontSize = 11.5.sp,
                                        color = if (isNeverLogged) CourseHubPalette.AuroraAmber else glass.textSecondary
                                    )
                                    st.lastWatched?.takeIf { it.lessonTitle.isNotBlank() }?.let { lw ->
                                        Text(
                                            text = "Last watched: ${lw.courseTitle.ifBlank { "Course" }} • ${lw.lessonTitle} (${PresenceTimeFormatter.formatRelativeTime(lw.lastAccessedAt)})",
                                            fontSize = 11.5.sp,
                                            color = glass.accentPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                GlassBadge(
                                    st.status.uppercase(),
                                    if (suspended) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(displayRoles) { role ->
                                    val isPriv = role.lowercase() in STAFF_ROLE_KEYS
                                    val canRem = activeSession.isSuperAdmin && isPriv && !role.equals("super_admin", ignoreCase = true)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                if (isPriv) CourseHubPalette.AuroraViolet.copy(alpha = 0.22f)
                                                else glass.accentPrimary.copy(alpha = 0.14f)
                                            )
                                            .border(
                                                1.dp,
                                                if (isPriv) CourseHubPalette.AuroraViolet.copy(alpha = 0.45f)
                                                else glass.glassBorder,
                                                RoundedCornerShape(999.dp)
                                            )
                                            .then(
                                                if (canRem) {
                                                    Modifier.clickable {
                                                        pendingConfirm = PendingConfirmAction(
                                                            title = "Remove Staff Role?",
                                                            message = "Remove '${role.toReadableRoleName()}' position from ${st.fullName.ifBlank { st.email }}?",
                                                            confirmLabel = "Remove Role",
                                                            onConfirm = { viewModel.updateUserRole(st.id, role, "remove") }
                                                        )
                                                    }
                                                } else Modifier
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = role.toReadableRoleName(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isPriv) CourseHubPalette.AuroraViolet else glass.textSecondary
                                        )
                                        if (canRem) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove $role",
                                                tint = CourseHubPalette.AuroraCoral,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (activeSession.canSuspendStudent && !st.roles.any { it.equals("super_admin", ignoreCase = true) }) {
                                    item {
                                        TextButton(onClick = {
                                            if (suspended) {
                                                viewModel.toggleSuspendStudent(st.id, true)
                                            } else {
                                                pendingConfirm = PendingConfirmAction(
                                                    title = "Suspend Account?",
                                                    message = "Suspend ${st.fullName.ifBlank { st.email }}? They will immediately lose access.",
                                                    confirmLabel = "Suspend",
                                                    onConfirm = { viewModel.toggleSuspendStudent(st.id, false) }
                                                )
                                            }
                                        }) {
                                            Text(
                                                if (suspended) "Activate" else "Suspend",
                                                color = if (suspended) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraCoral
                                            )
                                        }
                                    }
                                }
                                if (activeSession.canResetStudentPassword) {
                                    item {
                                        TextButton(onClick = { resetTargetStudent = st; resetTempPass = "" }) {
                                            Text("Reset Pass", color = glass.accentPrimary)
                                        }
                                    }
                                }
                                if (activeSession.canKillStudentSessions) {
                                    item {
                                        TextButton(onClick = { viewModel.terminateSessions(st.id) }) {
                                            Text("Kill Sessions", color = CourseHubPalette.AuroraAmber)
                                        }
                                    }
                                }
                                if (activeSession.canDeleteStudent && !st.roles.any { it.equals("super_admin", ignoreCase = true) }) {
                                    item {
                                        TextButton(onClick = {
                                            pendingConfirm = PendingConfirmAction(
                                                title = "Delete Account Permanently?",
                                                message = "Permanently delete ${st.fullName.ifBlank { st.email }}? All enrollments and progress will be removed and cannot be undone.",
                                                confirmLabel = "Delete Account",
                                                onConfirm = { viewModel.deleteStudent(st.id) }
                                            )
                                        }) {
                                            Text("Delete", color = CourseHubPalette.AuroraCoral)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Staff" -> {
                val allStaff = state.students.filter { it.isStaffAccount() }
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Staff Accounts (${allStaff.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text(
                                        if (activeSession.isSuperAdmin) "Tap any role badge's × icon to remove that position."
                                        else "View all administrative & staff role holders.",
                                        fontSize = 12.sp,
                                        color = glass.textSecondary
                                    )
                                }
                                if (activeSession.isSuperAdmin) {
                                    GlassBadge(
                                        text = "+ Assign Role",
                                        color = CourseHubPalette.AuroraViolet,
                                        modifier = Modifier.clickable {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            onOpenSuperAdmin()
                                        }
                                    )
                                }
                            }
                            GlassTextField(
                                value = staffSearchQuery,
                                onValueChange = { staffSearchQuery = it },
                                label = "Search Staff by Name, Email, ID, or Role",
                                placeholder = "e.g. admin, moderator",
                                leadingIcon = Icons.Rounded.Search
                            )
                            val roleChips = listOf("all" to "All (${allStaff.size})") +
                                STAFF_ROLE_KEYS.map { rk ->
                                    rk to "${rk.toReadableRoleName()} (${allStaff.count { u -> u.roles.any { r -> r.equals(rk, ignoreCase = true) } }})"
                                }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(roleChips) { (rk, label) ->
                                    val selected = staffRoleFilter == rk
                                    GlassBadge(
                                        text = label,
                                        color = if (selected) CourseHubPalette.AuroraViolet else glass.textSecondary,
                                        modifier = Modifier.clickable {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            staffRoleFilter = rk
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                val filteredStaff = allStaff.filter { st ->
                    val matchesRole = staffRoleFilter == "all" || st.roles.any { it.equals(staffRoleFilter, ignoreCase = true) }
                    if (!matchesRole) false
                    else {
                        val q = staffSearchQuery.trim()
                        if (q.isBlank()) true
                        else {
                            st.fullName.contains(q, ignoreCase = true) ||
                                st.email.contains(q, ignoreCase = true) ||
                                st.id.take(8).contains(q.removePrefix("ID:").removePrefix("id:"), ignoreCase = true) ||
                                st.roles.any { it.contains(q, ignoreCase = true) }
                        }
                    }
                }
                if (filteredStaff.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No staff accounts match your filter.", color = glass.textSecondary)
                        }
                    }
                } else {
                    items(filteredStaff, key = { "staff_${it.id}" }) { st ->
                        val suspended = st.status == "suspended"
                        val staffRoles = st.roles.filter { it.lowercase() in STAFF_ROLE_KEYS }
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(st.fullName.ifBlank { st.email }, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                        Text(st.email, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        GlassBadge("ID:${st.id.take(8).uppercase()}", glass.accentPrimary)
                                    }
                                    GlassBadge(
                                        st.status.uppercase(),
                                        if (suspended) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(staffRoles) { role ->
                                        val canRemove = activeSession.isSuperAdmin && !role.equals("super_admin", ignoreCase = true)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(CourseHubPalette.AuroraViolet.copy(alpha = 0.22f))
                                                .border(1.dp, CourseHubPalette.AuroraViolet.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                                                .then(
                                                    if (canRemove) {
                                                        Modifier.clickable {
                                                            pendingConfirm = PendingConfirmAction(
                                                                title = "Remove Staff Position?",
                                                                message = "Are you sure you want to remove '${role.toReadableRoleName()}' from ${st.fullName.ifBlank { st.email }}?",
                                                                confirmLabel = "Yes, Remove",
                                                                onConfirm = { viewModel.updateUserRole(st.id, role, "remove") }
                                                            )
                                                        }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 11.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = role.toReadableRoleName(),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = glass.textPrimary
                                            )
                                            if (canRemove) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove $role",
                                                    tint = CourseHubPalette.AuroraCoral,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (activeSession.canSuspendStudent) {
                                        item {
                                            TextButton(onClick = {
                                                if (suspended) {
                                                    viewModel.toggleSuspendStudent(st.id, true)
                                                } else {
                                                    pendingConfirm = PendingConfirmAction(
                                                        title = "Suspend Staff Account?",
                                                        message = "Are you sure you want to suspend ${st.fullName.ifBlank { st.email }}? They will immediately lose access.",
                                                        confirmLabel = "Yes, Suspend",
                                                        onConfirm = { viewModel.toggleSuspendStudent(st.id, false) }
                                                    )
                                                }
                                            }) {
                                                Text(
                                                    if (suspended) "Activate" else "Suspend",
                                                    color = if (suspended) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraCoral
                                                )
                                            }
                                        }
                                    }
                                    if (activeSession.canResetStudentPassword) {
                                        item {
                                            TextButton(onClick = { resetTargetStudent = st; resetTempPass = "" }) {
                                                Text("Reset Pass", color = glass.accentPrimary)
                                            }
                                        }
                                    }
                                    if (activeSession.canKillStudentSessions) {
                                        item {
                                            TextButton(onClick = { viewModel.terminateSessions(st.id) }) {
                                                Text("Kill Sessions", color = CourseHubPalette.AuroraAmber)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Enrollments" -> {
                if (activeSession.canEditEnrollments) {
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
                                itemLabel = { "${it.fullName.ifBlank { "Student" }} • ID:${it.id.take(8).uppercase()} (${it.email})" },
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
                                LiquidDropletSwitch(checked = isFreeGrant, onCheckedChange = { isFreeGrant = it })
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
                                        val stuName = selectedStudent?.fullName?.ifBlank { selectedStudent?.email } ?: "this student"
                                        val crsTitle = selectedCourse?.title ?: "this course"
                                        pendingConfirm = PendingConfirmAction(
                                            title = "Revoke Enrollment?",
                                            message = "Are you sure you want to revoke '$crsTitle' access for $stuName?",
                                            confirmLabel = "Yes, Revoke",
                                            onConfirm = {
                                                viewModel.saveEnrollment(
                                                    userId = selectedStudent?.id.orEmpty(),
                                                    courseId = selectedCourse?.id.orEmpty(),
                                                    status = "revoked",
                                                    isFreeGrant = false,
                                                    amountText = "0",
                                                    notes = notes
                                                )
                                            }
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
                } else {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Read-only enrollment overview (${activeSession.primaryRoleLabel}).",
                                color = glass.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                items(state.enrollments, key = { it.id }) { e ->
                    val isActive = e.status == "active"
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(e.profiles?.fullName?.ifBlank { e.profiles.email } ?: e.userId.take(8), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text(e.courses?.title ?: e.courseId.take(8), style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                                }
                                GlassBadge(
                                    e.status.uppercase(),
                                    if (isActive) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraAmber
                                )
                            }
                            if (activeSession.canEditEnrollments) {
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    TextButton(
                                        onClick = {
                                            if (isActive) {
                                                val stuName = e.profiles?.fullName?.ifBlank { e.profiles.email } ?: e.userId.take(8)
                                                val crsTitle = e.courses?.title ?: e.courseId.take(8)
                                                pendingConfirm = PendingConfirmAction(
                                                    title = "Revoke Course Access?",
                                                    message = "Are you sure you want to revoke '$crsTitle' for $stuName?",
                                                    confirmLabel = "Yes, Revoke",
                                                    onConfirm = {
                                                        viewModel.saveEnrollment(
                                                            userId = e.userId,
                                                            courseId = e.courseId,
                                                            status = "revoked",
                                                            isFreeGrant = e.isFreeGrant,
                                                            amountText = e.amountRecorded.toString(),
                                                            notes = e.verificationNotes.orEmpty()
                                                        )
                                                    }
                                                )
                                            } else {
                                                viewModel.saveEnrollment(
                                                    userId = e.userId,
                                                    courseId = e.courseId,
                                                    status = "active",
                                                    isFreeGrant = e.isFreeGrant,
                                                    amountText = e.amountRecorded.toString(),
                                                    notes = e.verificationNotes.orEmpty()
                                                )
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = if (isActive) "Quick Revoke" else "Quick Activate",
                                            color = if (isActive) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Courses & Videos" -> {
                if (showCourseSearch) {
                    item {
                        GlassTextField(
                            value = courseSearchQuery,
                            onValueChange = { courseSearchQuery = it },
                            label = "Search courses",
                            leadingIcon = Icons.Rounded.Search
                        )
                    }
                }
                item {
                    PrismaticPillButton(
                        text = "+ Create New Course",
                        onClick = {
                            editingCourse = null
                            showCourseSheet = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val visibleCourses = state.courses.filter { c ->
                    courseSearchQuery.isBlank() || c.title.contains(courseSearchQuery, ignoreCase = true)
                }

                if (visibleCourses.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No courses created yet. Tap '+ Create New Course' to add one.", color = glass.textSecondary)
                        }
                    }
                } else {
                    items(visibleCourses, key = { it.id }) { c ->
                        val chapterCount = state.modules.count { it.courseId == c.id }
                        val lectureCount = state.lessons.count { it.courseId == c.id }
                        LiquidGlassCard(
                            onClick = { onOpenCourseCurriculum(c.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = c.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = glass.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${if (c.isFree) "FREE" else "${c.currency} ${c.price.toInt()}"} • $chapterCount ${if (chapterCount == 1) "Chapter" else "Chapters"} • $lectureCount ${if (lectureCount == 1) "Lecture" else "Lectures"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val isHidden = c.publicationStatus != "published"
                                        GlassBadge(
                                            text = if (c.isFree) "FREE (Tap for Paid)" else "Paid (Tap for Free)",
                                            color = if (c.isFree) CourseHubPalette.AuroraMint else glass.textSecondary,
                                            modifier = Modifier.clickable {
                                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleCourseFree(c.id, !c.isFree)
                                            }
                                        )
                                        if (isHidden) {
                                            GlassBadge("HIDDEN", CourseHubPalette.AuroraAmber)
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            val nextStatus = if (c.publicationStatus == "published") "draft" else "published"
                                            viewModel.toggleCourseVisibility(c.id, nextStatus)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (c.publicationStatus == "published") Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (c.publicationStatus == "published") "Hide course" else "Show course",
                                            tint = if (c.publicationStatus == "published") CourseHubPalette.AuroraAmber else CourseHubPalette.AuroraMint,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            editingCourse = c
                                            showCourseSheet = true
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit course", tint = glass.accentPrimary, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            triggerHaptic(HapticFeedbackType.LongPress)
                                            pendingConfirm = PendingConfirmAction(
                                                title = "Delete Course?",
                                                message = "Are you sure you want to permanently delete '${c.title}' and all its subjects, chapters, and lectures? This cannot be undone.",
                                                confirmLabel = "Delete Course",
                                                onConfirm = { viewModel.deleteCourse(c.id) }
                                            )
                                        },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete course", tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(20.dp))
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "Manage Chapters",
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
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
                    var uploadHidden by remember { mutableStateOf(false) }
                    var accessMode by remember { mutableStateOf("course_enrolled") }
                    var selectedStudentIds by remember { mutableStateOf<Set<String>>(emptySet()) }
                    var studentPickerSearch by remember { mutableStateOf("") }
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Upload Protected PDF / DOCX", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                GlassBadge("View-Only", CourseHubPalette.AuroraAmber)
                            }
                            GlassDropdownSelector(
                                label = "Target Course",
                                items = state.courses,
                                selectedItem = selectedCourse,
                                itemLabel = { it.title },
                                onSelect = { selectedCourse = it }
                            )
                            GlassTextField(docTitle, { docTitle = it }, "Document Title")
                            GlassTextField(category, { category = it }, "Chapter / Category (e.g. Chapter 2: Vector)")

                            Text("Access Control Mode", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassBadge(
                                    text = "Course Enrolled",
                                    color = if (accessMode == "course_enrolled") glass.accentPrimary else glass.textSecondary,
                                    modifier = Modifier.clickable {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        accessMode = "course_enrolled"
                                    }
                                )
                                GlassBadge(
                                    text = "Specific Students (${selectedStudentIds.size})",
                                    color = if (accessMode == "selected_students") CourseHubPalette.AuroraViolet else glass.textSecondary,
                                    modifier = Modifier.clickable {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        accessMode = "selected_students"
                                    }
                                )
                            }

                            if (accessMode == "selected_students") {
                                val studentCandidates = remember(state.students, studentPickerSearch) {
                                    val q = studentPickerSearch.trim()
                                    state.students
                                        .filterNot { it.isStaffAccount() }
                                        .filter {
                                            q.isBlank() ||
                                                it.fullName.contains(q, ignoreCase = true) ||
                                                it.email.contains(q, ignoreCase = true) ||
                                                it.id.take(8).contains(q, ignoreCase = true)
                                        }
                                        .take(20)
                                }
                                GlassTextField(
                                    value = studentPickerSearch,
                                    onValueChange = { studentPickerSearch = it },
                                    label = "Search students to grant access...",
                                    leadingIcon = Icons.Rounded.Search
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(glass.elevatedSurface.copy(alpha = 0.5f))
                                        .border(1.dp, glass.glassBorder, RoundedCornerShape(14.dp))
                                        .padding(8.dp)
                                ) {
                                    if (studentCandidates.isEmpty()) {
                                        Text("No students found.", fontSize = 12.sp, color = glass.textSecondary)
                                    } else {
                                        studentCandidates.forEach { st ->
                                            val checked = st.id in selectedStudentIds
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (checked) CourseHubPalette.AuroraViolet.copy(alpha = 0.16f) else Color.Transparent)
                                                    .clickable {
                                                        selectedStudentIds = if (checked) selectedStudentIds - st.id else selectedStudentIds + st.id
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(st.fullName.ifBlank { st.email }, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = glass.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(st.email, fontSize = 11.sp, color = glass.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Icon(
                                                    imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                    contentDescription = null,
                                                    tint = if (checked) CourseHubPalette.AuroraViolet else glass.textSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Upload as Hidden (Draft)", color = glass.textPrimary)
                                LiquidDropletSwitch(checked = uploadHidden, onCheckedChange = { uploadHidden = it })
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
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = glass.accentPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    pickedFileName.ifBlank { "Choose PDF or DOCX from Phone" },
                                    color = glass.accentPrimary,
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
                                        isHidden = uploadHidden,
                                        accessMode = accessMode,
                                        allowedStudentIds = selectedStudentIds.toList()
                                    ) {
                                        pickedUri = null; pickedFileName = ""; docTitle = ""; uploadHidden = false; selectedStudentIds = emptySet()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(state.documents, key = { it.id }) { doc ->
                    val isSpecific = doc.accessMode.equals("selected_students", ignoreCase = true)
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(doc.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text(
                                        "${doc.fileType.uppercase()} • ${doc.category}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleDocumentVisibility(doc.id, !doc.isHidden)
                                    }) {
                                        Icon(
                                            imageVector = if (doc.isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (doc.isHidden) "Show document" else "Hide document",
                                            tint = if (doc.isHidden) CourseHubPalette.AuroraAmber else CourseHubPalette.AuroraLime
                                        )
                                    }
                                    IconButton(onClick = {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        editingDocument = doc
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit document", tint = glass.accentPrimary)
                                    }
                                    IconButton(onClick = {
                                        pendingConfirm = PendingConfirmAction(
                                            title = "Delete Document?",
                                            message = "Are you sure you want to permanently delete '${doc.title}'? Students will immediately lose access.",
                                            confirmLabel = "Delete Document",
                                            onConfirm = { viewModel.deleteDocument(doc.id) }
                                        )
                                    }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete document", tint = CourseHubPalette.AuroraCoral)
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item { GlassBadge("VIEW-ONLY", CourseHubPalette.AuroraAmber) }
                                if (doc.isHidden) {
                                    item { GlassBadge("HIDDEN", CourseHubPalette.AuroraCoral) }
                                } else {
                                    item { GlassBadge("VISIBLE", CourseHubPalette.AuroraLime) }
                                }
                                item {
                                    GlassBadge(
                                        text = if (isSpecific) "SPECIFIC (${doc.allowedStudentIds.size})" else "COURSE ENROLLED",
                                        color = if (isSpecific) CourseHubPalette.AuroraViolet else glass.accentPrimary
                                    )
                                }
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

            "Staff Activity" -> {
                adminStaffActivitySection(
                    state = enterpriseState,
                    viewModel = enterpriseViewModel,
                    glass = glass
                )
            }

            "Announcements" -> {
                adminEnterpriseAnnouncementsSection(
                    courses = state.courses,
                    state = enterpriseState,
                    viewModel = enterpriseViewModel,
                    glass = glass
                )
            }

            "Custom Roles" -> {
                adminCustomRolesSection(
                    state = enterpriseState,
                    viewModel = enterpriseViewModel,
                    glass = glass
                )
            }

            "App Updates" -> {
                adminUpdatesControlSection(
                    state = enterpriseState,
                    viewModel = enterpriseViewModel,
                    glass = glass
                )
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            LiquidBrandingFooter(compact = true)
        }
    }

    if (showCourseSheet) {
        CourseEditorBottomSheet(
            existing = editingCourse,
            isUploading = state.isUploading,
            isSaving = state.isSaving,
            onUploadThumb = { uri, onReady -> viewModel.uploadThumbnail(uri, onReady) },
            onSave = { title, subtitle, price, instructor, level, thumbUrl, desc, structureType, isFree, createDefaultChap ->
                viewModel.saveCourse(
                    courseId = editingCourse?.id,
                    title = title,
                    subtitle = subtitle,
                    priceText = price,
                    instructor = instructor,
                    level = level,
                    thumbnailUrl = thumbUrl,
                    description = desc,
                    structureType = structureType,
                    isFree = isFree,
                    publicationStatus = editingCourse?.publicationStatus ?: "published",
                    createDefaultChapter = createDefaultChap
                ) {
                    showCourseSheet = false
                    editingCourse = null
                }
            },
            onDismiss = {
                showCourseSheet = false
                editingCourse = null
            }
        )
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

    editingDocument?.let { targetDoc ->
        var editDocTitle by remember(targetDoc) { mutableStateOf(targetDoc.title) }
        var editDocCategory by remember(targetDoc) { mutableStateOf(targetDoc.category) }
        var editDocCourse by remember(targetDoc, state.courses) {
            mutableStateOf(state.courses.firstOrNull { it.id == targetDoc.courseId } ?: state.courses.firstOrNull())
        }
        var editDocHidden by remember(targetDoc) { mutableStateOf(targetDoc.isHidden) }
        var editAccessMode by remember(targetDoc) { mutableStateOf(targetDoc.accessMode.ifBlank { "course_enrolled" }) }
        var editAllowedStudents by remember(targetDoc) { mutableStateOf(targetDoc.allowedStudentIds.toSet()) }
        var editStudentSearch by remember(targetDoc) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { editingDocument = null },
            title = { Text("Edit Document & Access", color = glass.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    item { GlassBadge("Strict View-Only • External Downloads Disabled", CourseHubPalette.AuroraAmber) }
                    item { GlassTextField(editDocTitle, { editDocTitle = it }, "Document Title") }
                    item { GlassTextField(editDocCategory, { editDocCategory = it }, "Chapter / Category") }
                    if (state.courses.isNotEmpty()) {
                        item {
                            GlassDropdownSelector(
                                label = "Assigned Course",
                                items = state.courses,
                                selectedItem = editDocCourse,
                                itemLabel = { it.title },
                                onSelect = { editDocCourse = it }
                            )
                        }
                    }
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Hide from Students", color = glass.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            LiquidDropletSwitch(checked = editDocHidden, onCheckedChange = { editDocHidden = it })
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Access Mode", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassBadge(
                                    text = "Course Enrolled",
                                    color = if (editAccessMode == "course_enrolled") glass.accentPrimary else glass.textSecondary,
                                    modifier = Modifier.clickable { editAccessMode = "course_enrolled" }
                                )
                                GlassBadge(
                                    text = "Specific (${editAllowedStudents.size})",
                                    color = if (editAccessMode == "selected_students") CourseHubPalette.AuroraViolet else glass.textSecondary,
                                    modifier = Modifier.clickable { editAccessMode = "selected_students" }
                                )
                            }
                        }
                    }
                    if (editAccessMode == "selected_students") {
                        item {
                            GlassTextField(
                                value = editStudentSearch,
                                onValueChange = { editStudentSearch = it },
                                label = "Filter students...",
                                leadingIcon = Icons.Rounded.Search
                            )
                        }
                        val candidates = state.students
                            .filterNot { it.isStaffAccount() }
                            .filter {
                                editStudentSearch.isBlank() ||
                                    it.fullName.contains(editStudentSearch, ignoreCase = true) ||
                                    it.email.contains(editStudentSearch, ignoreCase = true)
                            }
                            .take(25)
                        items(candidates, key = { "edit_doc_st_${it.id}" }) { st ->
                            val picked = st.id in editAllowedStudents
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (picked) CourseHubPalette.AuroraViolet.copy(alpha = 0.16f) else glass.elevatedSurface.copy(alpha = 0.4f))
                                    .clickable {
                                        editAllowedStudents = if (picked) editAllowedStudents - st.id else editAllowedStudents + st.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(st.fullName.ifBlank { st.email }, fontSize = 12.sp, color = glass.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(st.email, fontSize = 10.5.sp, color = glass.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(
                                    imageVector = if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (picked) CourseHubPalette.AuroraViolet else glass.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.isSaving && editDocTitle.isNotBlank() && editDocCourse != null &&
                        (editAccessMode != "selected_students" || editAllowedStudents.isNotEmpty()),
                    onClick = {
                        viewModel.updateDocument(
                            docId = targetDoc.id,
                            title = editDocTitle,
                            category = editDocCategory,
                            courseId = editDocCourse?.id ?: targetDoc.courseId,
                            isHidden = editDocHidden,
                            accessMode = editAccessMode,
                            allowedStudentIds = editAllowedStudents.toList()
                        ) {
                            editingDocument = null
                        }
                    }
                ) { Text(if (state.isSaving) "Saving..." else "Save Changes") }
            },
            dismissButton = {
                TextButton(onClick = { editingDocument = null }) {
                    Text("Cancel", color = glass.textSecondary)
                }
            },
            containerColor = glass.baseBg
        )
    }

    pendingConfirm?.let { action ->
        AdminConfirmActionDialog(
            action = action,
            onDismiss = { pendingConfirm = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseEditorBottomSheet(
    existing: CourseDto?,
    isUploading: Boolean,
    isSaving: Boolean,
    onUploadThumb: (Uri, (String) -> Unit) -> Unit,
    onSave: (String, String, String, String, String, String, String, String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var subtitle by remember(existing) { mutableStateOf(existing?.subtitle.orEmpty()) }
    var price by remember(existing) { mutableStateOf(existing?.price?.toInt()?.toString() ?: "0") }
    var instructor by remember(existing) { mutableStateOf(existing?.instructorName ?: "Course Hub Faculty") }
    var level by remember(existing) { mutableStateOf(existing?.level ?: "beginner") }
    var thumbUrl by remember(existing) { mutableStateOf(existing?.thumbnailUrl.orEmpty()) }
    var desc by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var structureType by remember(existing) { mutableStateOf(existing?.structureType ?: "single_subject") }
    var isFree by remember(existing) { mutableStateOf(existing?.isFree == true) }
    var createDefaultChapter by remember(existing) { mutableStateOf(true) }

    val thumbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadThumb(uri) { url -> thumbUrl = url }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glass.baseBg.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .imePadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (existing == null) "Create New Course" else "Edit Course",
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.textPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = glass.textSecondary)
                }
            }
            GlassTextField(title, { title = it }, "Course Title (e.g. FRB or HSC Physics)")
            GlassTextField(subtitle, { subtitle = it }, "Subtitle (optional)")

            Text("Course Structure Type", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val isSingle = structureType != "multi_subject"
                GlassBadge(
                    text = if (isSingle) "✓ Single-Subject" else "Single-Subject",
                    color = if (isSingle) glass.accentPrimary else glass.textSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            structureType = "single_subject"
                        }
                )
                GlassBadge(
                    text = if (!isSingle) "✓ Multi-Subject (FRB)" else "Multi-Subject (FRB)",
                    color = if (!isSingle) glass.accentPrimary else glass.textSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            structureType = "multi_subject"
                        }
                )
            }
            Text(
                text = if (structureType == "multi_subject") {
                    "Course → Subjects (Physics, Chemistry, ICT) → Chapters → Lectures"
                } else {
                    "Course → Chapters → Lectures"
                },
                fontSize = 11.5.sp,
                color = glass.textSecondary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Free Course", color = glass.textPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "All logged-in students can access without payment",
                        fontSize = 11.sp,
                        color = glass.textSecondary
                    )
                }
                LiquidDropletSwitch(checked = isFree, onCheckedChange = { isFree = it })
            }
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
                enabled = !isUploading,
                onClick = {
                    thumbPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = glass.accentPrimary)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isUploading) "Uploading Thumbnail..." else "Upload Course Thumbnail Image",
                    color = glass.accentPrimary
                )
            }
            GlassTextField(desc, { desc = it }, "Description", singleLine = false)
            if (existing == null && structureType == "single_subject") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Auto-create 'General / All Classes' chapter", color = glass.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    LiquidDropletSwitch(checked = createDefaultChapter, onCheckedChange = { createDefaultChapter = it })
                }
            }
            PrismaticPillButton(
                text = if (existing == null) "Publish Course" else "Save Changes",
                loading = isSaving,
                onClick = {
                    onSave(title, subtitle, price, instructor, level, thumbUrl, desc, structureType, isFree, createDefaultChapter)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCourseCurriculumScreen(
    courseId: String,
    onBack: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsState()
    val state by viewModel.uiState.collectAsState()
    if (session?.canManageCourses != true) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            LiquidGlassCard {
                Text("Course Manager or Admin privileges required.", color = CourseHubPalette.AuroraCoral)
            }
        }
        return
    }
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()

    val course = remember(state.courses, courseId) { state.courses.firstOrNull { it.id == courseId } }
    val courseSubjects = remember(state.subjects, courseId) {
        state.subjects.filter { it.courseId == courseId }.sortedBy { it.sortOrder }
    }
    val courseModules = remember(state.modules, courseId) {
        state.modules.filter { it.courseId == courseId }.sortedBy { it.sortOrder }
    }
    val courseLessons = remember(state.lessons, courseId) {
        state.lessons.filter { it.courseId == courseId }.sortedBy { it.sortOrder }
    }
    val courseDocs = remember(state.documents, courseId) {
        state.documents.filter { it.courseId == courseId }
    }

    val isMultiSubject = remember(course?.structureType, courseSubjects.size) {
        course?.structureType == "multi_subject" || courseSubjects.isNotEmpty()
    }

    // Step-by-Step Drill-Down Navigation State
    var selectedSubjectId by remember(courseId) { mutableStateOf<String?>(null) }
    var pendingConfirm by remember { mutableStateOf<PendingConfirmAction?>(null) }
    var selectedChapterId by remember(courseId) { mutableStateOf<String?>(null) }

    val activeSubject = remember(courseSubjects, selectedSubjectId) {
        courseSubjects.firstOrNull { it.id == selectedSubjectId }
    }
    val activeChapter = remember(courseModules, selectedChapterId) {
        courseModules.firstOrNull { it.id == selectedChapterId }
    }

    fun navigateUpOneLevel() {
        when {
            selectedChapterId != null -> selectedChapterId = null
            selectedSubjectId != null -> selectedSubjectId = null
            else -> onBack()
        }
    }

    BackHandler(enabled = selectedChapterId != null || selectedSubjectId != null) {
        navigateUpOneLevel()
    }

    // Dialog / BottomSheet States
    var showEditCourseSheet by remember { mutableStateOf(false) }

    var showSubjectDialog by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<CourseSubjectDto?>(null) }
    var subjectTitleInput by remember { mutableStateOf("") }

    var showChapterDialog by remember { mutableStateOf(false) }
    var editingModule by remember { mutableStateOf<CourseModuleDto?>(null) }
    var chapterTitleInput by remember { mutableStateOf("") }

    // Unified Add/Edit Lecture (Video + Google Drive Slide or Direct PDF)
    var lectureSheetModule by remember { mutableStateOf<CourseModuleDto?>(null) }
    var editingLesson by remember { mutableStateOf<LessonDto?>(null) }
    var lectureTitleInput by remember { mutableStateOf("") }
    var lectureYoutubeInput by remember { mutableStateOf("") }
    var lectureDescInput by remember { mutableStateOf("") }
    var lecturePreviewToggle by remember { mutableStateOf(false) }
    var lectureSlideMode by remember { mutableStateOf("none") } // none, drive, pdf
    var lectureSlideUrlInput by remember { mutableStateOf("") }
    var lectureSlideTitleInput by remember { mutableStateOf("") }
    var lectureSlidePdfUri by remember { mutableStateOf<Uri?>(null) }
    var lectureSlidePdfName by remember { mutableStateOf("") }

    // Optional Chapter-Level PDF Sheet
    var pdfSheetModule by remember { mutableStateOf<CourseModuleDto?>(null) }
    var pdfTitleInput by remember { mutableStateOf("") }
    var pdfPickedUri by remember { mutableStateOf<Uri?>(null) }
    var pdfPickedName by remember { mutableStateOf("") }

    fun queryDisplayName(uri: Uri, fallback: String): String {
        var name = fallback
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) {
                name = cursor.getString(idx) ?: fallback
            }
        }
        return name
    }

    val lecturePdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            lectureSlidePdfUri = uri
            val name = queryDisplayName(uri, "lecture_slide.pdf")
            lectureSlidePdfName = name
            if (lectureSlideTitleInput.isBlank()) lectureSlideTitleInput = name.substringBeforeLast(".")
        }
    }

    val chapterPdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pdfPickedUri = uri
            val name = queryDisplayName(uri, "chapter_sheet.pdf")
            pdfPickedName = name
            if (pdfTitleInput.isBlank()) pdfTitleInput = name.substringBeforeLast(".")
        }
    }

    val breadcrumbText = remember(course?.title, activeSubject?.title, activeChapter?.title) {
        buildList {
            add(course?.title ?: "Course")
            activeSubject?.title?.let { add(it) }
            activeChapter?.title?.let { add(it) }
        }.joinToString(" › ")
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().imePadding()
    ) {
        // Header + Breadcrumb
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = { navigateUpOneLevel() }) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                        }
                        Column {
                            Text(
                                text = activeChapter?.title
                                    ?: activeSubject?.title
                                    ?: course?.title
                                    ?: "Course Curriculum",
                                style = MaterialTheme.typography.headlineMedium,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = breadcrumbText,
                                fontSize = 11.5.sp,
                                color = glass.accentPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (course != null && selectedSubjectId == null && selectedChapterId == null) {
                            IconButton(onClick = {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                showEditCourseSheet = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit Course", tint = glass.accentPrimary)
                            }
                        }
                        AnimatedRefreshButton(
                            isRefreshing = state.isRefreshingCourses || state.isLoading,
                            onClick = { viewModel.refreshCoursesOnly(showToast = true) }
                        )
                    }
                }
            }
        }

        state.error?.let { err ->
            item {
                LiquidGlassCard(onClick = { viewModel.clearBanner() }, modifier = Modifier.fillMaxWidth()) {
                    Text(err, color = CourseHubPalette.AuroraCoral, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        when {
            // =========================================================================
            // LEVEL 3: INSIDE A CHAPTER -> LINE-BY-LINE LECTURES + CHAPTER PDFs
            // =========================================================================
            activeChapter != null -> {
                val chapterLessons = courseLessons
                    .filter { it.moduleId == activeChapter.id }
                    .sortedBy { it.sortOrder }
                val chapterDocs = courseDocs
                    .filter { it.category.equals(activeChapter.title, ignoreCase = true) }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PrismaticPillButton(
                            text = "+ Add Lecture",
                            onClick = {
                                lectureSheetModule = activeChapter
                                editingLesson = null
                                lectureTitleInput = ""
                                lectureYoutubeInput = ""
                                lectureDescInput = ""
                                lecturePreviewToggle = false
                                lectureSlideMode = "none"
                                lectureSlideUrlInput = ""
                                lectureSlideTitleInput = ""
                                lectureSlidePdfUri = null
                                lectureSlidePdfName = ""
                            },
                            modifier = Modifier.weight(1.25f)
                        )
                        OutlinedButton(
                            onClick = {
                                pdfSheetModule = activeChapter
                                pdfTitleInput = ""
                                pdfPickedUri = null
                                pdfPickedName = ""
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text("+ Chapter PDF", color = glass.accentPrimary, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                if (chapterLessons.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("No Lectures in ${activeChapter.title}", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(
                                    "Tap '+ Add Lecture' above to add a YouTube class along with its Google Drive slide link or PDF in one step.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            "Lectures (${chapterLessons.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textSecondary
                        )
                    }
                    items(chapterLessons.size, key = { idx -> "lec_${chapterLessons[idx].id}" }) { idx ->
                        val lesson = chapterLessons[idx]
                        val hasDriveSlide = !lesson.slideUrl.isNullOrBlank()
                        val hasPdfSlide = !lesson.documentId.isNullOrBlank()

                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(glass.accentPrimary.copy(alpha = 0.16f))
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        color = glass.accentPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = lesson.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (lesson.isPreview) {
                                            GlassBadge("Preview", CourseHubPalette.AuroraLime)
                                        }
                                        if (hasDriveSlide) {
                                            GlassBadge("Drive Slide", glass.accentPrimary)
                                        }
                                        if (hasPdfSlide) {
                                            GlassBadge("PDF Slide", CourseHubPalette.AuroraMint)
                                        }
                                        if (lesson.isLocked) {
                                            GlassBadge("Locked", CourseHubPalette.AuroraAmber)
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        lectureSheetModule = activeChapter
                                        editingLesson = lesson
                                        lectureTitleInput = lesson.title
                                        lectureYoutubeInput = lesson.youtubeUrl.orEmpty()
                                        lectureDescInput = lesson.description.orEmpty()
                                        lecturePreviewToggle = lesson.isPreview
                                        lectureSlideUrlInput = lesson.slideUrl.orEmpty()
                                        lectureSlideTitleInput = lesson.slideTitle.orEmpty()
                                        lectureSlidePdfUri = null
                                        lectureSlidePdfName = ""
                                        lectureSlideMode = when {
                                            !lesson.slideUrl.isNullOrBlank() -> "drive"
                                            !lesson.documentId.isNullOrBlank() -> "pdf"
                                            else -> "none"
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit lecture", tint = glass.accentPrimary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.toggleLessonLock(lesson.id, lesson.isLocked) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        if (lesson.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = "Lock/Unlock",
                                        tint = if (lesson.isLocked) CourseHubPalette.AuroraAmber else CourseHubPalette.AuroraLime,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (idx > 0) {
                                    IconButton(
                                        onClick = { viewModel.moveLesson(courseId, chapterLessons, idx, moveUp = true) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", tint = glass.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (idx < chapterLessons.lastIndex) {
                                    IconButton(
                                        onClick = { viewModel.moveLesson(courseId, chapterLessons, idx, moveUp = false) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", tint = glass.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        pendingConfirm = PendingConfirmAction(
                                            title = "Delete Lecture?",
                                            message = "Are you sure you want to permanently delete lecture '${lesson.title}'?",
                                            confirmLabel = "Delete Lecture",
                                            onConfirm = { viewModel.deleteLesson(courseId, lesson.id) }
                                        )
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete lecture", tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                if (chapterDocs.isNotEmpty()) {
                    item {
                        Text(
                            "Chapter Materials / PDFs (${chapterDocs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textSecondary
                        )
                    }
                    items(chapterDocs, key = { "doc_${it.id}" }) { doc ->
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = glass.accentPrimary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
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
                                IconButton(
                                    onClick = {
                                        pendingConfirm = PendingConfirmAction(
                                            title = "Delete PDF?",
                                            message = "Are you sure you want to permanently delete '${doc.title}'?",
                                            confirmLabel = "Delete PDF",
                                            onConfirm = { viewModel.deleteDocument(doc.id) }
                                        )
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete PDF", tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // LEVEL 1 (MULTI-SUBJECT): SUBJECTS LIST (e.g. Physics, Chemistry, ICT)
            // =========================================================================
            isMultiSubject && activeSubject == null -> {
                val unassignedModules = courseModules.filter { it.subjectId == null }

                item {
                    PrismaticPillButton(
                        text = "+ Add Subject (Physics, Chemistry, ICT...)",
                        onClick = {
                            editingSubject = null
                            subjectTitleInput = ""
                            showSubjectDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (courseSubjects.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Multi-Subject Course Ready", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(
                                    "Add subjects like Physics, Chemistry, Higher Math, or ICT. Tap any subject to manage its chapters and lectures.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(courseSubjects, key = { "subj_${it.id}" }) { subj ->
                        val subjChapters = courseModules.filter { it.subjectId == subj.id }
                        val subjChapterIds = subjChapters.map { it.id }.toSet()
                        val subjLecturesCount = courseLessons.count { it.moduleId in subjChapterIds }

                        LiquidGlassCard(
                            onClick = { selectedSubjectId = subj.id },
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
                                        text = subj.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = glass.textPrimary
                                    )
                                    Text(
                                        text = "${subjChapters.size} ${if (subjChapters.size == 1) "Chapter" else "Chapters"} • $subjLecturesCount ${if (subjLecturesCount == 1) "Lecture" else "Lectures"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingSubject = subj
                                        subjectTitleInput = subj.title
                                        showSubjectDialog = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename subject", tint = glass.accentPrimary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        pendingConfirm = PendingConfirmAction(
                                            title = "Delete Subject?",
                                            message = "Are you sure you want to permanently delete subject '${subj.title}' and all chapters/lectures inside it?",
                                            confirmLabel = "Delete Subject",
                                            onConfirm = { viewModel.deleteSubject(subj.id) }
                                        )
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete subject", tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(18.dp))
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Open subject", tint = glass.textSecondary)
                            }
                        }
                    }
                }

                // Show any legacy/unassigned chapters so nothing is ever hidden
                if (unassignedModules.isNotEmpty()) {
                    item {
                        Text(
                            "Other / Unassigned Chapters (${unassignedModules.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textSecondary
                        )
                    }
                    items(unassignedModules, key = { "unassigned_${it.id}" }) { mod ->
                        val modLessonCount = courseLessons.count { it.moduleId == mod.id }
                        LiquidGlassCard(
                            onClick = { selectedChapterId = mod.id },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = CourseHubPalette.AuroraAmber, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mod.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    Text("$modLessonCount Lectures", fontSize = 12.sp, color = glass.textSecondary)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = glass.textSecondary)
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // LEVEL 2 (OR LEVEL 1 FOR SINGLE-SUBJECT): CHAPTERS LIST
            // =========================================================================
            else -> {
                val visibleChapters = if (isMultiSubject && activeSubject != null) {
                    courseModules.filter { it.subjectId == activeSubject.id }
                } else {
                    courseModules
                }

                item {
                    PrismaticPillButton(
                        text = if (activeSubject != null) "+ Add Chapter to ${activeSubject.title}" else "+ Add Chapter / Topic",
                        onClick = {
                            editingModule = null
                            chapterTitleInput = ""
                            showChapterDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (visibleChapters.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("No Chapters Yet", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(
                                    "Add chapters like 'Chapter 1: Vector' or 'Chapter 2: Physical Optics'. Tap any chapter to add line-by-line lectures.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(visibleChapters, key = { "chap_${it.id}" }) { mod ->
                        val modLessonCount = courseLessons.count { it.moduleId == mod.id }
                        val modDocCount = courseDocs.count { it.category.equals(mod.title, ignoreCase = true) }

                        LiquidGlassCard(
                            onClick = { selectedChapterId = mod.id },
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
                                        text = mod.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = glass.textPrimary
                                    )
                                    Text(
                                        text = "$modLessonCount ${if (modLessonCount == 1) "Lecture" else "Lectures"} • $modDocCount ${if (modDocCount == 1) "PDF" else "PDFs"}",
                                        fontSize = 12.sp,
                                        color = glass.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingModule = mod
                                        chapterTitleInput = mod.title
                                        showChapterDialog = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename chapter", tint = glass.accentPrimary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        pendingConfirm = PendingConfirmAction(
                                            title = "Delete Chapter?",
                                            message = "Are you sure you want to permanently delete chapter '${mod.title}' and all lectures inside it?",
                                            confirmLabel = "Delete Chapter",
                                            onConfirm = { viewModel.deleteModule(mod.id) }
                                        )
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete chapter", tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(18.dp))
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Open chapter", tint = glass.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Rename Subject Dialog
    if (showSubjectDialog) {
        AlertDialog(
            onDismissRequest = { showSubjectDialog = false },
            title = { Text(if (editingSubject == null) "Add Subject" else "Rename Subject") },
            text = {
                GlassTextField(
                    value = subjectTitleInput,
                    onValueChange = { subjectTitleInput = it },
                    label = "e.g. Physics, Chemistry, Higher Math, ICT"
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = editingSubject
                    if (target == null) {
                        viewModel.addSubject(courseId, subjectTitleInput) { showSubjectDialog = false }
                    } else {
                        viewModel.updateSubject(target.id, subjectTitleInput) { showSubjectDialog = false }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSubjectDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Add / Rename Chapter Dialog
    if (showChapterDialog) {
        AlertDialog(
            onDismissRequest = { showChapterDialog = false },
            title = { Text(if (editingModule == null) "Add Chapter / Topic" else "Rename Chapter / Topic") },
            text = {
                GlassTextField(
                    value = chapterTitleInput,
                    onValueChange = { chapterTitleInput = it },
                    label = "e.g. Chapter 1: Vector or Physical Optics"
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = editingModule
                    if (target == null) {
                        viewModel.addModule(courseId, chapterTitleInput, activeSubject?.id) { showChapterDialog = false }
                    } else {
                        viewModel.updateModule(target.id, chapterTitleInput) { showChapterDialog = false }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showChapterDialog = false }) { Text("Cancel") }
            }
        )
    }

    pendingConfirm?.let { action ->
        AdminConfirmActionDialog(
            action = action,
            onDismiss = { pendingConfirm = null }
        )
    }

    // Unified Add / Edit Lecture Bottom Sheet (Video + Google Drive Slide OR Direct PDF)
    lectureSheetModule?.let { mod ->
        ModalBottomSheet(
            onDismissRequest = { lectureSheetModule = null; editingLesson = null },
            containerColor = glass.baseBg.copy(alpha = 0.96f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .imePadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (editingLesson == null) "Add Lecture to ${mod.title}" else "Edit Lecture",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { lectureSheetModule = null; editingLesson = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = glass.textSecondary)
                    }
                }

                GlassTextField(
                    value = lectureTitleInput,
                    onValueChange = { lectureTitleInput = it },
                    label = "Lecture Title",
                    placeholder = "Lecture 01: Introduction"
                )
                GlassTextField(
                    value = lectureYoutubeInput,
                    onValueChange = { lectureYoutubeInput = it },
                    label = "YouTube Video URL",
                    placeholder = "https://youtu.be/..."
                )
                GlassTextField(
                    value = lectureDescInput,
                    onValueChange = { lectureDescInput = it },
                    label = "Lecture Description & Links (Optional)",
                    placeholder = "Notes or https:// links (auto-clickable for students)",
                    singleLine = false
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Free Preview Lecture", color = glass.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    LiquidDropletSwitch(checked = lecturePreviewToggle, onCheckedChange = { lecturePreviewToggle = it })
                }

                HorizontalDivider(color = glass.glassBorder)
                Text("Lecture Slide / Notes (Optional)", style = MaterialTheme.typography.labelMedium, color = glass.textSecondary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(
                        "none" to "None",
                        "drive" to "Google Drive Link",
                        "pdf" to "Upload PDF"
                    ).forEach { (key, label) ->
                        val selected = lectureSlideMode == key
                        GlassBadge(
                            text = if (selected) "✓ $label" else label,
                            color = if (selected) glass.accentPrimary else glass.textSecondary,
                            modifier = Modifier.clickable {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                lectureSlideMode = key
                            }
                        )
                    }
                }

                if (lectureSlideMode == "drive") {
                    GlassTextField(
                        value = lectureSlideTitleInput,
                        onValueChange = { lectureSlideTitleInput = it },
                        label = "Slide Title (optional)",
                        placeholder = "Lecture 01 Class Slide"
                    )
                    GlassTextField(
                        value = lectureSlideUrlInput,
                        onValueChange = { lectureSlideUrlInput = it },
                        label = "Google Drive Share Link",
                        placeholder = "https://drive.google.com/file/d/..."
                    )
                } else if (lectureSlideMode == "pdf") {
                    GlassTextField(
                        value = lectureSlideTitleInput,
                        onValueChange = { lectureSlideTitleInput = it },
                        label = "Slide / PDF Title",
                        placeholder = "Lecture 01 Notes PDF"
                    )
                    GlassBadge("Strict View-Only • In-App Watermarked Reader", CourseHubPalette.AuroraAmber)
                    OutlinedButton(
                        onClick = {
                            lecturePdfPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = glass.accentPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                lectureSlidePdfName.isNotBlank() -> lectureSlidePdfName
                                !editingLesson?.documentId.isNullOrBlank() -> "Replace Attached PDF (Already Attached)"
                                else -> "Choose PDF / DOCX (Up to 50 MB)"
                            },
                            color = glass.accentPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val resolvedDriveUrl = if (lectureSlideMode == "drive") lectureSlideUrlInput.trim().ifBlank { null } else null
                    val resolvedPdfUri = if (lectureSlideMode == "pdf") lectureSlidePdfUri else null
                    val resolvedExistingDocId = if (lectureSlideMode == "pdf") editingLesson?.documentId else null
                    val resolvedSlideTitle = if (lectureSlideMode == "none") null else lectureSlideTitleInput.trim().ifBlank { null }

                    OutlinedButton(
                        enabled = !state.isSaving,
                        onClick = {
                            val targetLesson = editingLesson
                            if (targetLesson == null) {
                                viewModel.addLesson(
                                    courseId = courseId,
                                    moduleId = mod.id,
                                    title = lectureTitleInput,
                                    youtubeUrl = lectureYoutubeInput,
                                    isPreview = lecturePreviewToggle,
                                    description = lectureDescInput,
                                    slideUrl = resolvedDriveUrl,
                                    slideTitle = resolvedSlideTitle,
                                    slidePdfUri = resolvedPdfUri,
                                    slidePdfName = lectureSlidePdfName,
                                    chapterTitle = mod.title
                                ) {
                                    lectureSheetModule = null
                                    lectureTitleInput = ""
                                    lectureYoutubeInput = ""
                                    lectureDescInput = ""
                                    lectureSlideUrlInput = ""
                                    lectureSlideTitleInput = ""
                                    lectureSlidePdfUri = null
                                    lectureSlidePdfName = ""
                                }
                            } else {
                                viewModel.updateLesson(
                                    courseId = courseId,
                                    lessonId = targetLesson.id,
                                    title = lectureTitleInput,
                                    youtubeUrl = lectureYoutubeInput,
                                    isPreview = lecturePreviewToggle,
                                    description = lectureDescInput,
                                    slideUrl = resolvedDriveUrl,
                                    slideTitle = resolvedSlideTitle,
                                    existingDocumentId = resolvedExistingDocId,
                                    slidePdfUri = resolvedPdfUri,
                                    slidePdfName = lectureSlidePdfName,
                                    chapterTitle = mod.title
                                ) {
                                    lectureSheetModule = null
                                    editingLesson = null
                                }
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Text(if (state.isSaving) "Saving..." else "Save", color = glass.textPrimary, fontWeight = FontWeight.Bold)
                    }
                    if (editingLesson == null) {
                        PrismaticPillButton(
                            text = "Save & Add Next",
                            loading = state.isSaving,
                            onClick = {
                                viewModel.addLesson(
                                    courseId = courseId,
                                    moduleId = mod.id,
                                    title = lectureTitleInput,
                                    youtubeUrl = lectureYoutubeInput,
                                    isPreview = lecturePreviewToggle,
                                    description = lectureDescInput,
                                    slideUrl = resolvedDriveUrl,
                                    slideTitle = resolvedSlideTitle,
                                    slidePdfUri = resolvedPdfUri,
                                    slidePdfName = lectureSlidePdfName,
                                    chapterTitle = mod.title
                                ) {
                                    lectureTitleInput = ""
                                    lectureYoutubeInput = ""
                                    lectureDescInput = ""
                                    lecturePreviewToggle = false
                                    lectureSlideUrlInput = ""
                                    lectureSlideTitleInput = ""
                                    lectureSlidePdfUri = null
                                    lectureSlidePdfName = ""
                                }
                            },
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                }
            }
        }
    }

    // Optional Chapter-Level PDF Upload Sheet (Uses Direct Supabase Storage - No HTTP 413)
    pdfSheetModule?.let { mod ->
        ModalBottomSheet(
            onDismissRequest = { pdfSheetModule = null },
            containerColor = glass.baseBg.copy(alpha = 0.96f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .imePadding()
            ) {
                Text("Add Chapter PDF to ${mod.title}", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                GlassTextField(pdfTitleInput, { pdfTitleInput = it }, "Document Title (e.g. Practice Sheet)")
                GlassBadge("Strict View-Only • In-App Watermarked Reader", CourseHubPalette.AuroraAmber)
                OutlinedButton(
                    onClick = {
                        chapterPdfPicker.launch(
                            arrayOf(
                                "application/pdf",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = glass.accentPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        pdfPickedName.ifBlank { "Choose PDF or DOCX (Up to 50 MB)" },
                        color = glass.accentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PrismaticPillButton(
                    text = if (state.isUploading) "Uploading..." else "Upload PDF to Chapter",
                    loading = state.isUploading,
                    enabled = pdfPickedUri != null && pdfTitleInput.isNotBlank(),
                    onClick = {
                        val uri = pdfPickedUri ?: return@PrismaticPillButton
                        viewModel.uploadDocument(
                            uri = uri,
                            fileName = pdfPickedName.ifBlank { "sheet.pdf" },
                            courseId = courseId,
                            title = pdfTitleInput,
                            category = mod.title
                        ) {
                            pdfSheetModule = null
                            pdfPickedUri = null
                            pdfPickedName = ""
                            pdfTitleInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showEditCourseSheet && course != null) {
        CourseEditorBottomSheet(
            existing = course,
            isUploading = state.isUploading,
            isSaving = state.isSaving,
            onUploadThumb = { uri, onReady -> viewModel.uploadThumbnail(uri, onReady) },
            onSave = { title, subtitle, price, instructor, level, thumbUrl, desc, structureType, isFree, _ ->
                viewModel.saveCourse(
                    courseId = course.id,
                    title = title,
                    subtitle = subtitle,
                    priceText = price,
                    instructor = instructor,
                    level = level,
                    thumbnailUrl = thumbUrl,
                    description = desc,
                    structureType = structureType,
                    isFree = isFree,
                    publicationStatus = course.publicationStatus,
                    createDefaultChapter = false
                ) {
                    showEditCourseSheet = false
                }
            },
            onDismiss = { showEditCourseSheet = false }
        )
    }
}


private val STAFF_ROLE_KEYS = listOf(
    "super_admin",
    "admin",
    "course_manager",
    "moderator",
    "support_staff"
)

private fun AdminStudentDto.isStaffAccount(): Boolean =
    roles.any { it.lowercase() in STAFF_ROLE_KEYS }

private fun String.toReadableRoleName(): String = when (lowercase()) {
    "super_admin" -> "Super Admin"
    "admin" -> "Admin"
    "course_manager" -> "Course Manager"
    "moderator" -> "Moderator"
    "support_staff" -> "Support Staff"
    "student" -> "Student"
    else -> replace("_", " ").replaceFirstChar { it.uppercase() }
}

private data class PendingConfirmAction(
    val title: String,
    val message: String,
    val confirmLabel: String = "Delete",
    val onConfirm: () -> Unit
)

@Composable
private fun AdminConfirmActionDialog(
    action: PendingConfirmAction,
    onDismiss: () -> Unit
) {
    val glass = LocalGlassColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = CourseHubPalette.AuroraCoral
            )
        },
        title = {
            Text(
                text = action.title,
                color = glass.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = action.message,
                color = glass.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val run = action.onConfirm
                    onDismiss()
                    run()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CourseHubPalette.AuroraCoral,
                    contentColor = androidx.compose.ui.graphics.Color.White
                )
            ) {
                Text(action.confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = glass.textSecondary)
            }
        },
        containerColor = glass.baseBg
    )
}
