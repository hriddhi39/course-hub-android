package com.coursehub.hriddhi.lms.data.repository

import com.coursehub.hriddhi.lms.data.model.StudentLiveActivityDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

object PresenceTimeFormatter {
    private val timeOnlyFmt = DateTimeFormatter.ofPattern("hh:mm a")
    private val dateTimeFmt = DateTimeFormatter.ofPattern("MMM d, hh:mm a")

    fun isRecentlyActive(isoTimestamp: String?, maxStaleSeconds: Long = 120L): Boolean {
        if (isoTimestamp.isNullOrBlank()) return false
        return runCatching {
            val instant = Instant.parse(isoTimestamp)
            val ageSec = Duration.between(instant, Instant.now()).seconds
            ageSec in -30..maxStaleSeconds
        }.getOrDefault(false)
    }

    fun formatRelativeTime(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "Never"
        return runCatching {
            val instant = Instant.parse(isoTimestamp)
            val now = Instant.now()
            val mins = Duration.between(instant, now).toMinutes().coerceAtLeast(0)
            val hrs = mins / 60
            when {
                mins < 1 -> "Just now"
                mins < 60 -> "$mins min${if (mins == 1L) "" else "s"} ago"
                hrs < 24 -> "$hrs hr${if (hrs == 1L) "" else "s"} ago"
                else -> {
                    val local = instant.atZone(ZoneId.systemDefault())
                    val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
                    if (local.toLocalDate() == today) "Today, ${local.format(timeOnlyFmt)}"
                    else local.format(dateTimeFmt)
                }
            }
        }.getOrDefault(isoTimestamp.take(16))
    }
}

@Singleton
class PresenceRepository @Inject constructor(
    private val supabase: SupabaseClient
) {
    suspend fun markOnline(userId: String, isLogin: Boolean = false) {
        if (userId.isBlank()) return
        val nowIso = Instant.now().toString()
        runCatching {
            val payload = buildJsonObject {
                put("user_id", userId)
                put("is_online", true)
                put("last_active_at", nowIso)
                put("updated_at", nowIso)
                if (isLogin) {
                    put("last_login_at", nowIso)
                }
            }
            supabase.postgrest["student_live_activity"].upsert(payload)
        }
    }

    suspend fun sendHeartbeat(userId: String) {
        if (userId.isBlank()) return
        val nowIso = Instant.now().toString()
        runCatching {
            val payload = buildJsonObject {
                put("user_id", userId)
                put("is_online", true)
                put("last_active_at", nowIso)
                put("updated_at", nowIso)
            }
            supabase.postgrest["student_live_activity"].upsert(payload)
        }
    }

    suspend fun markOffline(userId: String) {
        if (userId.isBlank()) return
        val nowIso = Instant.now().toString()
        runCatching {
            val payload = buildJsonObject {
                put("user_id", userId)
                put("is_online", false)
                put("is_watching", false)
                put("last_active_at", nowIso)
                put("updated_at", nowIso)
            }
            supabase.postgrest["student_live_activity"].upsert(payload)
        }
    }

    suspend fun updateWatchingClass(
        userId: String,
        courseId: String,
        courseTitle: String,
        chapterTitle: String,
        lessonId: String,
        lessonTitle: String,
        isPlaying: Boolean
    ) {
        if (userId.isBlank()) return
        val nowIso = Instant.now().toString()
        runCatching {
            val payload = buildJsonObject {
                put("user_id", userId)
                put("is_online", true)
                put("is_watching", isPlaying)
                put("current_course_id", courseId)
                put("current_course_title", courseTitle)
                put("current_chapter_title", chapterTitle)
                put("current_lesson_id", lessonId)
                put("current_lesson_title", lessonTitle)
                put("last_active_at", nowIso)
                put("last_watched_course_title", courseTitle)
                put("last_watched_lesson_title", lessonTitle)
                put("last_watched_at", nowIso)
                put("updated_at", nowIso)
            }
            supabase.postgrest["student_live_activity"].upsert(payload)
        }
    }

    suspend fun clearWatchingClass(userId: String) {
        if (userId.isBlank()) return
        val nowIso = Instant.now().toString()
        runCatching {
            val payload = buildJsonObject {
                put("user_id", userId)
                put("is_watching", false)
                put("last_active_at", nowIso)
                put("updated_at", nowIso)
            }
            supabase.postgrest["student_live_activity"].upsert(payload)
        }
    }

    suspend fun fetchAllLiveActivities(): Result<List<StudentLiveActivityDto>> = runCatching {
        supabase.postgrest["student_live_activity"]
            .select(Columns.raw("*, profiles:user_id(id, full_name, email, status)")) {
                order("is_online", Order.DESCENDING)
                order("last_active_at", Order.DESCENDING)
            }
            .decodeList<StudentLiveActivityDto>()
    }
}
