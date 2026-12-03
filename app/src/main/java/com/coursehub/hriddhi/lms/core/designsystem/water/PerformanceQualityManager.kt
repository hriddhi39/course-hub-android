package com.coursehub.hriddhi.lms.core.designsystem.water

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

enum class WaterQualityPreset(val wire: String, val label: String) {
    AUTO("auto", "Auto"),
    HIGH("high", "High"),
    MEDIUM("medium", "Medium"),
    LOW("low", "Low");

    companion object {
        fun fromWire(wire: String?): WaterQualityPreset =
            entries.firstOrNull { it.wire.equals(wire, ignoreCase = true) } ?: AUTO
    }
}

enum class ResolvedWaterQuality(val shaderLevel: Float) {
    LOW(0f),
    MEDIUM(1f),
    HIGH(2f)
}

/**
 * Centralized physical and optical configuration for the Water Ripple & Wake Engine.
 * Calibrated for compact, natural fingertip ripples and fluid directional scroll wakes.
 */
@Immutable
data class WaterRippleConfig(
    val quality: ResolvedWaterQuality,
    val amplitudePx: Float,
    val frequency: Float,
    val propagationSpeedPxPerSec: Float,
    val damping: Float,
    val maxRadiusPx: Float,
    val refractionIntensity: Float,
    val highlightIntensity: Float,
    val chromaticDispersion: Float,
    val depressionRadiusPx: Float,
    val depressionStrength: Float,
    val maxSimultaneousRipples: Int,
    val rippleDurationSeconds: Float,
    val wakeMaxWidthPx: Float,
    val wakeSpreadSpeedPxPerSec: Float,
    val wakeDamping: Float,
    val wakeDurationSeconds: Float,
    val maxWakeSegments: Int,
    val wakeStepDistancePx: Float,
    val renderResolutionScale: Float,
    val enableShaderDisplacement: Boolean,
    val enableAmbientCaustics: Boolean
) {
    companion object {
        fun forQuality(
            quality: ResolvedWaterQuality,
            density: Float,
            supportsRuntimeShader: Boolean
        ): WaterRippleConfig {
            val d = density.coerceIn(1f, 4.5f)
            return when (quality) {
                ResolvedWaterQuality.HIGH -> WaterRippleConfig(
                    quality = quality,
                    amplitudePx = 5.8f * d,
                    frequency = 0.156f / d,
                    propagationSpeedPxPerSec = 240f * d,
                    damping = 3.55f,
                    maxRadiusPx = 112f * d,
                    refractionIntensity = 0.84f,
                    highlightIntensity = 0.94f,
                    chromaticDispersion = 0.055f,
                    depressionRadiusPx = 31f * d,
                    depressionStrength = 0.82f,
                    maxSimultaneousRipples = 4,
                    rippleDurationSeconds = 0.68f,
                    wakeMaxWidthPx = 46f * d,
                    wakeSpreadSpeedPxPerSec = 105f * d,
                    wakeDamping = 4.2f,
                    wakeDurationSeconds = 0.54f,
                    maxWakeSegments = 5,
                    wakeStepDistancePx = 15f * d,
                    renderResolutionScale = 1.0f,
                    enableShaderDisplacement = supportsRuntimeShader,
                    enableAmbientCaustics = true
                )
                ResolvedWaterQuality.MEDIUM -> WaterRippleConfig(
                    quality = quality,
                    amplitudePx = 4.9f * d,
                    frequency = 0.146f / d,
                    propagationSpeedPxPerSec = 220f * d,
                    damping = 3.85f,
                    maxRadiusPx = 98f * d,
                    refractionIntensity = 0.68f,
                    highlightIntensity = 0.82f,
                    chromaticDispersion = 0.0f,
                    depressionRadiusPx = 27f * d,
                    depressionStrength = 0.72f,
                    maxSimultaneousRipples = 3,
                    rippleDurationSeconds = 0.60f,
                    wakeMaxWidthPx = 40f * d,
                    wakeSpreadSpeedPxPerSec = 94f * d,
                    wakeDamping = 4.6f,
                    wakeDurationSeconds = 0.48f,
                    maxWakeSegments = 4,
                    wakeStepDistancePx = 17f * d,
                    renderResolutionScale = 0.85f,
                    enableShaderDisplacement = supportsRuntimeShader,
                    enableAmbientCaustics = true
                )
                ResolvedWaterQuality.LOW -> WaterRippleConfig(
                    quality = quality,
                    amplitudePx = 4.5f * d,
                    frequency = 0.128f / d,
                    propagationSpeedPxPerSec = 198f * d,
                    damping = 4.25f,
                    maxRadiusPx = 84f * d,
                    refractionIntensity = 0.44f,
                    highlightIntensity = 0.56f,
                    chromaticDispersion = 0.0f,
                    depressionRadiusPx = 23f * d,
                    depressionStrength = 0.58f,
                    maxSimultaneousRipples = 2,
                    rippleDurationSeconds = 0.52f,
                    wakeMaxWidthPx = 34f * d,
                    wakeSpreadSpeedPxPerSec = 84f * d,
                    wakeDamping = 5.1f,
                    wakeDurationSeconds = 0.42f,
                    maxWakeSegments = 3,
                    wakeStepDistancePx = 20f * d,
                    renderResolutionScale = 0.65f,
                    enableShaderDisplacement = false,
                    enableAmbientCaustics = false
                )
            }
        }
    }
}

/**
 * Evaluates device hardware capabilities and monitors frame times during active
 * water animations to automatically step down quality if sustained frame drops occur.
 */
@Stable
class PerformanceQualityManager(
    initialHardwareQuality: ResolvedWaterQuality,
    private val supportsRuntimeShader: Boolean,
    private val density: Float
) {
    private var hardwareBaseline: ResolvedWaterQuality = initialHardwareQuality
    var userPreset by mutableStateOf(WaterQualityPreset.AUTO)
        private set
    var activeQuality by mutableStateOf(initialHardwareQuality)
        private set

    private var slowFrameStreak = 0
    private var smoothFrameStreak = 0

    fun updateUserPreset(preset: WaterQualityPreset) {
        userPreset = preset
        slowFrameStreak = 0
        smoothFrameStreak = 0
        activeQuality = when (preset) {
            WaterQualityPreset.AUTO -> hardwareBaseline
            WaterQualityPreset.HIGH -> ResolvedWaterQuality.HIGH
            WaterQualityPreset.MEDIUM -> ResolvedWaterQuality.MEDIUM
            WaterQualityPreset.LOW -> ResolvedWaterQuality.LOW
        }
    }

    /**
     * Called per active animation frame with frame delta in milliseconds.
     * In AUTO mode, steps down quality after sustained frame drops (> 24.5ms).
     */
    fun recordActiveFrameDeltaMs(deltaMs: Float) {
        if (userPreset != WaterQualityPreset.AUTO) return
        if (deltaMs <= 0f || deltaMs > 250f) return

        if (deltaMs > 24.5f) {
            slowFrameStreak++
            smoothFrameStreak = 0
            if (slowFrameStreak >= 14) {
                slowFrameStreak = 0
                activeQuality = when (activeQuality) {
                    ResolvedWaterQuality.HIGH -> ResolvedWaterQuality.MEDIUM
                    ResolvedWaterQuality.MEDIUM -> ResolvedWaterQuality.LOW
                    ResolvedWaterQuality.LOW -> ResolvedWaterQuality.LOW
                }
            }
        } else if (deltaMs < 18.5f) {
            smoothFrameStreak++
            if (slowFrameStreak > 0) slowFrameStreak--
            if (smoothFrameStreak >= 180 && activeQuality.ordinal < hardwareBaseline.ordinal) {
                smoothFrameStreak = 0
                activeQuality = when (activeQuality) {
                    ResolvedWaterQuality.LOW -> ResolvedWaterQuality.MEDIUM
                    ResolvedWaterQuality.MEDIUM -> ResolvedWaterQuality.HIGH
                    ResolvedWaterQuality.HIGH -> ResolvedWaterQuality.HIGH
                }
            }
        }
    }

    fun currentConfig(): WaterRippleConfig =
        WaterRippleConfig.forQuality(
            quality = activeQuality,
            density = density,
            supportsRuntimeShader = supportsRuntimeShader
        )

    companion object {
        fun detectHardwareBaseline(context: Context): ResolvedWaterQuality {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            val totalRamGb = runCatching {
                am?.getMemoryInfo(memInfo)
                memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            }.getOrDefault(4.0)
            val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
            val cores = Runtime.getRuntime().availableProcessors()
            val hasAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

            return when {
                isLowRam || totalRamGb < 3.2 || cores < 4 -> ResolvedWaterQuality.LOW
                hasAgsl && totalRamGb >= 5.2 && cores >= 6 -> ResolvedWaterQuality.HIGH
                else -> ResolvedWaterQuality.MEDIUM
            }
        }
    }
}

@Composable
fun rememberPerformanceQualityManager(
    userPreset: WaterQualityPreset
): PerformanceQualityManager {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val supportsRuntimeShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val manager = remember(context, density, supportsRuntimeShader) {
        PerformanceQualityManager(
            initialHardwareQuality = PerformanceQualityManager.detectHardwareBaseline(context),
            supportsRuntimeShader = supportsRuntimeShader,
            density = density
        )
    }
    LaunchedEffect(manager, userPreset) {
        manager.updateUserPreset(userPreset)
    }
    return manager
}
