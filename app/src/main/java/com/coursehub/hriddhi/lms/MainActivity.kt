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
import com.coursehub.hriddhi.lms.navigation.CourseHubAppRoot
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val deepLinkConversationId = mutableStateOf<String?>(null)
    private val deepLinkPeerName = mutableStateOf<String?>(null)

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
                deepLinkConversationId = deepLinkConversationId.value,
                deepLinkPeerName = deepLinkPeerName.value,
                onDeepLinkConsumed = {
                    deepLinkConversationId.value = null
                    deepLinkPeerName.value = null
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
        val extras = intent?.extras ?: return
        val convId = extras.getString(CourseHubFirebaseMessagingService.EXTRA_CONVERSATION_ID)
            ?: extras.getString("conversationId")
        val peerName = extras.getString(CourseHubFirebaseMessagingService.EXTRA_PEER_NAME)
            ?: extras.getString("studentName")
        if (!convId.isNullOrBlank()) {
            deepLinkConversationId.value = convId
            deepLinkPeerName.value = peerName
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
