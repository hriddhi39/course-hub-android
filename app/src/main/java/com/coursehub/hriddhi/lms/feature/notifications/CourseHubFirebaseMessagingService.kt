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

            val conversationId = data["conversationId"] ?: data["conversation_id"]
            val courseId = data["courseId"] ?: data["course_id"]
            val lessonId = data["lessonId"] ?: data["lesson_id"]
            val linkUrl = data["linkUrl"] ?: data["link_url"]
            val studentName = data["studentName"] ?: data["student_name"]
            val preview = data["preview"]
            val unreadCount = data["unreadCount"]?.toIntOrNull() ?: 1
            val messageId = data["messageId"] ?: data["message_id"]

            val isDirectChat = type == "admin_reply" || type == "student_message" || type == "message"
            val isAdminReply = type == "admin_reply" || type == "message"

            val title = when {
                isAdminReply -> "New Admin Message"
                type == "student_message" -> "New Student Message"
                else -> message.notification?.title ?: data["title"] ?: "Course Hub"
            }
            val body = when {
                isAdminReply -> "You have a new message from Admin. Open Course Hub to read."
                type == "student_message" -> "You have a new student message. Open Course Hub to read."
                else -> message.notification?.body
                    ?: data["body"]
                    ?: if (!studentName.isNullOrBlank() && !preview.isNullOrBlank()) {
                        "$studentName: $preview"
                    } else {
                        preview ?: "You have a new update in Course Hub."
                    }
            }

            val channelId = if (type == "student_message" || type == "enrollment_request" || type == "staff_alert") {
                CHANNEL_ADMIN_MESSAGES
            } else {
                CHANNEL_STUDENT_UPDATES_HIGH
            }

            showSystemNotification(
                context = applicationContext,
                channelId = channelId,
                title = title,
                body = body,
                notificationType = type,
                linkUrl = linkUrl,
                courseId = courseId,
                lessonId = lessonId,
                conversationId = conversationId,
                studentName = studentName,
                unreadCount = unreadCount,
                isPrivateChat = isDirectChat,
                dedupTag = messageId ?: conversationId ?: System.currentTimeMillis().toString()
            )
        }
    }

    companion object {
        const val CHANNEL_ADMIN_MESSAGES = "admin_student_messages"
        const val CHANNEL_STUDENT_UPDATES_HIGH = "student_updates_high"
        const val CHANNEL_STUDENT_UPDATES = CHANNEL_STUDENT_UPDATES_HIGH
        const val EXTRA_NOTIFICATION_TYPE = "extra_notification_type"
        const val EXTRA_LINK_URL = "extra_link_url"
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_LESSON_ID = "extra_lesson_id"
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_PEER_NAME = "extra_peer_name"

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                val adminChannel = NotificationChannel(
                    CHANNEL_ADMIN_MESSAGES,
                    "Student Messages & Staff Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Instant heads-up alerts for student messages, enrollment requests, and staff alerts."
                    enableVibration(true)
                    enableLights(true)
                    setShowBadge(true)
                }

                val updatesChannel = NotificationChannel(
                    CHANNEL_STUDENT_UPDATES_HIGH,
                    "Course & Admin Updates",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "High-priority alerts for course updates, new courses, announcements, enrollments, and admin replies."
                    enableVibration(true)
                    enableLights(true)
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
            notificationType: String? = null,
            linkUrl: String? = null,
            courseId: String? = null,
            lessonId: String? = null,
            conversationId: String?,
            studentName: String?,
            unreadCount: Int,
            isPrivateChat: Boolean = false,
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
                if (!notificationType.isNullOrBlank()) putExtra(EXTRA_NOTIFICATION_TYPE, notificationType)
                if (!linkUrl.isNullOrBlank()) putExtra(EXTRA_LINK_URL, linkUrl)
                if (!courseId.isNullOrBlank()) putExtra(EXTRA_COURSE_ID, courseId)
                if (!lessonId.isNullOrBlank()) putExtra(EXTRA_LESSON_ID, lessonId)
                if (!conversationId.isNullOrBlank()) {
                    putExtra(EXTRA_CONVERSATION_ID, conversationId)
                }
                if (!studentName.isNullOrBlank()) {
                    putExtra(EXTRA_PEER_NAME, studentName)
                }
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                (conversationId ?: courseId ?: dedupTag).hashCode(),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setNumber(unreadCount)
                .setContentIntent(pendingIntent)

            if (isPrivateChat) {
                val publicFallback = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Course Hub")
                    .setContentText("You have a new private message.")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .build()
                builder
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicFallback)
            }

            val notification = builder.build()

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
