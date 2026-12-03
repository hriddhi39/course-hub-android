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
 * Single physical ripple wave packet stored in a fixed-size pool to prevent
 * per-frame allocations during 60-120Hz rendering.
 */
class WaterRippleSlot(
    var x: Float = 0f,
    var y: Float = 0f,
    var ageSeconds: Float = 99f,
    var strength: Float = 0f,
    var active: Boolean = false
)

/**
 * Centralized Water Physics Engine & Interaction Controller.
 * Models:
 * 1. Localized concave surface depression + raised meniscus rim while finger touches water.
 * 2. Up to 4 simultaneous travelling multi-crest capillary wave packets with radial
 *    attenuation and exponential temporal damping.
 * 3. Natural rebound wave propagation on pointer release.
 * 4. Event deduplication so one pointer event never spawns duplicate ripples.
 */
@Stable
class WaterRippleEngine(
    private val qualityManager: PerformanceQualityManager
) {
    val slots: Array<WaterRippleSlot> = Array(MAX_SLOTS) { WaterRippleSlot() }

    var touchPosition by mutableStateOf(Offset.Zero)
        private set
    var isFingerPressed by mutableStateOf(false)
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

    val config: WaterRippleConfig
        get() = qualityManager.currentConfig()

    fun activeRippleCount(): Int = slots.count { it.active }

    fun onPointerDown(position: Offset) {
        val now = System.nanoTime()
        val dx = position.x - lastTriggerPos.x
        val dy = position.y - lastTriggerPos.y
        val isDuplicate = (now - lastTriggerNanos) < 28_000_000L && (dx * dx + dy * dy) < 100f
        if (isDuplicate) return

        lastTriggerNanos = now
        lastTriggerPos = position
        touchPosition = position
        isFingerPressed = true
        depressionAmount = max(depressionAmount, 0.38f)
        spawnWave(position = position, strength = 0.72f)
        hasActiveSimulation = true
    }

    fun onPointerMove(position: Offset, exceededScrollSlop: Boolean) {
        if (!isFingerPressed) return
        if (exceededScrollSlop) {
            isFingerPressed = false
            return
        }
        touchPosition = position
    }

    fun onPointerRelease(position: Offset, wasScrollGesture: Boolean) {
        val wasPressed = isFingerPressed
        isFingerPressed = false
        if (wasPressed && !wasScrollGesture) {
            spawnWave(position = position, strength = 1.0f)
            hasActiveSimulation = true
        }
    }

    fun triggerRippleAt(position: Offset, strength: Float = 0.92f) {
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
        targetSlot.strength = strength.coerceIn(0.2f, 1.25f)
        targetSlot.active = true
    }

    fun clearAll() {
        isFingerPressed = false
        depressionAmount = 0f
        for (slot in slots) {
            slot.active = false
            slot.ageSeconds = 99f
            slot.strength = 0f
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

        val targetDep = if (isFingerPressed) 1f else 0f
        val rate = if (isFingerPressed) 18f else 11f
        val alpha = 1f - exp(-rate * clampedDt)
        depressionAmount += (targetDep - depressionAmount) * alpha
        if (!isFingerPressed && depressionAmount < 0.006f) {
            depressionAmount = 0f
        }

        val maxAge = config.rippleDurationSeconds
        val maxActive = config.maxSimultaneousRipples.coerceIn(1, MAX_SLOTS)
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

        hasActiveSimulation = anyAlive
        frameCounter++
        return anyAlive
    }

    companion object {
        const val MAX_SLOTS = 4
    }
}

val LocalWaterRippleEngine = compositionLocalOf<WaterRippleEngine?> { null }

/**
 * AGSL (Android Graphics Shading Language) Fragment Shader for API 33+.
 * Samples the real underlying Compose render surface ("composable") and applies:
 * - Analytical multi-crest capillary wave packet height & surface gradient
 * - Localized fingertip concave surface depression & meniscus highlight
 * - True optical refraction (UV displacement) with subtle chromatic dispersion on HIGH
 * - Physically based overhead specular reflection + dark wave-trough shading
 */
private const val WATER_SURFACE_AGSL = """
uniform shader composable;
uniform float2 resolution;
uniform float4 r0;
uniform float4 r1;
uniform float4 r2;
uniform float4 r3;
uniform float4 touchHold;
uniform float4 params;
uniform float4 optical;
uniform float4 accentColor;

float2 computeWaveGradient(float2 coord, float4 rip, float amp, float freq, float speed, float damping, float maxRad) {
    if (rip.w <= 0.001) {
        return float2(0.0, 0.0);
    }
    float age = rip.z;
    if (age <= 0.0 || age > 1.25) {
        return float2(0.0, 0.0);
    }
    float2 delta = coord - rip.xy;
    float dist = length(delta);
    if (dist < 0.5 || dist > maxRad) {
        return float2(0.0, 0.0);
    }

    float waveFront = age * speed;
    float signedDist = dist - waveFront;
    // Density-normalized crisp capillary wave packet (prevents wide smudgy blur)
    float waveLen = 6.28318 / max(freq, 0.005);
    float bandWidth = waveLen * (0.48 + age * 0.65);
    float packet = exp(-(signedDist * signedDist) / (2.0 * bandWidth * bandWidth));
    if (packet < 0.004) {
        return float2(0.0, 0.0);
    }

    float edgeFade = smoothstep(maxRad, maxRad * 0.60, dist);
    float timeDecay = exp(-age * damping) * rip.w;
    float radialAtten = 1.0 / (1.0 + dist * 0.0032);
    float envelope = amp * packet * timeDecay * radialAtten * edgeFade;

    float phase = signedDist * freq;
    // Crisp primary liquid crest + tight capillary ripple harmonic
    float dhdr = cos(phase) * 0.78 + cos(phase * 2.05 + 0.45) * 0.22;
    float2 radialDir = delta / dist;
    return radialDir * (envelope * dhdr);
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

    float2 grad = float2(0.0, 0.0);
    grad += computeWaveGradient(fragCoord, r0, amp, freq, speed, damping, maxRad);
    grad += computeWaveGradient(fragCoord, r1, amp, freq, speed, damping, maxRad);
    grad += computeWaveGradient(fragCoord, r2, amp, freq, speed, damping, maxRad);
    grad += computeWaveGradient(fragCoord, r3, amp, freq, speed, damping, maxRad);

    float depStrength = touchHold.z;
    float depRadius = touchHold.w;
    if (depStrength > 0.005 && depRadius > 1.0) {
        float2 dVec = fragCoord - touchHold.xy;
        float d = length(dVec);
        if (d > 0.5 && d < depRadius * 2.6) {
            float u = d / depRadius;
            float depSlope = u * exp(-u * u * 1.15) * (1.0 - 0.35 * u * u);
            grad -= (dVec / d) * (depSlope * amp * 0.92 * depStrength);
        }
    }

    float gradMag = length(grad);
    if (gradMag < 0.004) {
        return composable.eval(fragCoord);
    }

    float2 maxCoord = max(resolution - float2(1.0, 1.0), float2(1.0, 1.0));
    // Softly cap max pixel displacement so typography bends cleanly like glass without blurring
    float2 rawDisp = grad * (refractScale * 1.15);
    float dispLen = length(rawDisp);
    float maxDisp = max(amp * 1.35, 6.0);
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

    // Crisp mirror-like water normal & specular crest reflection
    float3 normal = normalize(float3(-grad.x * 0.20, -grad.y * 0.20, 1.0));
    float3 keyLight = normalize(float3(-0.32, -0.66, 0.68));
    float3 rimLight = normalize(float3(0.48, 0.44, 0.76));
    float3 viewDir = float3(0.0, 0.0, 1.0);

    float3 halfKey = normalize(keyLight + viewDir);
    float specKey = pow(max(dot(normal, halfKey), 0.0), 46.0);

    float3 halfRim = normalize(rimLight + viewDir);
    float specRim = pow(max(dot(normal, halfRim), 0.0), 22.0);

    float slopeLit = dot(normal, keyLight) - 0.66;
    float waveVis = clamp(gradMag * 0.22, 0.0, 1.0);
    float troughShade = clamp(-slopeLit * 0.44, 0.0, 0.26) * waveVis;

    float3 rgb = float3(color.rgb);
    rgb *= (1.0 - troughShade);
    rgb += float3(1.0, 1.0, 1.0) * (specKey * 0.50 * highlightScale * waveVis);
    rgb += accentColor.rgb * (specRim * 0.30 * highlightScale * waveVis);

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
 * - Runs a lifecycle-aware physics loop that sleeps completely (0% GPU) when idle.
 * - Uses genuine AGSL RuntimeShader pixel displacement on Android 13+ (API 33+)
 *   and a multi-crest physically shaded wave-field fallback on Android 8-12 (API 26-32) or LOW quality.
 */
fun Modifier.waterSurfaceViewport(
    engine: WaterRippleEngine,
    enabled: Boolean,
    isAppActive: Boolean,
    accentColor: Color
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
            val touchSlopPx = viewConfiguration.touchSlop * 1.15f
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
            if (tick >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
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
            val needsCanvasFallback = !cfg.enableShaderDisplacement || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || runtimeShader == null
            if (tick >= 0 && needsCanvasFallback && engine.hasActiveSimulation) {
                if (engine.depressionAmount > 0.01f) {
                    val depR = cfg.depressionRadiusPx * (0.85f + 0.15f * engine.depressionAmount)
                    val depA = engine.depressionAmount * cfg.depressionStrength
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = (0.28f * depA).coerceIn(0f, 0.30f)),
                                Color.Transparent,
                                Color.White.copy(alpha = (0.20f * depA).coerceIn(0f, 0.22f)),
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

                    for (crestIdx in 0..2) {
                        val r = front - crestIdx * waveLength * 0.72f
                        if (r <= 4f || r > cfg.maxRadiusPx) continue
                        val crestWeight = exp(-crestIdx * 0.58f)
                        val edgeFade = (1f - (r / cfg.maxRadiusPx)).coerceIn(0f, 1f)
                        val alphaBase = (timeDecay * crestWeight * edgeFade).coerceIn(0f, 0.52f)
                        if (alphaBase < 0.012f) continue

                        drawCircle(
                            color = Color.Black.copy(alpha = (alphaBase * 0.42f).coerceIn(0f, 0.28f)),
                            radius = (r - 2.6.dp.toPx()).coerceAtLeast(1f),
                            center = center,
                            style = Stroke(width = 3.2.dp.toPx())
                        )
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (alphaBase * 0.78f).coerceIn(0f, 0.45f)),
                                    accentColor.copy(alpha = (alphaBase * 0.48f).coerceIn(0f, 0.30f)),
                                    Color.Black.copy(alpha = (alphaBase * 0.28f).coerceIn(0f, 0.18f))
                                ),
                                start = Offset(center.x - r, center.y - r),
                                end = Offset(center.x + r, center.y + r)
                            ),
                            radius = r,
                            center = center,
                            style = Stroke(width = (2.1.dp.toPx() * crestWeight).coerceAtLeast(0.9f))
                        )
                    }
                }
            }
        }
}
