package com.coursehub.hriddhi.lms

import com.coursehub.hriddhi.lms.core.security.WatermarkFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WatermarkFormatterTest {
    @Test
    fun formatsCompactIdOnlyWhenNameBlankAndOmitsEmail() {
        val wm = WatermarkFormatter.maskEmailForWatermark(
            email = "student@example.com",
            userId = "a1b2c3d4-9999-8888-7777-666655554444"
        )
        assertEquals("ID:A1B2C3D4", wm)
        assertFalse(wm.contains("@"))
    }

    @Test
    fun includesFullNameAndIdWithoutEmail() {
        val wm = WatermarkFormatter.maskEmailForWatermark(
            email = "student@example.com",
            userId = "a1b2c3d4-9999-8888-7777-666655554444",
            fullName = "Hriddhi Madhu"
        )
        assertEquals("Hriddhi Madhu • ID:A1B2C3D4", wm)
        assertFalse(wm.contains("@"))
    }
}
