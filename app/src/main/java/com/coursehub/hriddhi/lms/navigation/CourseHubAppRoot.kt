package com.coursehub.hriddhi.lms.navigation

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import com.coursehub.hriddhi.lms.core.security.SecureScreenEffect
import kotlin.math.absoluteValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.coursehub.hriddhi.lms.feature.settings.AppUpdateDialog
import com.coursehub.hriddhi.lms.feature.settings.MandatoryUpdateBlockingScreen
import com.coursehub.hriddhi.lms.feature.settings.PersistentUpdateBar
import com.coursehub.hriddhi.lms.feature.settings.SettingsScreen
import com.coursehub.hriddhi.lms.feature.settings.SettingsViewModel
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

    init {
        viewModelScope.launch { authRepository.bootstrapSession() }
    }

    fun togglePrivacyBlur() {
        viewModelScope.launch {
            preferences.setPrivacyBlurEnabled(!prefs.value.privacyBlurEnabled)
        }
    }

    fun onAppForegrounded(isInitialLogin: Boolean = false) {
        val active = session.value ?: return
        val uid = active.userId
        viewModelScope.launch {
            presenceRepository.markOnline(uid, isLogin = isInitialLogin)
            if (active.isAdmin) {
                adminRepository.sendStaffPresenceHeartbeat(activeRoute = "Android App")
            }
            if (!isInitialLogin) {
                authRepository.verifySingleDeviceSessionNow()
            }
        }
        studentRepository.syncNow(uid)
    }

    fun sendPresenceHeartbeat() {
        val active = session.value ?: return
        val uid = active.userId
        viewModelScope.launch {
            presenceRepository.sendHeartbeat(uid)
            if (active.isAdmin) {
                adminRepository.sendStaffPresenceHeartbeat(activeRoute = "Android App")
            }
            authRepository.verifySingleDeviceSessionNow()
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
    const val ADMIN_COURSE_CURRICULUM = "admin_course/{courseId}"
    const val SUPER_ADMIN = "super_admin"
    const val SETTINGS = "settings"
    const val NOTIFICATIONS = "notifications"
    const val COURSE_DETAIL = "course/{courseId}?lessonId={lessonId}"
    const val DOC_VIEWER = "doc/{docId}"
    const val CONVERSATION = "conversation/{conversationId}/{peerName}"
}

@Composable
fun CourseHubAppRoot(
    deepLinkConversationId: String?,
    deepLinkPeerName: String?,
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

    // Battery-friendly Live Presence Lifecycle + 35-second Heartbeat
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner, session?.userId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    rootViewModel.onAppForegrounded(isInitialLogin = false)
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

    LaunchedEffect(session?.userId, isAppInForeground) {
        val uid = session?.userId ?: return@LaunchedEffect
        if (isAppInForeground) {
            // Never overwrite last_login_at on app resume; genuine logins are recorded in AuthRepository.signIn()
            rootViewModel.onAppForegrounded(isInitialLogin = false)
            while (isActive && isAppInForeground) {
                delay(35_000L)
                rootViewModel.sendPresenceHeartbeat()
            }
        }
    }

    LaunchedEffect(session?.userId, isOnline) {
        if (isOnline) {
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
        // Strict global Privacy Display (FLAG_SECURE):
        // ONLY staff roles (Super Admin, Admin, Course Manager, Moderator, Support Staff) are exempt.
        // All students & unauthenticated screens are permanently protected against screenshots & screen recording.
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

                LaunchedEffect(deepLinkConversationId) {
                    if (!deepLinkConversationId.isNullOrBlank()) {
                        val safeName = Uri.encode(deepLinkPeerName ?: "Student")
                        navController.navigate("conversation/$deepLinkConversationId/$safeName")
                        onDeepLinkConsumed()
                    }
                }

                val bottomItems = remember(activeSession.roles, unreadAdminChats) {
                    buildList {
                        add(GlassNavItem(Routes.DASHBOARD, "Home", Icons.Rounded.SpaceDashboard))
                        add(GlassNavItem(Routes.MARKETPLACE, "Courses", Icons.Rounded.Explore))
                        add(GlassNavItem(Routes.DOCUMENTS, "Vault", Icons.Rounded.Description))
                        if (activeSession.isAdmin) {
                            val panelLabel = if (activeSession.isFullAdmin) "Admin" else "Staff"
                            val inboxBadge = if (activeSession.canAccessInbox) unreadAdminChats else 0
                            add(GlassNavItem(Routes.ADMIN, panelLabel, Icons.Rounded.AdminPanelSettings, badgeCount = inboxBadge))
                        } else {
                            add(GlassNavItem(Routes.CHAT, "Chat", Icons.Rounded.ChatBubble))
                        }
                        add(GlassNavItem(Routes.SETTINGS, "Settings", Icons.Rounded.Tune))
                    }
                }

                val pagerState = rememberPagerState(initialPage = 0, pageCount = { bottomItems.size })
                val showBottomBar = currentRoute == Routes.MAIN_TABS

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
                                    else fadeIn(CourseHubMotion.pageEnterTween(280)) +
                                        slideInHorizontally(CourseHubMotion.pageEnterTween(340)) { it / 7 } +
                                        scaleIn(CourseHubMotion.pageEnterTween(340), initialScale = 0.968f)
                                },
                                exitTransition = {
                                    if (reducedNav) ExitTransition.None
                                    else fadeOut(CourseHubMotion.pageExitTween(220)) +
                                        scaleOut(CourseHubMotion.pageExitTween(260), targetScale = 0.972f)
                                },
                                popEnterTransition = {
                                    if (reducedNav) EnterTransition.None
                                    else fadeIn(CourseHubMotion.pageEnterTween(260)) +
                                        slideInHorizontally(CourseHubMotion.pageEnterTween(320)) { -it / 9 } +
                                        scaleIn(CourseHubMotion.pageEnterTween(320), initialScale = 0.972f)
                                },
                                popExitTransition = {
                                    if (reducedNav) ExitTransition.None
                                    else fadeOut(CourseHubMotion.pageExitTween(200)) +
                                        slideOutHorizontally(CourseHubMotion.pageExitTween(280)) { it / 7 }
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
                                                    val s = 1f - (0.03f * pageDist)
                                                    scaleX = s
                                                    scaleY = s
                                                    alpha = 1f - (0.18f * pageDist)
                                                }
                                        ) {
                                        when (page) {
                                            0 -> StudentDashboardScreen(
                                                onOpenCourse = { id, lessonId -> openStudentCourse(id, lessonId) },
                                                onOpenMarketplace = { jumpToTab(1) },
                                                onOpenMyCourses = { navController.navigate(Routes.MY_COURSES) },
                                                onOpenDocuments = { jumpToTab(2) },
                                                onOpenChat = {
                                                    if (activeSession.isAdmin) navController.navigate(Routes.CHAT)
                                                    else jumpToTab(3)
                                                },
                                                onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                                                onOpenAdmin = { if (activeSession.isAdmin) jumpToTab(3) },
                                                onTogglePrivacyBlur = rootViewModel::togglePrivacyBlur
                                            )
                                            1 -> MarketplaceScreen(
                                                onOpenCourseDetail = { id -> openStudentCourse(id, null) }
                                            )
                                            2 -> DocumentsVaultScreen(
                                                onOpenViewer = { docId -> navController.navigate("doc/$docId") }
                                            )
                                            3 -> {
                                                if (activeSession.isAdmin) {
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
                                                } else {
                                                    DirectChatScreen(
                                                        explicitConversationId = null,
                                                        peerTitle = "Course Hub Admin"
                                                    )
                                                }
                                            }
                                            4 -> SettingsScreen(viewModel = settingsViewModel)
                                        }
                                        }
                                    }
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
                                            navController.popBackStack()
                                            jumpToTab(3)
                                        }
                                    )
                                }
                                composable(Routes.NOTIFICATIONS) {
                                    NotificationsScreen(
                                        onBack = { navController.popBackStack() },
                                        onNotificationClick = { notif ->
                                            val link = notif.linkUrl.orEmpty()
                                            val notifType = notif.type.lowercase()
                                            val convMatch = Regex("conversationId=([a-zA-Z0-9-]+)").find(link)?.groupValues?.getOrNull(1)
                                            val courseMatch = Regex("(?:courseId=|/courses/|/learn/)([a-zA-Z0-9-]+)").find(link)?.groupValues?.getOrNull(1)
                                            when {
                                                convMatch != null -> {
                                                    navController.popBackStack()
                                                    navController.navigate("conversation/$convMatch/${Uri.encode(notif.title)}")
                                                }
                                                courseMatch != null -> {
                                                    navController.popBackStack()
                                                    openStudentCourse(courseMatch, null)
                                                }
                                                notifType.contains("document") || link.contains("/documents", ignoreCase = true) -> {
                                                    jumpToTab(2)
                                                }
                                                notifType.contains("message") || notifType.contains("reply") || notifType.contains("chat") || link.contains("/chat", ignoreCase = true) || link.contains("/messages", ignoreCase = true) -> {
                                                    if (activeSession.canAccessInbox) {
                                                        requestedAdminTab = "Inbox"
                                                        jumpToTab(3)
                                                    } else {
                                                        jumpToTab(3)
                                                    }
                                                }
                                                notifType.contains("enrollment") -> {
                                                    navController.popBackStack()
                                                    navController.navigate(Routes.MY_COURSES)
                                                }
                                                else -> {
                                                    jumpToTab(0)
                                                }
                                            }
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
                            val liveOffset = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                .coerceIn(0f, (bottomItems.size - 1).toFloat())
                            GlassFloatingNavBar(
                                items = bottomItems,
                                selectedIndex = pagerState.currentPage,
                                onSelectIndex = { idx -> jumpToTab(idx) },
                                pageOffset = liveOffset,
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
