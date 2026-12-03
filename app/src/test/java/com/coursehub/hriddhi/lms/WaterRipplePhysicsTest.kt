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
    fun spawnsCompactTapAtExactCoordinatesAndDissipatesCleanly() {
        val qm = PerformanceQualityManager(
            initialHardwareQuality = ResolvedWaterQuality.HIGH,
            supportsRuntimeShader = true,
            density = 3f
        )
        val engine = WaterRippleEngine(qm)
        assertTrue(engine.config.maxRadiusPx <= 120f * 3f)

        engine.onPointerDown(Offset(142f, 288f))
        assertTrue(engine.hasActiveSimulation)
        assertTrue(engine.isFingerPressed)
        assertEquals(142f, engine.slots[0].x, 0.01f)
        assertEquals(288f, engine.slots[0].y, 0.01f)

        engine.onPointerRelease(Offset(142f, 288f), wasScrollGesture = false)
        assertFalse(engine.isFingerPressed)
        assertEquals(2, engine.activeRippleCount())

        // Step past max ripple duration and verify clean 0% GPU idle sleep
        repeat(60) { engine.step(0.02f) }
        assertFalse(engine.hasActiveSimulation)
        assertEquals(0, engine.activeRippleCount())
        assertEquals(0f, engine.depressionAmount, 0.001f)
    }

    @Test
    fun emitsDirectionalFluidWakeOnScrollWithoutExtraCircularDropOnRelease() {
        val qm = PerformanceQualityManager(
            initialHardwareQuality = ResolvedWaterQuality.HIGH,
            supportsRuntimeShader = true,
            density = 3f
        )
        val engine = WaterRippleEngine(qm)
        engine.onPointerDown(Offset(200f, 800f))
        val ripplesAfterDown = engine.activeRippleCount()

        // Drag upward (scroll gesture)
        engine.onPointerMove(Offset(200f, 700f), exceededScrollSlop = true)
        engine.onPointerMove(Offset(200f, 580f), exceededScrollSlop = true)
        assertTrue(engine.isDraggingWake)
        assertTrue(engine.activeWakeCount() >= 2)

        // Release after scroll must NOT spawn an extra circular tap ripple
        engine.onPointerRelease(Offset(200f, 560f), wasScrollGesture = true)
        assertFalse(engine.isFingerPressed)
        assertFalse(engine.isDraggingWake)
        assertEquals(ripplesAfterDown, engine.activeRippleCount())

        // Step until both ripples and wakes dissipate cleanly
        repeat(60) { engine.step(0.02f) }
        assertFalse(engine.hasActiveSimulation)
        assertEquals(0, engine.activeWakeCount())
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
