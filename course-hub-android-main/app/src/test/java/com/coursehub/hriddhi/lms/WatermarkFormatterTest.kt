package com.coursehub.hriddhi.lms

import com.coursehub.hriddhi.lms.core.security.WatermarkFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class WatermarkFormatterTest {
    @Test
    fun masksEmailConsistentlyWithWebVault() {
        val wm = WatermarkFormatter.maskEmailForWatermark(
            email = "student@example.com",
            userId = "a1b2c3d4-9999-8888-7777-666655554444"
        )
        assertEquals("st***t@example.com • ID:A1B2C3D4", wm)
    }

    @Test
    fun includesFullNameWhenProvided() {
        val wm = WatermarkFormatter.maskEmailForWatermark(
            email = "student@example.com",
            userId = "a1b2c3d4-9999-8888-7777-666655554444",
            fullName = "Hriddhi Madhu"
        )
        assertEquals("Hriddhi Madhu • st***t@example.com • ID:A1B2C3D4", wm)
    }
}
