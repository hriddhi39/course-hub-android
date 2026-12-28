package com.coursehub.hriddhi.lms

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.coursehub.hriddhi.lms.feature.notifications.CourseHubFirebaseMessagingService
import com.coursehub.hriddhi.lms.navigation.AppDeepLinkRequest
import com.coursehub.hriddhi.lms.navigation.CourseHubAppRoot
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val pendingDeepLink = mutableStateOf<AppDeepLinkRequest?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        requestNotificationPermissionIfNeeded()
        handleNotificationIntent(intent)

        setContent {
            CourseHubAppRoot(
                deepLink = pendingDeepLink.value,
                onDeepLinkConsumed = {
                    pendingDeepLink.value = null
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val extras = intent.extras
        fun extraString(vararg keys: String): String? {
            if (extras == null) return null
            for (k in keys) {
                val v = extras.getString(k)?.trim()
                if (!v.isNullOrBlank()) return v
            }
            return null
        }

        val type = extraString(
            CourseHubFirebaseMessagingService.EXTRA_NOTIFICATION_TYPE,
            "type",
            "notification_type"
        )
        val linkUrl = extraString(
            CourseHubFirebaseMessagingService.EXTRA_LINK_URL,
            "linkUrl",
            "link_url"
        ) ?: intent.dataString?.trim()?.takeIf { it.isNotBlank() }
        val courseId = extraString(
            CourseHubFirebaseMessagingService.EXTRA_COURSE_ID,
            "courseId",
            "course_id"
        )
        val lessonId = extraString(
            CourseHubFirebaseMessagingService.EXTRA_LESSON_ID,
            "lessonId",
            "lesson_id"
        )
        val convId = extraString(
            CourseHubFirebaseMessagingService.EXTRA_CONVERSATION_ID,
            "conversationId",
            "conversation_id"
        )
        val peerName = extraString(
            CourseHubFirebaseMessagingService.EXTRA_PEER_NAME,
            "peerName",
            "studentName",
            "student_name"
        )

        val request = AppDeepLinkRequest(
            type = type,
            linkUrl = linkUrl,
            courseId = courseId,
            lessonId = lessonId,
            conversationId = convId,
            peerName = peerName
        )
        if (request.hasTarget) {
            pendingDeepLink.value = request
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
