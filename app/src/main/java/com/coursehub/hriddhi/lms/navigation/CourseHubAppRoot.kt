package com.coursehub.hriddhi.lms.navigation

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.network.ConnectivityMonitor
import com.coursehub.hriddhi.lms.core.preferences.AppPreferencesState
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
import com.coursehub.hriddhi.lms.core.security.SecureScreenEffect
import com.coursehub.hriddhi.lms.data.repository.AdminRepository
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.ChatRepository
import com.coursehub.hriddhi.lms.data.repository.PresenceRepository
import com.coursehub.hriddhi.lms.data.repository.StudentRepository
import com.coursehub.hriddhi.lms.feature.admin.AdminControlCenterScreen
import com.coursehub.hriddhi.lms.feature.admin.AdminCourseCurriculumScreen
import com.coursehub.hriddhi.lms.feature.auth.*
import com.coursehub.hriddhi.lms.feature.chat.DirectChatScreen
import com.coursehub.hriddhi.lms.feature.documents.DocumentsVaultScreen
import com.coursehub.hriddhi.lms.feature.documents.ProtectedDocumentViewerScreen
import com.coursehub.hriddhi.lms.feature.notifications.NotificationsScreen
import com.coursehub.hriddhi.lms.feature.settings.*
import com.coursehub.hriddhi.lms.feature.student.CourseDetailAndClassroomScreen
import com.coursehub.hriddhi.lms.feature.student.MarketplaceScreen
import com.coursehub.hriddhi.lms.feature.student.MyCoursesScreen
import com.coursehub.hriddhi.lms.feature.student.StudentDashboardScreen
import com.coursehub.hriddhi.lms.feature.superadmin.SuperAdminScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.absoluteValue

@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val adminRepository: AdminRepository,
    private val preferences: UserPreferences,
    private val presenceRepository: PresenceRepository,
    connectivityMonitor: ConnectivityMonitor,
    private val studentRepository: StudentRepository,
    chatRepository: ChatRepository
) : ViewModel() {

    val isInitializing = authRepository.isInitializing
    val session = authRepository.sessionState
    val toastEvents = authRepository.toastEvents
    val prefs = preferences.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())
    val isOnline = connectivityMonitor.isOnline
    val pendingSyncCount = studentRepository.observePendingSyncCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val unreadAdminChatCount = chatRepository.observeConversations()
        .map { list -> list.sumOf { it.unreadByAdmin } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    @Volatile
    private var lastForegroundPingMs: Long = 0L

    init {
        viewModelScope.launch { authRepository.bootstrapSession() }
    }

    fun togglePrivacyBlur() {
        viewModelScope.launch {
            preferences.setPrivacyBlurEnabled(!prefs.value.privacyBlurEnabled)
        }
    }

    /**
     * Egress-optimized foreground resume handler:
     * - Throttles presence & session verification pings to >= 2 minutes
     * - Throttles dashboard catalog sync to >= 5 minutes (Pull-to-Refresh / Manual Refresh always refreshes immediately)
     */
    fun onAppForegrounded(forceInitialSync: Boolean = false) {
        val active = session.value ?: return
        val uid = active.userId
        val now = System.currentTimeMillis()
        val shouldPing = forceInitialSync || (now - lastForegroundPingMs >= 120_000L)

        if (shouldPing) {
            lastForegroundPingMs = now
            viewModelScope.launch {
                presenceRepository.markOnline(uid, isLogin = false)
                if (active.isAdmin) {
                    adminRepository.sendStaffPresenceHeartbeat(activeRoute = "Android App")
                }
                authRepository.syncTelemetryIfNeeded()
                if (!forceInitialSync) {
                    authRepository.verifySingleDeviceSessionNow()
                }
            }
        }
        if (forceInitialSync) {
            studentRepository.syncNow(uid)
        } else {
            studentRepository.syncIfStale(uid, minIntervalMs = 5 * 60_000L)
        }
    }

    /**
     * Low-egress 3-minute foreground presence heartbeat (replaces 35-second polling).
     * Realtime security channel handles instant session displacement without redundant polling.
     */
    fun sendPresenceHeartbeat() {
        val active = session.value ?: return
        val uid = active.userId
        viewModelScope.launch {
            presenceRepository.sendHeartbeat(uid)
            if (active.isAdmin) {
                adminRepository.sendStaffPresenceHeartbeat(activeRoute = "Android App")
            }
        }
    }

    fun onAppBackgrounded() {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            presenceRepository.markOffline(uid)
        }
    }

    fun signOut() = viewModelScope.launch {
        session.value?.userId?.let { presenceRepository.markOffline(it) }
        authRepository.signOut()
    }
}

object Routes {
    const val MAIN_TABS = "main_tabs"
    const val DASHBOARD = "dashboard"
    const val MY_COURSES = "my_courses"
    const val MARKETPLACE = "marketplace"
    const val DOCUMENTS = "documents"
    const val CHAT = "chat"
    const val ADMIN = "admin"
    const val ADMIN_INBOX = "admin_inbox"
    const val ADMIN_COURSE_CURRICULUM = "admin_course/{courseId}"
    const val SUPER_ADMIN = "super_admin"
    const val SETTINGS = "settings"
    const val SETTINGS_PROFILE = "settings_profile"
    const val SETTINGS_ROLES = "settings_roles"
    const val SETTINGS_APPEARANCE = "settings_appearance"
    const val SETTINGS_THEME_STYLE = "settings_theme_style"
    const val NOTIFICATIONS = "notifications"
    const val COURSE_DETAIL = "course/{courseId}?lessonId={lessonId}"
    const val DOC_VIEWER = "doc/{docId}"
    const val CONVERSATION = "conversation/{conversationId}/{peerName}"
}

data class AppDeepLinkRequest(
    val type: String? = null,
    val linkUrl: String? = null,
    val courseId: String? = null,
    val lessonId: String? = null,
    val conversationId: String? = null,
    val peerName: String? = null,
    val nonce: Long = System.nanoTime()
) {
    val hasTarget: Boolean
        get() = !type.isNullOrBlank() ||
            !linkUrl.isNullOrBlank() ||
            !courseId.isNullOrBlank() ||
            !lessonId.isNullOrBlank() ||
            !conversationId.isNullOrBlank()
}

@Composable
fun CourseHubAppRoot(
    deepLink: AppDeepLinkRequest? = null,
    deepLinkConversationId: String? = null,
    deepLinkPeerName: String? = null,
    onDeepLinkConsumed: () -> Unit,
    rootViewModel: AppRootViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by rootViewModel.prefs.collectAsState()
    val initializing by rootViewModel.isInitializing.collectAsState()
    val session by rootViewModel.session.collectAsState()
    val isOnline by rootViewModel.isOnline.collectAsState()
    val pendingSync by rootViewModel.pendingSyncCount.collectAsState()
    val unreadAdminChats by rootViewModel.unreadAdminChatCount.collectAsState()
    val pendingUpdate by settingsViewModel.availableUpdate.collectAsState()
    val showUpdateDialog by settingsViewModel.showUpdateDialog.collectAsState()
    val updateDownloadState by settingsViewModel.downloadState.collectAsState()

    var activeToast by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var requestedAdminTab by remember { mutableStateOf("Analytics") }

    // Low-Egress Lifecycle Presence + 3-Minute Heartbeat (180s)
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner, session?.userId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    rootViewModel.onAppForegrounded(forceInitialSync = false)
                    settingsViewModel.checkForUpdates(silentIfUpToDate = true)
                }
                Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                    rootViewModel.onAppBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Run full initial sync ONCE per user session (never re-trigger forceInitialSync on every app resume)
    LaunchedEffect(session?.userId) {
        if (session?.userId == null) return@LaunchedEffect
        rootViewModel.onAppForegrounded(forceInitialSync = true)
    }

    // Calm 2-minute presence heartbeat loop while app is in foreground (matches Web & 270s server TTL)
    LaunchedEffect(session?.userId, isAppInForeground) {
        if (session?.userId == null) return@LaunchedEffect
        if (isAppInForeground) {
            while (isActive && isAppInForeground) {
                delay(120_000L) // 2-minute heartbeat (strictly inside 270s online TTL)
                rootViewModel.sendPresenceHeartbeat()
            }
        }
    }

    LaunchedEffect(session?.userId, isOnline) {
        if (isOnline && session?.userId != null) {
            settingsViewModel.checkForUpdates(silentIfUpToDate = true)
        }
    }

    LaunchedEffect(Unit) {
        rootViewModel.toastEvents.collect { toast ->
            activeToast = toast
            delay(3200)
            activeToast = null
        }
    }

    CourseHubTheme(
        darkTheme = prefs.darkTheme,
        userReducedMotion = prefs.reducedMotion,
        hapticsEnabled = prefs.hapticsEnabled,
        privacyBlurEnabled = prefs.privacyBlurEnabled,
        accentTint = prefs.accentTint,
        uiStyle = prefs.uiStyle,
        waterQuality = prefs.waterQuality,
        isAppInForeground = isAppInForeground
    ) {
        SecureScreenEffect(enabled = session?.isAdmin != true)

        when {
            pendingUpdate?.isMandatory == true -> {
                MandatoryUpdateBlockingScreen(
                    update = pendingUpdate!!,
                    downloadState = updateDownloadState,
                    updateManager = settingsViewModel.updateManager,
                    onDownload = { settingsViewModel.startUpdateDownload(pendingUpdate!!) },
                    onRecheck = { settingsViewModel.checkForUpdates(silentIfUpToDate = false) }
                )
            }
            initializing && session == null -> {
                LiquidAmbientBackground {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LocalGlassColors.current.accentPrimary)
                    }
                }
            }
            session == null -> {
                var showRegister by remember { mutableStateOf(false) }
                if (showRegister) {
                    RegisterScreen(onNavigateLogin = { showRegister = false })
                } else {
                    LoginScreen(onNavigateRegister = { showRegister = true })
                }
            }
            session!!.isSuspended -> {
                SuspendedAccountScreen(
                    reason = session!!.profile.suspendedReason,
                    onSignOut = rootViewModel::signOut
                )
            }
            session!!.requiresPasswordChange -> {
                ForcePasswordChangeScreen()
            }
            session!!.isInMaintenance -> {
                MaintenanceScreen(
                    message = session!!.settings.maintenanceMessage,
                    onSignOut = rootViewModel::signOut
                )
            }
            else -> {
                val activeSession = session!!
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val coroutineScope = rememberCoroutineScope()

                // Effective deep link supports both structured AppDeepLinkRequest and legacy conversationId params
                val effectiveDeepLink = deepLink ?: deepLinkConversationId?.takeIf { it.isNotBlank() }?.let {
                    AppDeepLinkRequest(conversationId = it, peerName = deepLinkPeerName)
                }

                // Exact 4-tab frosted floating pill matching screenshots: Home, Courses, Vault, Settings
                val bottomItems = remember {
                    listOf(
                        GlassNavItem(Routes.DASHBOARD, "Home", LucideIcons.House),
                        GlassNavItem(Routes.MARKETPLACE, "Courses", LucideIcons.Compass),
                        GlassNavItem(Routes.DOCUMENTS, "Vault", LucideIcons.FileText),
                        GlassNavItem(Routes.SETTINGS, "Settings", LucideIcons.SlidersHorizontal)
                    )
                }

                val pagerState = rememberPagerState(initialPage = 0, pageCount = { bottomItems.size })
                val settingsSubRoutes = setOf(
                    Routes.SETTINGS_PROFILE,
                    Routes.SETTINGS_ROLES,
                    Routes.SETTINGS_APPEARANCE,
                    Routes.SETTINGS_THEME_STYLE
                )
                val showBottomBar = currentRoute == Routes.MAIN_TABS || currentRoute in settingsSubRoutes

                fun jumpToTab(index: Int) {
                    coroutineScope.launch {
                        if (currentRoute != Routes.MAIN_TABS) {
                            navController.popBackStack(Routes.MAIN_TABS, inclusive = false)
                        }
                        pagerState.animateScrollToPage(
                            page = index.coerceIn(0, bottomItems.lastIndex),
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMediumLow,
                                dampingRatio = Spring.DampingRatioNoBouncy
                            )
                        )
                    }
                }

                fun openStudentCourse(courseId: String, lessonId: String? = null) {
                    val encodedLesson = Uri.encode(lessonId.orEmpty())
                    navController.navigate("course/$courseId?lessonId=$encodedLesson")
                }

                fun openFloatingChatAction() {
                    if (activeSession.canAccessInbox) {
                        requestedAdminTab = "Inbox"
                        navController.navigate(Routes.ADMIN_INBOX)
                    } else {
                        navController.navigate(Routes.CHAT)
                    }
                }

                fun resolveAdminTabFromLink(link: String, notifType: String): String {
                    val lower = link.lowercase()
                    return when {
                        notifType == "enrollment_request" || lower.contains("enrollment") -> "Enrollments"
                        lower.contains("inbox") || lower.contains("chat") || lower.contains("message") -> "Inbox"
                        lower.contains("student") -> "Students"
                        lower.contains("course") || lower.contains("lesson") -> "Courses & Videos"
                        lower.contains("document") || lower.contains("vault") -> "PDF & DOCX Vault"
                        lower.contains("announcement") -> "Announcements"
                        lower.contains("update") -> "App Updates"
                        notifType == "staff_alert" || lower.contains("staff") -> "Staff Activity"
                        lower.contains("role") || lower.contains("rbac") -> "Custom Roles"
                        else -> "Analytics"
                    }
                }

                fun routeAppDeepLink(req: AppDeepLinkRequest, popCurrentFirst: Boolean = false) {
                    val link = req.linkUrl.orEmpty().trim()
                    val notifType = req.type.orEmpty().trim().lowercase()
                    val resolvedConvId = req.conversationId?.takeIf { it.isNotBlank() }
                        ?: Regex("(?:conversationId|conversation_id)=([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE)
                            .find(link)?.groupValues?.getOrNull(1)
                    val resolvedCourseId = req.courseId?.takeIf { it.isNotBlank() }
                        ?: Regex("(?:courseId|course_id)=([a-zA-Z0-9_-]+)|/(?:courses|learn|classroom)/([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE)
                            .find(link)?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
                            ?.takeIf { it.isNotBlank() }
                    val resolvedLessonId = req.lessonId?.takeIf { it.isNotBlank() }
                        ?: Regex("(?:lessonId|lesson_id)=([a-zA-Z0-9_-]+)|/lessons/([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE)
                            .find(link)?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
                            ?.takeIf { it.isNotBlank() }
                    val resolvedDocId = Regex("(?:docId|documentId|document_id)=([a-zA-Z0-9_-]+)|/documents/([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE)
                        .find(link)?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
                        ?.takeIf { it.isNotBlank() }
                    val isAdminTarget = link.contains("/admin", ignoreCase = true) ||
                        notifType == "enrollment_request" ||
                        notifType == "staff_alert"

                    when {
                        resolvedConvId != null -> {
                            if (popCurrentFirst) navController.popBackStack()
                            val safeName = Uri.encode(req.peerName?.takeIf { it.isNotBlank() } ?: "Student")
                            navController.navigate("conversation/$resolvedConvId/$safeName") {
                                launchSingleTop = true
                            }
                        }
                        resolvedDocId != null -> {
                            if (popCurrentFirst) navController.popBackStack()
                            navController.navigate("doc/$resolvedDocId") {
                                launchSingleTop = true
                            }
                        }
                        resolvedCourseId != null -> {
                            if (popCurrentFirst) navController.popBackStack()
                            if (isAdminTarget && activeSession.canManageCourses && !link.contains("/learn", ignoreCase = true)) {
                                navController.navigate("admin_course/$resolvedCourseId") {
                                    launchSingleTop = true
                                }
                            } else {
                                openStudentCourse(resolvedCourseId, resolvedLessonId)
                            }
                        }
                        isAdminTarget && activeSession.isAdmin -> {
                            if (popCurrentFirst) navController.popBackStack()
                            requestedAdminTab = resolveAdminTabFromLink(link, notifType)
                            navController.navigate(Routes.ADMIN) {
                                launchSingleTop = true
                            }
                        }
                        notifType.contains("document") || link.contains("/documents", ignoreCase = true) -> {
                            jumpToTab(2)
                        }
                        notifType.contains("message") || notifType.contains("reply") || notifType.contains("chat") ||
                            link.contains("/chat", ignoreCase = true) || link.contains("/messages", ignoreCase = true) -> {
                            if (popCurrentFirst) navController.popBackStack()
                            openFloatingChatAction()
                        }
                        notifType.contains("enrollment") || link.contains("/my-courses", ignoreCase = true) -> {
                            if (popCurrentFirst) navController.popBackStack()
                            navController.navigate(Routes.MY_COURSES) {
                                launchSingleTop = true
                            }
                        }
                        notifType.contains("announcement") || link.contains("/announcements", ignoreCase = true) ||
                            link.contains("/notifications", ignoreCase = true) -> {
                            if (popCurrentFirst) {
                                jumpToTab(0)
                            } else {
                                navController.navigate(Routes.NOTIFICATIONS) {
                                    launchSingleTop = true
                                }
                            }
                        }
                        notifType.contains("course") || link.contains("/courses", ignoreCase = true) ||
                            link.contains("/marketplace", ignoreCase = true) -> {
                            jumpToTab(1)
                        }
                        else -> {
                            jumpToTab(0)
                        }
                    }
                }

                LaunchedEffect(effectiveDeepLink?.nonce, activeSession.userId) {
                    val target = effectiveDeepLink ?: return@LaunchedEffect
                    if (target.hasTarget) {
                        routeAppDeepLink(target, popCurrentFirst = false)
                        onDeepLinkConsumed()
                    }
                }

                val isVideoClassroomRoute = currentRoute?.startsWith("course/") == true
                LiquidAmbientBackground(allowShaderDisplacement = !isVideoClassroomRoute) {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            OfflineStatusBanner(isOffline = !isOnline, pendingSyncCount = pendingSync)

                            val reducedNav = prefs.reducedMotion
                            NavHost(
                                navController = navController,
                                startDestination = Routes.MAIN_TABS,
                                enterTransition = {
                                    if (reducedNav) EnterTransition.None
                                    else fadeIn(CourseHubMotion.pageEnterTween(260)) +
                                        slideInHorizontally(CourseHubMotion.pageEnterTween(320)) { it / 8 }
                                },
                                exitTransition = {
                                    if (reducedNav) ExitTransition.None
                                    else fadeOut(CourseHubMotion.pageExitTween(200))
                                },
                                popEnterTransition = {
                                    if (reducedNav) EnterTransition.None
                                    else fadeIn(CourseHubMotion.pageEnterTween(240)) +
                                        slideInHorizontally(CourseHubMotion.pageEnterTween(300)) { -it / 10 }
                                },
                                popExitTransition = {
                                    if (reducedNav) ExitTransition.None
                                    else fadeOut(CourseHubMotion.pageExitTween(180)) +
                                        slideOutHorizontally(CourseHubMotion.pageExitTween(260)) { it / 8 }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(Routes.MAIN_TABS) {
                                    HorizontalPager(
                                        state = pagerState,
                                        beyondViewportPageCount = 1,
                                        modifier = Modifier.fillMaxSize()
                                    ) { page ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    val pageDist = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                                        .absoluteValue.coerceIn(0f, 1f)
                                                    val s = 1f - (0.025f * pageDist)
                                                    scaleX = s
                                                    scaleY = s
                                                    alpha = 1f - (0.14f * pageDist)
                                                }
                                        ) {
                                            when (page) {
                                                0 -> StudentDashboardScreen(
                                                    onOpenCourse = { id, lessonId -> openStudentCourse(id, lessonId) },
                                                    onOpenMarketplace = { jumpToTab(1) },
                                                    onOpenMyCourses = { navController.navigate(Routes.MY_COURSES) },
                                                    onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) }
                                                )
                                                1 -> MarketplaceScreen(
                                                    onOpenCourseDetail = { id -> openStudentCourse(id, null) },
                                                    onOpenBookmarkedLesson = { cid, lid -> openStudentCourse(cid, lid) }
                                                )
                                                2 -> DocumentsVaultScreen(
                                                    onOpenViewer = { docId -> navController.navigate("doc/$docId") }
                                                )
                                                3 -> SettingsScreen(
                                                    onOpenProfile = { navController.navigate(Routes.SETTINGS_PROFILE) },
                                                    onOpenRoles = { navController.navigate(Routes.SETTINGS_ROLES) },
                                                    onOpenAppearance = { navController.navigate(Routes.SETTINGS_APPEARANCE) },
                                                    viewModel = settingsViewModel
                                                )
                                            }
                                        }
                                    }
                                }

                                composable(Routes.SETTINGS_PROFILE) {
                                    ProfileEditScreen(
                                        onBack = { navController.popBackStack() },
                                        viewModel = settingsViewModel
                                    )
                                }
                                composable(Routes.SETTINGS_ROLES) {
                                    RolesScreen(
                                        onBack = { navController.popBackStack() },
                                        onOpenAdminPage = {
                                            requestedAdminTab = "Analytics"
                                            navController.navigate(Routes.ADMIN)
                                        },
                                        viewModel = settingsViewModel
                                    )
                                }
                                composable(Routes.SETTINGS_APPEARANCE) {
                                    AppearanceAndFeedbackScreen(
                                        onBack = { navController.popBackStack() },
                                        onOpenThemeStyle = { navController.navigate(Routes.SETTINGS_THEME_STYLE) },
                                        viewModel = settingsViewModel
                                    )
                                }
                                composable(Routes.SETTINGS_THEME_STYLE) {
                                    ThemeStylePickerScreen(
                                        onBack = { navController.popBackStack() },
                                        viewModel = settingsViewModel
                                    )
                                }

                                // Admin Control Center (UNTOUCHED AdminScreens.kt!)
                                composable(Routes.ADMIN) {
                                    AdminControlCenterScreen(
                                        initialTab = requestedAdminTab,
                                        onOpenConversation = { convId, name ->
                                            navController.navigate("conversation/$convId/${Uri.encode(name)}")
                                        },
                                        onOpenSuperAdmin = { navController.navigate(Routes.SUPER_ADMIN) },
                                        onOpenCourseCurriculum = { cid ->
                                            navController.navigate("admin_course/$cid")
                                        },
                                        onTogglePrivacyBlur = rootViewModel::togglePrivacyBlur
                                    )
                                }
                                composable(Routes.ADMIN_INBOX) {
                                    AdminControlCenterScreen(
                                        initialTab = "Inbox",
                                        onOpenConversation = { convId, name ->
                                            navController.navigate("conversation/$convId/${Uri.encode(name)}")
                                        },
                                        onOpenSuperAdmin = { navController.navigate(Routes.SUPER_ADMIN) },
                                        onOpenCourseCurriculum = { cid ->
                                            navController.navigate("admin_course/$cid")
                                        },
                                        onTogglePrivacyBlur = rootViewModel::togglePrivacyBlur
                                    )
                                }

                                composable(Routes.MY_COURSES) {
                                    MyCoursesScreen(
                                        onOpenCourse = { id, lessonId -> openStudentCourse(id, lessonId) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.CHAT) {
                                    DirectChatScreen(
                                        explicitConversationId = null,
                                        peerTitle = "Course Hub Admin",
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(
                                    route = Routes.ADMIN_COURSE_CURRICULUM,
                                    arguments = listOf(navArgument("courseId") { type = NavType.StringType })
                                ) { entry ->
                                    val cid = entry.arguments?.getString("courseId").orEmpty()
                                    AdminCourseCurriculumScreen(
                                        courseId = cid,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.SUPER_ADMIN) {
                                    SuperAdminScreen(
                                        onBack = { navController.popBackStack() },
                                        onOpenAdminTab = { tabName ->
                                            requestedAdminTab = tabName
                                            navController.navigate(Routes.ADMIN) {
                                                popUpTo(Routes.ADMIN) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        }
                                    )
                                }
                                composable(Routes.NOTIFICATIONS) {
                                    NotificationsScreen(
                                        onBack = { navController.popBackStack() },
                                        onNotificationClick = { notif ->
                                            routeAppDeepLink(
                                                req = AppDeepLinkRequest(
                                                    type = notif.type,
                                                    linkUrl = notif.linkUrl,
                                                    peerName = notif.title
                                                ),
                                                popCurrentFirst = true
                                            )
                                        }
                                    )
                                }
                                composable(
                                    route = Routes.COURSE_DETAIL,
                                    arguments = listOf(
                                        navArgument("courseId") { type = NavType.StringType },
                                        navArgument("lessonId") {
                                            type = NavType.StringType
                                            defaultValue = ""
                                        }
                                    )
                                ) { entry ->
                                    val cid = entry.arguments?.getString("courseId").orEmpty()
                                    val lid = entry.arguments?.getString("lessonId")?.takeIf { it.isNotBlank() }
                                    CourseDetailAndClassroomScreen(
                                        courseId = cid,
                                        initialLessonId = lid,
                                        onBack = { navController.popBackStack() },
                                        onOpenDirectChat = { navController.navigate(Routes.CHAT) },
                                        onOpenDocument = { docId -> navController.navigate("doc/$docId") }
                                    )
                                }
                                composable(
                                    route = Routes.DOC_VIEWER,
                                    arguments = listOf(navArgument("docId") { type = NavType.StringType })
                                ) { entry ->
                                    val docId = entry.arguments?.getString("docId").orEmpty()
                                    ProtectedDocumentViewerScreen(
                                        docId = docId,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(
                                    route = Routes.CONVERSATION,
                                    arguments = listOf(
                                        navArgument("conversationId") { type = NavType.StringType },
                                        navArgument("peerName") { type = NavType.StringType }
                                    )
                                ) { entry ->
                                    val convId = entry.arguments?.getString("conversationId").orEmpty()
                                    val peer = Uri.decode(entry.arguments?.getString("peerName") ?: "Student")
                                    DirectChatScreen(
                                        explicitConversationId = convId,
                                        peerTitle = peer,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }

                        if (showBottomBar) {
                            val selectedBarIndex = if (currentRoute in settingsSubRoutes) 3 else pagerState.currentPage
                            val liveOffset = if (currentRoute in settingsSubRoutes) {
                                3f
                            } else {
                                (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                    .coerceIn(0f, (bottomItems.size - 1).toFloat())
                            }
                            GlassFloatingNavBar(
                                items = bottomItems,
                                selectedIndex = selectedBarIndex,
                                onSelectIndex = { idx -> jumpToTab(idx) },
                                pageOffset = liveOffset,
                                onActionButtonClick = { openFloatingChatAction() },
                                actionButtonIcon = LucideIcons.MessageCircle,
                                actionButtonDescription = if (activeSession.canAccessInbox) "Admin Inbox" else "Message Admin",
                                actionBadgeCount = if (activeSession.canAccessInbox) unreadAdminChats else 0,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }

                        pendingUpdate?.takeIf { !it.isMandatory }?.let { info ->
                            PersistentUpdateBar(
                                update = info,
                                onUpdateNowClick = { settingsViewModel.openUpdateDialog() },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }

                        DynamicGlassToast(
                            message = activeToast?.first,
                            isError = activeToast?.second == true,
                            onDismiss = { activeToast = null },
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                }

                if (showUpdateDialog) {
                    pendingUpdate?.let { info ->
                        AppUpdateDialog(
                            update = info,
                            downloadState = updateDownloadState,
                            updateManager = settingsViewModel.updateManager,
                            onDownload = { settingsViewModel.startUpdateDownload(info) },
                            onDismiss = { settingsViewModel.dismissOptionalUpdate() }
                        )
                    }
                }
            }
        }
    }
}
