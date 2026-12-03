package com.coursehub.hriddhi.lms

import androidx.compose.ui.geometry.Offset
import com.coursehub.hriddhi.lms.core.designsystem.water.PerformanceQualityManager
import com.coursehub.hriddhi.lms.core.designsystem.water.ResolvedWaterQuality
import com.coursehub.hriddhi.lms.core.designsystem.water.WaterQualityPreset
import com.coursehub.hriddhi.lms.core.designsystem.water.WaterRippleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterRipplePhysicsTest {

    @Test
    fun spawnsAtExactCoordinatesAndPropagatesUntilDissipated() {
        val qm = PerformanceQualityManager(
            initialHardwareQuality = ResolvedWaterQuality.HIGH,
            supportsRuntimeShader = true,
            density = 3f
        )
        val engine = WaterRippleEngine(qm)
        engine.onPointerDown(Offset(142f, 288f))
        assertTrue(engine.hasActiveSimulation)
        assertTrue(engine.isFingerPressed)
        assertEquals(142f, engine.slots[0].x, 0.01f)
        assertEquals(288f, engine.slots[0].y, 0.01f)

        engine.onPointerRelease(Offset(142f, 288f), wasScrollGesture = false)
        assertFalse(engine.isFingerPressed)
        assertEquals(2, engine.activeRippleCount())

        // Step past max ripple duration (0.92s) and verify clean idle sleep
        repeat(80) { engine.step(0.02f) }
        assertFalse(engine.hasActiveSimulation)
        assertEquals(0, engine.activeRippleCount())
        assertEquals(0f, engine.depressionAmount, 0.001f)
    }

    @Test
    fun enforcesSimultaneousRippleLimitPerQualityPreset() {
        val qm = PerformanceQualityManager(
            initialHardwareQuality = ResolvedWaterQuality.LOW,
            supportsRuntimeShader = false,
            density = 2f
        )
        val engine = WaterRippleEngine(qm)
        engine.triggerRippleAt(Offset(10f, 10f))
        engine.triggerRippleAt(Offset(100f, 100f))
        engine.triggerRippleAt(Offset(200f, 200f))
        engine.triggerRippleAt(Offset(300f, 300f))
        assertEquals(2, engine.activeRippleCount())
    }

    @Test
    fun adaptiveQualityStepsDownOnSustainedSlowFrames() {
        val qm = PerformanceQualityManager(
            initialHardwareQuality = ResolvedWaterQuality.HIGH,
            supportsRuntimeShader = true,
            density = 3f
        )
        qm.updateUserPreset(WaterQualityPreset.AUTO)
        assertEquals(ResolvedWaterQuality.HIGH, qm.activeQuality)

        repeat(15) { qm.recordActiveFrameDeltaMs(30f) }
        assertEquals(ResolvedWaterQuality.MEDIUM, qm.activeQuality)

        repeat(15) { qm.recordActiveFrameDeltaMs(32f) }
        assertEquals(ResolvedWaterQuality.LOW, qm.activeQuality)
    }
}
