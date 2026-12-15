package com.coursehub.hriddhi.lms.feature.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.coursehub.hriddhi.lms.MainActivity
import com.coursehub.hriddhi.lms.R
import com.coursehub.hriddhi.lms.core.preferences.UserPreferences
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CourseHubFirebaseMessagingService : FirebaseMessagingService() {

    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var preferences: UserPreferences

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            authRepository.registerFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        serviceScope.launch {
            val prefs = preferences.state.first()
            val data = message.data
            val type = data["type"] ?: "general"

            if ((type == "student_message" || type == "admin_reply") && !prefs.pushMessagesEnabled) {
                return@launch
            }
            if (type == "announcement" && !prefs.pushAnnouncementsEnabled) {
                return@launch
            }

            val conversationId = data["conversationId"]
            val studentName = data["studentName"]
            val preview = data["preview"]
            val unreadCount = data["unreadCount"]?.toIntOrNull() ?: 1
            val messageId = data["messageId"]

            val title = message.notification?.title
                ?: if (type == "student_message") "New Student Message" else "Course Hub"
            val body = message.notification?.body
                ?: if (!studentName.isNullOrBlank() && !preview.isNullOrBlank()) {
                    "$studentName: $preview"
                } else {
                    preview ?: "You have a new update in Course Hub."
                }

            val channelId = if (type == "student_message") {
                CHANNEL_ADMIN_MESSAGES
            } else {
                CHANNEL_STUDENT_UPDATES
            }

            showSystemNotification(
                context = applicationContext,
                channelId = channelId,
                title = title,
                body = body,
                conversationId = conversationId,
                studentName = studentName,
                unreadCount = unreadCount,
                dedupTag = messageId ?: conversationId ?: System.currentTimeMillis().toString()
            )
        }
    }

    companion object {
        const val CHANNEL_ADMIN_MESSAGES = "admin_student_messages"
        const val CHANNEL_STUDENT_UPDATES = "student_updates"
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_PEER_NAME = "extra_peer_name"

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                val adminChannel = NotificationChannel(
                    CHANNEL_ADMIN_MESSAGES,
                    "Student Messages (Admin Alerts)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Instant alerts whenever a student sends a direct message."
                    enableVibration(true)
                    setShowBadge(true)
                }

                val updatesChannel = NotificationChannel(
                    CHANNEL_STUDENT_UPDATES,
                    "Course & Admin Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Enrollment unlocks, announcements, and admin replies."
                    setShowBadge(true)
                }

                nm.createNotificationChannel(adminChannel)
                nm.createNotificationChannel(updatesChannel)
            }
        }

        @SuppressLint("MissingPermission")
        fun showSystemNotification(
            context: Context,
            channelId: String,
            title: String,
            body: String,
            conversationId: String?,
            studentName: String?,
            unreadCount: Int,
            dedupTag: String
        ) {
            createNotificationChannels(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!conversationId.isNullOrBlank()) {
                    putExtra(EXTRA_CONVERSATION_ID, conversationId)
                }
                if (!studentName.isNullOrBlank()) {
                    putExtra(EXTRA_PEER_NAME, studentName)
                }
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                (conversationId ?: dedupTag).hashCode(),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setNumber(unreadCount)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(
                conversationId ?: dedupTag,
                (conversationId ?: dedupTag).hashCode(),
                notification
            )
        }

        /**
         * Immediately clears status-bar push notifications belonging to a conversation
         * once the user opens or views that chat thread.
         */
        fun clearConversationNotifications(context: Context, conversationId: String?) {
            runCatching {
                val nmCompat = NotificationManagerCompat.from(context)
                if (!conversationId.isNullOrBlank()) {
                    nmCompat.cancel(conversationId, conversationId.hashCode())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.activeNotifications?.forEach { sbn ->
                        val matchesConv = !conversationId.isNullOrBlank() && sbn.tag == conversationId
                        val isMsgChannel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            sbn.notification?.channelId == CHANNEL_ADMIN_MESSAGES &&
                            conversationId.isNullOrBlank()
                        if (matchesConv || isMsgChannel) {
                            nm.cancel(sbn.tag, sbn.id)
                        }
                    }
                }
            }
        }

        fun clearAllNotifications(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancelAll()
            }
        }
    }
}
