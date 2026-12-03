package com.coursehub.hriddhi.lms.core.designsystem.water

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.coursehub.hriddhi.lms.core.designsystem.LocalAppInForeground
import com.coursehub.hriddhi.lms.core.designsystem.LocalGlassColors
import com.coursehub.hriddhi.lms.core.designsystem.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val AMBIENT_WATER_CAUSTICS_AGSL = """
uniform float2 resolution;
uniform float time;
uniform float4 accentA;
uniform float4 accentB;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(resolution, float2(1.0, 1.0));
    float aspect = resolution.x / max(resolution.y, 1.0);
    float2 p = float2(uv.x * aspect, uv.y) * 3.4;

    float t = time * 0.22;
    float w1 = sin(p.x * 1.4 + t + sin(p.y * 1.2 - t * 0.7));
    float w2 = cos(p.y * 1.6 - t * 0.8 + cos(p.x * 1.3 + t * 0.6));
    float w3 = sin((p.x + p.y) * 1.15 + t * 0.55);

    float caustic = pow(clamp(1.0 - abs(w1 + w2) * 0.52, 0.0, 1.0), 4.2);
    float softWave = 0.5 + 0.5 * w3;

    float2 centered = uv - float2(0.5, 0.45);
    float vignette = smoothstep(0.92, 0.14, length(centered));

    float3 col = mix(accentA.rgb, accentB.rgb, softWave);
    float intensity = caustic * vignette * 0.115;
    return half4(col * intensity, intensity);
}
"""

/**
 * Dark Ambient Water Background for the Water Ripple UI theme.
 * Pauses automatically when app is backgrounded or Reduced Motion is enabled.
 */
@Composable
fun AmbientWaterBackgroundLayer(
    enableCaustics: Boolean,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current
    val isInForeground = LocalAppInForeground.current
    val animate = !reducedMotion && isInForeground

    val driftState: State<Float>
    val phaseState: State<Float>

    if (!animate) {
        driftState = remember { mutableFloatStateOf(0.32f) }
        phaseState = remember { mutableFloatStateOf(1.2f) }
    } else {
        val transition = rememberInfiniteTransition(label = "waterAmbient")
        driftState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "waterDrift"
        )
        phaseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waterCausticPhase"
        )
    }

    val causticShader = remember(enableCaustics) {
        if (enableCaustics && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(AMBIENT_WATER_CAUSTICS_AGSL) }.getOrNull()
        } else null
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind

                val t = driftState.value
                val phase = phaseState.value

                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF04070D),
                            glass.baseBg,
                            Color(0xFF04060B)
                        )
                    )
                )

                val cyanCenter = Offset(
                    x = w * (0.20f + 0.22f * t),
                    y = h * (0.14f + 0.08f * sin(phase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glass.accentPrimary.copy(alpha = 0.28f),
                            glass.aura2.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = cyanCenter,
                        radius = w * 0.96f
                    ),
                    center = cyanCenter,
                    radius = w * 0.96f
                )

                // Soft liquid ribbon sweeping diagonally behind translucent glass panels
                val ribbonOffset = h * (0.04f * sin(phase))
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            glass.accentPrimary.copy(alpha = 0.09f),
                            glass.accentSecondary.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        start = Offset(0f, h * 0.16f + ribbonOffset),
                        end = Offset(w, h * 0.62f - ribbonOffset)
                    )
                )

                val violetCenter = Offset(
                    x = w * (0.86f - 0.18f * t),
                    y = h * (0.48f + 0.08f * cos(phase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glass.accentSecondary.copy(alpha = 0.25f),
                            glass.aura3.copy(alpha = 0.13f),
                            Color.Transparent
                        ),
                        center = violetCenter,
                        radius = w * 0.88f
                    ),
                    center = violetCenter,
                    radius = w * 0.88f
                )

                val dockCenter = Offset(
                    x = w * (0.44f + 0.16f * (1f - t)),
                    y = h * 0.92f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glass.accentPrimary.copy(alpha = 0.22f),
                            glass.aura4.copy(alpha = 0.11f),
                            Color.Transparent
                        ),
                        center = dockCenter,
                        radius = w * 0.82f
                    ),
                    center = dockCenter,
                    radius = w * 0.82f
                )

                if (enableCaustics) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && causticShader != null) {
                        causticShader.setFloatUniform("resolution", w, h)
                        causticShader.setFloatUniform("time", phase * 2.5f)
                        causticShader.setFloatUniform(
                            "accentA",
                            glass.accentPrimary.red,
                            glass.accentPrimary.green,
                            glass.accentPrimary.blue,
                            1f
                        )
                        causticShader.setFloatUniform(
                            "accentB",
                            glass.accentSecondary.red,
                            glass.accentSecondary.green,
                            glass.accentSecondary.blue,
                            1f
                        )
                        drawRect(brush = ShaderBrush(causticShader))
                    } else {
                        val sheenY = h * (0.30f + 0.12f * sin(phase))
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    glass.accentPrimary.copy(alpha = 0.055f),
                                    glass.accentSecondary.copy(alpha = 0.035f),
                                    Color.Transparent
                                ),
                                start = Offset(0f, sheenY - h * 0.22f),
                                end = Offset(w, sheenY + h * 0.22f)
                            )
                        )
                    }
                }
            }
    )
}
