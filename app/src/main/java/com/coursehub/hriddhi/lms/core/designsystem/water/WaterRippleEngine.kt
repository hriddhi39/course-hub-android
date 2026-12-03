package com.coursehub.hriddhi.lms.core.designsystem.water

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

/**
 * Single physical circular tap ripple wave packet stored in a fixed-size pool
 * to prevent per-frame allocations during 60-120Hz rendering.
 */
class WaterRippleSlot(
    var x: Float = 0f,
    var y: Float = 0f,
    var ageSeconds: Float = 99f,
    var strength: Float = 0f,
    var active: Boolean = false
)

/**
 * Single directional fluid wake segment created when dragging or scrolling
 * across the water surface. Models a continuous Kelvin V-wake flowing along
 * the finger's movement direction (start -> end) rather than circular drops.
 */
class WaterWakeSegmentSlot(
    var startX: Float = 0f,
    var startY: Float = 0f,
    var endX: Float = 0f,
    var endY: Float = 0f,
    var length: Float = 0f,
    var ageSeconds: Float = 99f,
    var strength: Float = 0f,
    var active: Boolean = false
)

/**
 * Centralized Water Physics Engine & Interaction Controller.
 * Models:
 * 1. Compact, refined circular capillary ripple on fingertip tap/release.
 * 2. Continuous directional Kelvin fluid wake along the finger's movement vector
 *    during scrolling or swiping (never spawns circular drops while dragging).
 * 3. Subtle localized concave meniscus depression under the active fingertip.
 * 4. Zero-allocation fixed pools & automatic idle sleep (0% GPU when calm).
 */
@Stable
class WaterRippleEngine(
    private val qualityManager: PerformanceQualityManager
) {
    val slots: Array<WaterRippleSlot> = Array(MAX_SLOTS) { WaterRippleSlot() }
    val wakeSlots: Array<WaterWakeSegmentSlot> = Array(MAX_WAKE_SLOTS) { WaterWakeSegmentSlot() }

    var touchPosition by mutableStateOf(Offset.Zero)
        private set
    var isFingerPressed by mutableStateOf(false)
        private set
    var isDraggingWake by mutableStateOf(false)
        private set
    var depressionAmount by mutableFloatStateOf(0f)
        private set

    var simulationTimeSec by mutableFloatStateOf(0f)
        private set
    var frameCounter by mutableIntStateOf(0)
        private set
    var hasActiveSimulation by mutableStateOf(false)
        private set

    private var lastTriggerNanos: Long = 0L
    private var lastTriggerPos: Offset = Offset(-9999f, -9999f)
    private var lastWakeAnchor: Offset = Offset.Zero
    private var lastMoveNanos: Long = 0L
    private var wakeCursor: Int = 0

    val config: WaterRippleConfig
        get() = qualityManager.currentConfig()

    fun activeRippleCount(): Int = slots.count { it.active }

    fun activeWakeCount(): Int = wakeSlots.count { it.active }

    fun onPointerDown(position: Offset) {
        val now = System.nanoTime()
        val dx = position.x - lastTriggerPos.x
        val dy = position.y - lastTriggerPos.y
        val isDuplicate = (now - lastTriggerNanos) < 28_000_000L && (dx * dx + dy * dy) < 100f
        if (isDuplicate) return

        lastTriggerNanos = now
        lastTriggerPos = position
        lastMoveNanos = now
        lastWakeAnchor = position
        touchPosition = position
        isFingerPressed = true
        isDraggingWake = false
        depressionAmount = max(depressionAmount, 0.34f)
        spawnWave(position = position, strength = 0.48f)
        hasActiveSimulation = true
    }

    fun onPointerMove(position: Offset, exceededScrollSlop: Boolean) {
        if (!isFingerPressed) return
        touchPosition = position

        if (!exceededScrollSlop) return

        if (!isDraggingWake) {
            isDraggingWake = true
        }

        val dx = position.x - lastWakeAnchor.x
        val dy = position.y - lastWakeAnchor.y
        val dist = hypot(dx, dy)
        val stepThreshold = config.wakeStepDistancePx.coerceAtLeast(14f)

        if (dist >= stepThreshold) {
            val now = System.nanoTime()
            val dtSec = ((now - lastMoveNanos) / 1_000_000_000f).coerceIn(0.008f, 0.12f)
            val speedPxPerSec = dist / dtSec
            val velocityStrength = (0.48f + (speedPxPerSec / 1800f) * 0.56f).coerceIn(0.45f, 1.05f)
            spawnWakeSegment(
                start = lastWakeAnchor,
                end = position,
                segmentLength = dist,
                strength = velocityStrength
            )
            lastWakeAnchor = position
            lastMoveNanos = now
            hasActiveSimulation = true
        }
    }

    fun onPointerRelease(position: Offset, wasScrollGesture: Boolean) {
        val wasPressed = isFingerPressed
        val wasDragging = isDraggingWake || wasScrollGesture
        isFingerPressed = false
        isDraggingWake = false

        if (wasPressed && wasDragging) {
            val dx = position.x - lastWakeAnchor.x
            val dy = position.y - lastWakeAnchor.y
            val dist = hypot(dx, dy)
            if (dist >= config.wakeStepDistancePx * 0.45f) {
                spawnWakeSegment(
                    start = lastWakeAnchor,
                    end = position,
                    segmentLength = dist,
                    strength = 0.55f
                )
                hasActiveSimulation = true
            }
            return
        }

        if (wasPressed) {
            spawnWave(position = position, strength = 0.88f)
            hasActiveSimulation = true
        }
    }

    fun triggerRippleAt(position: Offset, strength: Float = 0.84f) {
        val now = System.nanoTime()
        val dx = position.x - lastTriggerPos.x
        val dy = position.y - lastTriggerPos.y
        if ((now - lastTriggerNanos) < 30_000_000L && (dx * dx + dy * dy) < 100f) return
        lastTriggerNanos = now
        lastTriggerPos = position
        spawnWave(position, strength)
        hasActiveSimulation = true
    }

    private fun spawnWave(position: Offset, strength: Float) {
        val maxActive = config.maxSimultaneousRipples.coerceIn(1, MAX_SLOTS)
        var targetSlot: WaterRippleSlot? = null
        for (i in 0 until maxActive) {
            if (!slots[i].active) {
                targetSlot = slots[i]
                break
            }
        }
        if (targetSlot == null) {
            var oldestIdx = 0
            var oldestAge = -1f
            for (i in 0 until maxActive) {
                if (slots[i].ageSeconds > oldestAge) {
                    oldestAge = slots[i].ageSeconds
                    oldestIdx = i
                }
            }
            targetSlot = slots[oldestIdx]
        }
        targetSlot.x = position.x
        targetSlot.y = position.y
        targetSlot.ageSeconds = 0.001f
        targetSlot.strength = strength.coerceIn(0.2f, 1.1f)
        targetSlot.active = true
    }

    private fun spawnWakeSegment(
        start: Offset,
        end: Offset,
        segmentLength: Float,
        strength: Float
    ) {
        val maxWake = config.maxWakeSegments.coerceIn(1, MAX_WAKE_SLOTS)
        val slot = wakeSlots[wakeCursor % maxWake]
        wakeCursor = (wakeCursor + 1) % maxWake
        slot.startX = start.x
        slot.startY = start.y
        slot.endX = end.x
        slot.endY = end.y
        slot.length = segmentLength.coerceAtLeast(1f)
        slot.ageSeconds = 0.001f
        slot.strength = strength.coerceIn(0.2f, 1.1f)
        slot.active = true
    }

    fun clearAll() {
        isFingerPressed = false
        isDraggingWake = false
        depressionAmount = 0f
        for (slot in slots) {
            slot.active = false
            slot.ageSeconds = 99f
            slot.strength = 0f
        }
        for (wake in wakeSlots) {
            wake.active = false
            wake.ageSeconds = 99f
            wake.strength = 0f
            wake.length = 0f
        }
        hasActiveSimulation = false
        frameCounter++
    }

    /**
     * Advances physics simulation by dtSec. Returns true while active.
     */
    fun step(dtSec: Float): Boolean {
        val clampedDt = dtSec.coerceIn(0.001f, 0.05f)
        qualityManager.recordActiveFrameDeltaMs(dtSec * 1000f)
        simulationTimeSec += clampedDt

        val targetDep = when {
            isFingerPressed && isDraggingWake -> 0.56f
            isFingerPressed -> 0.92f
            else -> 0f
        }
        val rate = if (isFingerPressed) 18f else 13f
        val alpha = 1f - exp(-rate * clampedDt)
        depressionAmount += (targetDep - depressionAmount) * alpha
        if (!isFingerPressed && depressionAmount < 0.006f) {
            depressionAmount = 0f
        }

        val cfg = config
        val maxAge = cfg.rippleDurationSeconds
        val maxActive = cfg.maxSimultaneousRipples.coerceIn(1, MAX_SLOTS)
        val maxWakeAge = cfg.wakeDurationSeconds
        val maxWake = cfg.maxWakeSegments.coerceIn(1, MAX_WAKE_SLOTS)
        var anyAlive = depressionAmount > 0.006f || isFingerPressed

        for (i in 0 until MAX_SLOTS) {
            val slot = slots[i]
            if (i >= maxActive) {
                slot.active = false
                continue
            }
            if (slot.active) {
                slot.ageSeconds += clampedDt
                if (slot.ageSeconds >= maxAge) {
                    slot.active = false
                    slot.strength = 0f
                } else {
                    anyAlive = true
                }
            }
        }

        for (i in 0 until MAX_WAKE_SLOTS) {
            val wake = wakeSlots[i]
            if (i >= maxWake) {
                wake.active = false
                continue
            }
            if (wake.active) {
                wake.ageSeconds += clampedDt
                if (wake.ageSeconds >= maxWakeAge) {
                    wake.active = false
                    wake.strength = 0f
                } else {
                    anyAlive = true
                }
            }
        }

        hasActiveSimulation = anyAlive
        frameCounter++
        return anyAlive
    }

    companion object {
        const val MAX_SLOTS = 4
        const val MAX_WAKE_SLOTS = 5
    }
}

val LocalWaterRippleEngine = compositionLocalOf<WaterRippleEngine?> { null }

/**
 * AGSL (Android Graphics Shading Language) Fragment Shader for API 33+.
 * Samples the real underlying Compose render surface ("composable") and applies:
 * - Compact analytical capillary tap wave packets with tight radial decay
 * - Directional Kelvin fluid wake along finger drag/scroll paths (w0..w4)
 * - Subtle fingertip concave surface depression & meniscus highlight
 * - True optical refraction (UV displacement) + crisp specular reflections
 */
private const val WATER_SURFACE_AGSL = """
uniform shader composable;
uniform float2 resolution;
uniform float4 r0;
uniform float4 r1;
uniform float4 r2;
uniform float4 r3;
uniform float4 w0a;
uniform float4 w0b;
uniform float4 w1a;
uniform float4 w1b;
uniform float4 w2a;
uniform float4 w2b;
uniform float4 w3a;
uniform float4 w3b;
uniform float4 w4a;
uniform float4 w4b;
uniform float4 touchHold;
uniform float4 params;
uniform float4 optical;
uniform float4 wakeParams;
uniform float4 accentColor;

float2 computeWaveGradient(float2 coord, float4 rip, float amp, float freq, float speed, float damping, float maxRad) {
    if (rip.w <= 0.001) {
        return float2(0.0, 0.0);
    }
    float age = rip.z;
    if (age <= 0.0 || age > 1.0) {
        return float2(0.0, 0.0);
    }
    float2 delta = coord - rip.xy;
    float dist = length(delta);
    if (dist < 0.5 || dist > maxRad) {
        return float2(0.0, 0.0);
    }

    float waveFront = age * speed;
    float signedDist = dist - waveFront;
    float waveLen = 6.28318 / max(freq, 0.005);
    float bandWidth = waveLen * (0.42 + age * 0.45);
    float packet = exp(-(signedDist * signedDist) / (2.0 * bandWidth * bandWidth));
    if (packet < 0.005) {
        return float2(0.0, 0.0);
    }

    float edgeFade = smoothstep(maxRad, maxRad * 0.50, dist);
    float timeDecay = exp(-age * damping) * rip.w;
    float radialAtten = 1.0 / (1.0 + dist * 0.0055);
    float envelope = amp * packet * timeDecay * radialAtten * edgeFade;

    float phase = signedDist * freq;
    float dhdr = cos(phase) * 0.80 + cos(phase * 2.05 + 0.45) * 0.20;
    float2 radialDir = delta / dist;
    return radialDir * (envelope * dhdr);
}

float2 computeWakeGradient(
    float2 coord,
    float4 segAB,
    float4 segMeta,
    float amp,
    float freq,
    float maxWidth,
    float wakeSpeed,
    float wakeDamping,
    float maxAge
) {
    if (segMeta.y <= 0.001) {
        return float2(0.0, 0.0);
    }
    float age = segMeta.x;
    float segLen = segMeta.z;
    if (age <= 0.0 || age > maxAge || segLen < 1.0) {
        return float2(0.0, 0.0);
    }

    float2 ab = segAB.zw - segAB.xy;
    float2 dir = ab / segLen;
    float2 ap = coord - segAB.xy;
    float along = dot(ap, dir);
    float t = clamp(along / segLen, 0.0, 1.0);
    float2 closest = segAB.xy + ab * t;
    float2 diff = coord - closest;
    float dist = length(diff);
    if (dist < 0.5 || dist > maxWidth) {
        return float2(0.0, 0.0);
    }

    // Subtle Kelvin V-angle: narrower near leading tip (t=1), wider behind (t=0)
    float vOffset = (1.0 - t) * (wakeSpeed * 0.055);
    float waveFront = age * wakeSpeed + vOffset;
    float signedDist = dist - waveFront;
    float wakeFreq = freq * 1.18;
    float waveLen = 6.28318 / max(wakeFreq, 0.005);
    float bandWidth = waveLen * (0.44 + age * 0.42);
    float packet = exp(-(signedDist * signedDist) / (2.0 * bandWidth * bandWidth));
    if (packet < 0.005) {
        return float2(0.0, 0.0);
    }

    float edgeFade = smoothstep(maxWidth, maxWidth * 0.42, dist);
    float timeDecay = exp(-age * wakeDamping) * segMeta.y;
    float envelope = amp * 0.88 * packet * timeDecay * edgeFade;

    float phase = signedDist * wakeFreq;
    float dhdr = cos(phase) * 0.82 + cos(phase * 1.95 + 0.35) * 0.18;

    // Outward normal swept slightly backward opposite finger motion for authentic fluid wake
    float2 outward = diff / dist;
    float2 swept = outward - dir * 0.24;
    float sweptLen = max(length(swept), 0.001);
    return (swept / sweptLen) * (envelope * dhdr);
}

half4 main(float2 fragCoord) {
    float amp = params.x;
    float freq = params.y;
    float speed = params.z;
    float damping = params.w;

    float refractScale = optical.x;
    float highlightScale = optical.y;
    float maxRad = optical.z;
    float dispersion = optical.w;

    float wakeMaxW = wakeParams.x;
    float wakeSpeed = wakeParams.y;
    float wakeDamp = wakeParams.z;
    float wakeDur = wakeParams.w;

    float2 grad = float2(0.0, 0.0);
    grad += computeWaveGradient(fragCoord, r0, amp, freq, speed, damping, maxRad);
    grad += computeWaveGradient(fragCoord, r1, amp, freq, speed, damping, maxRad);
    grad += computeWaveGradient(fragCoord, r2, amp, freq, speed, damping, maxRad);
    grad += computeWaveGradient(fragCoord, r3, amp, freq, speed, damping, maxRad);

    grad += computeWakeGradient(fragCoord, w0a, w0b, amp, freq, wakeMaxW, wakeSpeed, wakeDamp, wakeDur);
    grad += computeWakeGradient(fragCoord, w1a, w1b, amp, freq, wakeMaxW, wakeSpeed, wakeDamp, wakeDur);
    grad += computeWakeGradient(fragCoord, w2a, w2b, amp, freq, wakeMaxW, wakeSpeed, wakeDamp, wakeDur);
    grad += computeWakeGradient(fragCoord, w3a, w3b, amp, freq, wakeMaxW, wakeSpeed, wakeDamp, wakeDur);
    grad += computeWakeGradient(fragCoord, w4a, w4b, amp, freq, wakeMaxW, wakeSpeed, wakeDamp, wakeDur);

    float depStrength = touchHold.z;
    float depRadius = touchHold.w;
    if (depStrength > 0.005 && depRadius > 1.0) {
        float2 dVec = fragCoord - touchHold.xy;
        float d = length(dVec);
        if (d > 0.5 && d < depRadius * 2.2) {
            float u = d / depRadius;
            float depSlope = u * exp(-u * u * 1.25) * (1.0 - 0.35 * u * u);
            grad -= (dVec / d) * (depSlope * amp * 0.85 * depStrength);
        }
    }

    float gradMag = length(grad);
    if (gradMag < 0.004) {
        return composable.eval(fragCoord);
    }

    float2 maxCoord = max(resolution - float2(1.0, 1.0), float2(1.0, 1.0));
    float2 rawDisp = grad * (refractScale * 1.12);
    float dispLen = length(rawDisp);
    float maxDisp = max(amp * 1.30, 5.5);
    float2 disp = dispLen > maxDisp ? (rawDisp * (maxDisp / dispLen)) : rawDisp;
    float2 baseSample = clamp(fragCoord + disp, float2(0.0, 0.0), maxCoord);

    half4 color;
    if (dispersion > 0.01 && accentColor.w >= 1.5) {
        float2 rCoord = clamp(fragCoord + disp * (1.0 + dispersion), float2(0.0, 0.0), maxCoord);
        float2 bCoord = clamp(fragCoord + disp * (1.0 - dispersion), float2(0.0, 0.0), maxCoord);
        half4 cR = composable.eval(rCoord);
        half4 cG = composable.eval(baseSample);
        half4 cB = composable.eval(bCoord);
        color = half4(cR.r, cG.g, cB.b, cG.a);
    } else {
        color = composable.eval(baseSample);
    }

    float3 normal = normalize(float3(-grad.x * 0.22, -grad.y * 0.22, 1.0));
    float3 keyLight = normalize(float3(-0.32, -0.66, 0.68));
    float3 rimLight = normalize(float3(0.48, 0.44, 0.76));
    float3 viewDir = float3(0.0, 0.0, 1.0);

    float3 halfKey = normalize(keyLight + viewDir);
    float specKey = pow(max(dot(normal, halfKey), 0.0), 46.0);

    float3 halfRim = normalize(rimLight + viewDir);
    float specRim = pow(max(dot(normal, halfRim), 0.0), 22.0);

    float slopeLit = dot(normal, keyLight) - 0.66;
    float waveVis = clamp(gradMag * 0.24, 0.0, 1.0);
    float troughShade = clamp(-slopeLit * 0.42, 0.0, 0.24) * waveVis;

    float3 rgb = float3(color.rgb);
    rgb *= (1.0 - troughShade);
    rgb += float3(1.0, 1.0, 1.0) * (specKey * 0.48 * highlightScale * waveVis);
    rgb += accentColor.rgb * (specRim * 0.28 * highlightScale * waveVis);

    return half4(clamp(rgb, 0.0, 1.0), color.a);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildWaterRenderEffect(
    shader: RuntimeShader,
    size: IntSize,
    engine: WaterRippleEngine,
    accentColor: Color
): androidx.compose.ui.graphics.RenderEffect? {
    if (size.width <= 0 || size.height <= 0 || !engine.hasActiveSimulation) return null
    val cfg = engine.config
    if (!cfg.enableShaderDisplacement) return null

    shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())

    val s = engine.slots
    fun setSlot(name: String, slot: WaterRippleSlot) {
        if (slot.active) {
            shader.setFloatUniform(name, slot.x, slot.y, slot.ageSeconds, slot.strength)
        } else {
            shader.setFloatUniform(name, 0f, 0f, 99f, 0f)
        }
    }
    setSlot("r0", s[0])
    setSlot("r1", s[1])
    setSlot("r2", s[2])
    setSlot("r3", s[3])

    val w = engine.wakeSlots
    fun setWake(nameA: String, nameB: String, seg: WaterWakeSegmentSlot) {
        if (seg.active) {
            shader.setFloatUniform(nameA, seg.startX, seg.startY, seg.endX, seg.endY)
            shader.setFloatUniform(nameB, seg.ageSeconds, seg.strength, seg.length, 0f)
        } else {
            shader.setFloatUniform(nameA, 0f, 0f, 0f, 0f)
            shader.setFloatUniform(nameB, 99f, 0f, 0f, 0f)
        }
    }
    setWake("w0a", "w0b", w[0])
    setWake("w1a", "w1b", w[1])
    setWake("w2a", "w2b", w[2])
    setWake("w3a", "w3b", w[3])
    setWake("w4a", "w4b", w[4])

    shader.setFloatUniform(
        "touchHold",
        engine.touchPosition.x,
        engine.touchPosition.y,
        engine.depressionAmount * cfg.depressionStrength,
        cfg.depressionRadiusPx
    )
    shader.setFloatUniform(
        "params",
        cfg.amplitudePx,
        cfg.frequency,
        cfg.propagationSpeedPxPerSec,
        cfg.damping
    )
    shader.setFloatUniform(
        "optical",
        cfg.refractionIntensity,
        cfg.highlightIntensity,
        cfg.maxRadiusPx,
        cfg.chromaticDispersion
    )
    shader.setFloatUniform(
        "wakeParams",
        cfg.wakeMaxWidthPx,
        cfg.wakeSpreadSpeedPxPerSec,
        cfg.wakeDamping,
        cfg.wakeDurationSeconds
    )
    shader.setFloatUniform(
        "accentColor",
        accentColor.red,
        accentColor.green,
        accentColor.blue,
        cfg.quality.shaderLevel
    )

    return RenderEffect
        .createRuntimeShaderEffect(shader, "composable")
        .asComposeRenderEffect()
}

/**
 * Root viewport modifier for the Water Ripple UI theme.
 * - Captures exact pointer down/move/release coordinates on PointerEventPass.Initial
 *   without consuming events (zero interference with scrolling, typing, video, or clicks).
 * - Renders compact tap ripples AND directional scroll/drag fluid wakes.
 * - Supports `allowShaderDisplacement = false` on Video Classroom screens so Android 13+
 *   WebView/ExoPlayer surfaces never conflict with AGSL RenderEffect.
 */
fun Modifier.waterSurfaceViewport(
    engine: WaterRippleEngine,
    enabled: Boolean,
    isAppActive: Boolean,
    accentColor: Color,
    allowShaderDisplacement: Boolean = true
): Modifier = composed {
    if (!enabled) {
        LaunchedEffect(Unit) { engine.clearAll() }
        return@composed this
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(WATER_SURFACE_AGSL) }.getOrNull()
        } else null
    }

    LaunchedEffect(isAppActive) {
        if (!isAppActive) {
            engine.clearAll()
        }
    }

    LaunchedEffect(engine.hasActiveSimulation, isAppActive) {
        if (!engine.hasActiveSimulation || !isAppActive) return@LaunchedEffect
        var lastNanos = 0L
        while (engine.hasActiveSimulation && isAppActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = (frameNanos - lastNanos) / 1_000_000_000f
                    engine.step(dtSec)
                }
                lastNanos = frameNanos
            }
        }
    }

    this
        .onSizeChanged { viewportSize = it }
        .pointerInput(engine, isAppActive) {
            if (!isAppActive) return@pointerInput
            val touchSlopPx = viewConfiguration.touchSlop * 0.9f
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial
                )
                val downPos = down.position
                var lastPos = downPos
                var draggedBeyondSlop = false
                engine.onPointerDown(downPos)

                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        engine.onPointerRelease(lastPos, wasScrollGesture = draggedBeyondSlop)
                        break
                    }
                    lastPos = change.position
                    if (!draggedBeyondSlop) {
                        val moveDist = hypot(lastPos.x - downPos.x, lastPos.y - downPos.y)
                        if (moveDist > touchSlopPx) {
                            draggedBeyondSlop = true
                        }
                    }
                    engine.onPointerMove(lastPos, exceededScrollSlop = draggedBeyondSlop)
                }
            }
        }
        .graphicsLayer {
            val tick = engine.frameCounter
            if (
                allowShaderDisplacement &&
                tick >= 0 &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                runtimeShader != null
            ) {
                renderEffect = buildWaterRenderEffect(
                    shader = runtimeShader,
                    size = viewportSize,
                    engine = engine,
                    accentColor = accentColor
                )
            } else {
                renderEffect = null
            }
        }
        .drawWithContent {
            drawContent()
            val tick = engine.frameCounter
            val cfg = engine.config
            val needsCanvasFallback =
                !allowShaderDisplacement ||
                    !cfg.enableShaderDisplacement ||
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    runtimeShader == null

            if (tick >= 0 && needsCanvasFallback && engine.hasActiveSimulation) {
                if (engine.depressionAmount > 0.01f) {
                    val depR = cfg.depressionRadiusPx * (0.85f + 0.15f * engine.depressionAmount)
                    val depA = engine.depressionAmount * cfg.depressionStrength
                    if (depR > 1f) drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = (0.24f * depA).coerceIn(0f, 0.26f)),
                                Color.Transparent,
                                Color.White.copy(alpha = (0.18f * depA).coerceIn(0f, 0.20f)),
                                Color.Transparent
                            ),
                            center = engine.touchPosition,
                            radius = depR
                        ),
                        center = engine.touchPosition,
                        radius = depR
                    )
                }

                val maxActive = cfg.maxSimultaneousRipples.coerceIn(1, WaterRippleEngine.MAX_SLOTS)
                val waveLength = (2f * PI.toFloat()) / cfg.frequency.coerceAtLeast(0.005f)
                for (i in 0 until maxActive) {
                    val slot = engine.slots[i]
                    if (!slot.active) continue
                    val age = slot.ageSeconds
                    val front = age * cfg.propagationSpeedPxPerSec
                    val timeDecay = exp(-age * cfg.damping) * slot.strength * cfg.highlightIntensity
                    if (timeDecay < 0.015f) continue
                    val center = Offset(slot.x, slot.y)

                    for (crestIdx in 0..1) {
                        val r = front - crestIdx * waveLength * 0.72f
                        if (r <= 4f || r > cfg.maxRadiusPx) continue
                        val crestWeight = exp(-crestIdx * 0.65f)
                        val edgeFade = (1f - (r / cfg.maxRadiusPx)).coerceIn(0f, 1f)
                        val alphaBase = (timeDecay * crestWeight * edgeFade).coerceIn(0f, 0.44f)
                        if (alphaBase < 0.012f) continue

                        drawCircle(
                            color = Color.Black.copy(alpha = (alphaBase * 0.36f).coerceIn(0f, 0.24f)),
                            radius = (r - 2.0.dp.toPx()).coerceAtLeast(1f),
                            center = center,
                            style = Stroke(width = 2.4.dp.toPx())
                        )
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (alphaBase * 0.72f).coerceIn(0f, 0.40f)),
                                    accentColor.copy(alpha = (alphaBase * 0.44f).coerceIn(0f, 0.28f)),
                                    Color.Black.copy(alpha = (alphaBase * 0.24f).coerceIn(0f, 0.16f))
                                ),
                                start = Offset(center.x - r, center.y - r),
                                end = Offset(center.x + r, center.y + r)
                            ),
                            radius = r,
                            center = center,
                            style = Stroke(width = (1.8.dp.toPx() * crestWeight).coerceAtLeast(0.8f))
                        )
                    }
                }

                val maxWake = cfg.maxWakeSegments.coerceIn(1, WaterRippleEngine.MAX_WAKE_SLOTS)
                for (i in 0 until maxWake) {
                    val seg = engine.wakeSlots[i]
                    if (!seg.active || seg.length < 1f) continue
                    val age = seg.ageSeconds
                    val spread = age * cfg.wakeSpreadSpeedPxPerSec
                    if (spread > cfg.wakeMaxWidthPx) continue
                    val edgeFade = (1f - (spread / cfg.wakeMaxWidthPx)).coerceIn(0f, 1f)
                    val alpha = (exp(-age * cfg.wakeDamping) * seg.strength * cfg.highlightIntensity * edgeFade)
                        .coerceIn(0f, 0.44f)
                    if (alpha < 0.012f) continue

                    val dx = (seg.endX - seg.startX) / seg.length
                    val dy = (seg.endY - seg.startY) / seg.length
                    val perpX = -dy
                    val perpY = dx
                    val startSpread = spread + cfg.wakeSpreadSpeedPxPerSec * 0.055f
                    val endSpread = spread

                    for (side in intArrayOf(-1, 1)) {
                        val sOffX = perpX * startSpread * side
                        val sOffY = perpY * startSpread * side
                        val eOffX = perpX * endSpread * side
                        val eOffY = perpY * endSpread * side
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = alpha * 0.48f),
                                    Color.White.copy(alpha = alpha * 0.72f)
                                ),
                                start = Offset(seg.startX + sOffX, seg.startY + sOffY),
                                end = Offset(seg.endX + eOffX, seg.endY + eOffY)
                            ),
                            start = Offset(seg.startX + sOffX, seg.startY + sOffY),
                            end = Offset(seg.endX + eOffX, seg.endY + eOffY),
                            strokeWidth = 2.0.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
}
