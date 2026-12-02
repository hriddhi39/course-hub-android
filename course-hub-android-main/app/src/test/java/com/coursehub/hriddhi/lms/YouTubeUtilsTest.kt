package com.coursehub.hriddhi.lms

import com.coursehub.hriddhi.lms.core.media.YouTubeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeUtilsTest {
    @Test
    fun extractsStandardWatchUrl() {
        assertEquals("dQw4w9WgXcQ", YouTubeUtils.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun extractsShortAndShortsUrls() {
        assertEquals("dQw4w9WgXcQ", YouTubeUtils.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubeUtils.extractVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))
    }

    @Test
    fun rejectsInvalidUrls() {
        assertNull(YouTubeUtils.extractVideoId("https://example.com/video.mp4"))
        assertNull(YouTubeUtils.extractVideoId(""))
    }

    @Test
    fun formatsDurationCleanly() {
        assertEquals("0:00", YouTubeUtils.formatDuration(0))
        assertEquals("5:09", YouTubeUtils.formatDuration(309))
        assertEquals("1:01:05", YouTubeUtils.formatDuration(3665))
    }
}
