package com.coursehub.hriddhi.lms.core.media

import java.net.URI
import java.util.Locale

object YouTubeUtils {
    private val YT_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val YT_FALLBACK_REGEX = Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|embed/|shorts/|live/|v/)|youtu\.be/)([a-zA-Z0-9_-]{11})""")

    fun extractVideoId(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()
        if (YT_ID_REGEX.matches(trimmed)) return trimmed

        val parsed = runCatching {
            val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
            val uri = URI(normalized)
            val host = (uri.host ?: "").removePrefix("www.").lowercase()

            when (host) {
                "youtu.be" -> uri.path?.split("/")?.firstOrNull { it.isNotBlank() }
                    ?.substringBefore("?")
                    ?.substringBefore("#")
                    ?.takeIf { YT_ID_REGEX.matches(it) }
                "youtube.com", "m.youtube.com", "youtube-nocookie.com" -> {
                    val queryPairs = uri.rawQuery?.split("&").orEmpty()
                    val vParam = queryPairs
                        .firstOrNull { it.startsWith("v=") }
                        ?.substringAfter("v=")
                        ?.substringBefore("#")
                    if (vParam != null && YT_ID_REGEX.matches(vParam)) return@runCatching vParam

                    val segments = uri.path?.split("/")?.filter { it.isNotBlank() }.orEmpty()
                    if (segments.size >= 2 && segments[0] in setOf("embed", "shorts", "live", "v")) {
                        segments[1].substringBefore("?").substringBefore("#").takeIf { YT_ID_REGEX.matches(it) }
                    } else null
                }
                else -> null
            }
        }.getOrNull()

        if (parsed != null) return parsed
        return YT_FALLBACK_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return "0:00"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }
}
