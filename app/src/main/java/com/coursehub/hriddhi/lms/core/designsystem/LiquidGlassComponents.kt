package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.onFocusChanged
import com.coursehub.hriddhi.lms.core.designsystem.water.AmbientWaterBackgroundLayer
import com.coursehub.hriddhi.lms.core.designsystem.water.LiquidMotionTokens
import com.coursehub.hriddhi.lms.core.designsystem.water.LocalWaterRippleEngine
import com.coursehub.hriddhi.lms.core.designsystem.water.waterSurfaceViewport
import com.coursehub.hriddhi.lms.core.preferences.GlassUiStyle
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

@Composable
private fun AmbientLiquidAuraLayer() {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val reducedMotion = LocalReducedMotion.current

    val driftState: State<Float>
    val pulseState: State<Float>

    if (reducedMotion) {
        driftState = remember { mutableFloatStateOf(0.35f) }
        pulseState = remember { mutableFloatStateOf(1f) }
    } else {
        val transition = rememberInfiniteTransition(label = "liquidAura")
        driftState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "auraDrift"
        )
        pulseState = transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "auraPulse"
        )
    }

    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val t = driftState.value
                val p = pulseState.value
                val w = size.width
                val h = size.height

                if (uiStyle == GlassUiStyle.OBSIDIAN_LIQUID_CLEAR) {
                    // Subtle Obsidian architectural grid lines (WWDC Liquid Clear + Obsidian Dark Glass)
                    val gridStep = 44.dp.toPx()
                    val gridColor = Color.White.copy(alpha = 0.032f)
                    var gx = gridStep
                    while (gx < w) {
                        drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                        gx += gridStep
                    }
                    var gy = gridStep
                    while (gy < h) {
                        drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                        gy += gridStep
                    }
                    // Soft silver-clear caustic light pools drifting behind matte obsidian glass
                    val causticA = Offset(w * (0.18f + 0.30f * t), h * (0.12f + 0.10f * (1f - t)))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.10f), glass.accentPrimary.copy(alpha = 0.11f), Color.Transparent),
                            center = causticA,
                            radius = w * 0.85f * p
                        ),
                        center = causticA,
                        radius = w * 0.85f * p
                    )
                    val causticB = Offset(w * (0.86f - 0.28f * t), h * (0.62f + 0.12f * t))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glass.accentPrimary.copy(alpha = 0.13f), Color.White.copy(alpha = 0.06f), Color.Transparent),
                            center = causticB,
                            radius = w * 0.78f * (2f - p)
                        ),
                        center = causticB,
                        radius = w * 0.78f * (2f - p)
                    )
                    return@drawBehind
                }

                val topCenter = Offset(w * (0.10f + 0.24f * t), h * (0.08f + 0.14f * (1f - t)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.aura1, glass.aura2, Color.Transparent),
                        center = topCenter,
                        radius = w * 0.96f * p
                    ),
                    center = topCenter,
                    radius = w * 0.96f * p
                )

                val midCenter = Offset(w * (0.90f - 0.24f * t), h * (0.44f + 0.14f * t))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.aura3, glass.aura1.copy(alpha = 0.22f), Color.Transparent),
                        center = midCenter,
                        radius = w * 0.88f * (2f - p)
                    ),
                    center = midCenter,
                    radius = w * 0.88f * (2f - p)
                )

                val bottomCenter = Offset(w * (0.20f + 0.32f * t), h * (0.88f - 0.12f * t))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.aura4, glass.aura2.copy(alpha = 0.18f), Color.Transparent),
                        center = bottomCenter,
                        radius = w * 0.90f * p
                    ),
                    center = bottomCenter,
                    radius = w * 0.90f * p
                )
            }
    )
}

@Composable
private fun DarkLiquidFluidAtmosphericBackdrop() {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current
    val isInForeground = LocalAppInForeground.current
    val animate = !reducedMotion && isInForeground

    val driftState: State<Float> = if (!animate) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "dlfgFluidDrift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dlfgHorizonPhase"
        )
    }

    val breatheState: State<Float> = if (!animate) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "dlfgFluidBreathe")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 19000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dlfgMistPhase"
        )
    }

    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height
                val drift = driftState.value
                val breathe = breatheState.value

                // Base vertical twilight-slate -> horizon-russet -> deep-mahogany gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to CourseHubPalette.FluidBackdropTop,
                        0.18f to CourseHubPalette.FluidBackdropUpper,
                        0.36f to CourseHubPalette.FluidBackdropMid,
                        0.56f to CourseHubPalette.FluidBackdropHorizon,
                        0.78f to CourseHubPalette.FluidBackdropLower,
                        1.00f to CourseHubPalette.FluidBackdropBottom
                    )
                )

                // Cool twilight mist drifting softly along the top
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glass.aura3.copy(alpha = 0.54f),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.45f + 0.12f * breathe), h * 0.04f),
                        radius = w * 0.95f
                    ),
                    radius = w * 0.95f,
                    center = Offset(w * (0.45f + 0.12f * breathe), h * 0.04f)
                )

                // Warm sunset horizon glow peeking smoothly from the right edge
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glass.aura1.copy(alpha = 0.56f),
                            Color(0x3D8C5236),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.98f, h * (0.31f + 0.07f * drift)),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.98f, h * (0.31f + 0.07f * drift))
                )

                // Warm sunset amber reflection gliding along the left horizon edge
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glass.aura2.copy(alpha = 0.50f),
                            Color(0x366C3824),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.02f, h * (0.56f - 0.06f * drift)),
                        radius = w * 0.68f
                    ),
                    radius = w * 0.68f,
                    center = Offset(w * 0.02f, h * (0.56f - 0.06f * drift))
                )

                // Subtle frosted outer-shell tint sheen
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x28303640),
                            Color(0x1E382C2A),
                            Color(0x362A1B17)
                        )
                    )
                )
            }
    )
}

@Composable
private fun EmeraldAuroraAtmosphericBackdrop() {
    val reducedMotion = LocalReducedMotion.current
    val isInForeground = LocalAppInForeground.current
    val animate = !reducedMotion && isInForeground

    val driftState: State<Float> = if (!animate) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "emeraldAuroraDrift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "emeraldLeftRightDrift"
        )
    }

    val breatheState: State<Float> = if (!animate) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "emeraldAuroraBreathe")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 21000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "emeraldBreathe"
        )
    }

    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height
                val drift = driftState.value
                val breathe = breatheState.value

                // Exact sampled deep obsidian-emerald -> forest teal vertical base (#0A3534 -> #0C1819 -> #233632)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to CourseHubPalette.EmeraldTopLeft,
                        0.32f to CourseHubPalette.EmeraldDeepBase,
                        0.72f to CourseHubPalette.EmeraldDeepBase,
                        1.00f to CourseHubPalette.EmeraldForestBottom
                    )
                )

                // Top-left & mid-left soft emerald / turquoise / cyan-green lighting (#0A3534 -> #1E4141 -> #84ECCC)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CourseHubPalette.EmeraldCyanRing.copy(alpha = 0.16f),
                            CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.64f),
                            CourseHubPalette.EmeraldTopLeft.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.06f + 0.04f * drift), h * (0.18f + 0.05f * breathe)),
                        radius = w * 0.94f
                    ),
                    radius = w * 0.94f,
                    center = Offset(w * (0.06f + 0.04f * drift), h * (0.18f + 0.05f * breathe))
                )

                // Lower-left deep forest emerald diffusion (#233632 -> #1E4141)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.42f),
                            CourseHubPalette.EmeraldForestBottom.copy(alpha = 0.34f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.08f, h * (0.76f - 0.04f * drift)),
                        radius = w * 0.78f
                    ),
                    radius = w * 0.78f,
                    center = Offset(w * 0.08f, h * (0.76f - 0.04f * drift))
                )

                // Top-right warm champagne gold & amber glow (#735B3C -> #523F28)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CourseHubPalette.EmeraldChampagne.copy(alpha = 0.22f),
                            CourseHubPalette.EmeraldChampagneGlow.copy(alpha = 0.56f),
                            CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.34f),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.96f - 0.04f * drift), h * (0.14f + 0.04f * breathe)),
                        radius = w * 0.78f
                    ),
                    radius = w * 0.78f,
                    center = Offset(w * (0.96f - 0.04f * drift), h * (0.14f + 0.04f * breathe))
                )

                // Mid-right & bottom-right warm amber-bronze atmospheric lighting (#523F28 -> #52422D)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CourseHubPalette.EmeraldChampagneGlow.copy(alpha = 0.46f),
                            CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.44f),
                            CourseHubPalette.EmeraldBronzeBottom.copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.96f - 0.03f * drift), h * (0.56f - 0.05f * breathe)),
                        radius = w * 0.84f
                    ),
                    radius = w * 0.84f,
                    center = Offset(w * (0.96f - 0.03f * drift), h * (0.56f - 0.05f * breathe))
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CourseHubPalette.EmeraldBronzeBottom.copy(alpha = 0.52f),
                            CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.26f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.90f, h * (0.88f + 0.03f * drift)),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.90f, h * (0.88f + 0.03f * drift))
                )
            }
    )
}

@Composable
fun LiquidAmbientBackground(
    modifier: Modifier = Modifier,
    allowShaderDisplacement: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val reducedMotion = LocalReducedMotion.current
    val isInForeground = LocalAppInForeground.current
    val waterEngine = LocalWaterRippleEngine.current
    val isWaterTheme = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isDarkLiquidFluid = uiStyle == GlassUiStyle.DARK_LIQUID_FLUID
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA

    val viewportModifier = if (isWaterTheme && waterEngine != null) {
        Modifier.waterSurfaceViewport(
            engine = waterEngine,
            enabled = !reducedMotion,
            isAppActive = isInForeground,
            accentColor = glass.accentPrimary,
            allowShaderDisplacement = allowShaderDisplacement
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.baseBg)
            .then(viewportModifier)
    ) {
        when {
            isEmeraldAurora -> EmeraldAuroraAtmosphericBackdrop()
            isDarkLiquidFluid -> DarkLiquidFluidAtmosphericBackdrop()
            isWaterTheme -> AmbientWaterBackgroundLayer(
                enableCaustics = waterEngine?.config?.enableAmbientCaustics ?: true
            )
            else -> AmbientLiquidAuraLayer()
        }
        content()
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val isObsidianClear = uiStyle == GlassUiStyle.OBSIDIAN_LIQUID_CLEAR
    val isWaterRipple = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isDarkLiquidFluid = uiStyle == GlassUiStyle.DARK_LIQUID_FLUID
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val triggerHaptic = rememberSafeHaptic()
    val shape: Shape = RoundedCornerShape(cornerRadius)

    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null
    val isPressed = interactionSource?.collectIsPressedAsState()?.value ?: false

    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && onClick != null && !reducedMotion) {
            if (isWaterRipple) LiquidMotionTokens.CARD_PRESS_SCALE else 0.976f
        } else 1f,
        animationSpec = if (reducedMotion) snap() else CourseHubMotion.cardDepthSpring,
        label = "glassCardScale"
    )

    val pressHighlightState = animateFloatAsState(
        targetValue = if (isPressed && onClick != null && !reducedMotion) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(CourseHubMotion.BUTTON_PRESS_MS),
        label = "cardPressHighlight"
    )

    val borderBrush = remember(glass, isObsidianClear, isWaterRipple, isDarkLiquidFluid, isEmeraldAurora) {
        when {
            isEmeraldAurora -> Brush.linearGradient(
                colors = listOf(
                    CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.42f),
                    CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.56f),
                    CourseHubPalette.EmeraldMint.copy(alpha = 0.28f),
                    CourseHubPalette.EmeraldChampagne.copy(alpha = 0.36f)
                )
            )
            isDarkLiquidFluid -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.14f),
                    glass.accentPrimary.copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.10f)
                )
            )
            isWaterRipple -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    glass.accentPrimary.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.14f),
                    glass.accentSecondary.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.46f)
                )
            )
            isObsidianClear -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.52f),
                    Color.White.copy(alpha = 0.14f),
                    glass.accentPrimary.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.28f)
                )
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    glass.specularHighlight,
                    glass.glassBorder,
                    glass.accentPrimary.copy(alpha = if (glass.isDark) 0.36f else 0.24f),
                    glass.accentSecondary.copy(alpha = if (glass.isDark) 0.26f else 0.16f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                if (onClick != null && !reducedMotion) {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
            }
            .clip(shape)
            .drawWithCache {
                val r = cornerRadius.toPx()
                val bodyBrush = Brush.linearGradient(
                    colors = listOf(
                        glass.cardGradientStart,
                        glass.cardGradientMid,
                        glass.cardGradientEnd
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
                val glossBrush = Brush.verticalGradient(
                    colors = listOf(glass.topGloss, Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.44f
                )
                val obsidianRimGloss = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.38f
                )
                val obsidianBottomCaustic = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.18f),
                        glass.accentPrimary.copy(alpha = 0.22f),
                        Color.Transparent
                    )
                )
                val waterTopSpecular = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.26f),
                        Color.White.copy(alpha = 0.08f),
                        glass.accentPrimary.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.42f
                )
                val waterInnerShadow = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.18f)
                    ),
                    startY = size.height * 0.72f,
                    endY = size.height
                )
                val waterDiagonalRefraction = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.09f),
                        Color.Transparent,
                        glass.accentPrimary.copy(alpha = 0.10f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.06f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
                val waterBottomRim = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        glass.accentPrimary.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.36f),
                        glass.accentSecondary.copy(alpha = 0.30f),
                        Color.Transparent
                    )
                )
                val waterTopRim = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.78f),
                        glass.accentPrimary.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.52f),
                        Color.Transparent
                    )
                )
                onDrawBehind {
                    drawRoundRect(brush = bodyBrush, cornerRadius = CornerRadius(r, r))
                    when {
                        isWaterRipple -> {
                            drawRoundRect(
                                brush = waterTopSpecular,
                                size = Size(size.width, size.height * 0.36f),
                                cornerRadius = CornerRadius(r, r)
                            )
                            drawRoundRect(
                                brush = waterDiagonalRefraction,
                                cornerRadius = CornerRadius(r, r)
                            )
                            drawRoundRect(
                                brush = waterInnerShadow,
                                cornerRadius = CornerRadius(r, r)
                            )
                            val hlAlpha = pressHighlightState.value
                            if (hlAlpha > 0.01f) {
                                drawRoundRect(
                                    color = glass.accentPrimary.copy(alpha = 0.09f * hlAlpha),
                                    cornerRadius = CornerRadius(r, r)
                                )
                            }
                            // Inner 2mm optical glass thickness bevel stroke
                            val insetPx = 1.5.dp.toPx()
                            val innerR = (r - insetPx).coerceAtLeast(4f)
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.24f),
                                        Color.Transparent,
                                        glass.accentPrimary.copy(alpha = 0.16f),
                                        Color.White.copy(alpha = 0.12f)
                                    )
                                ),
                                topLeft = Offset(insetPx, insetPx),
                                size = Size(
                                    (size.width - insetPx * 2f).coerceAtLeast(1f),
                                    (size.height - insetPx * 2f).coerceAtLeast(1f)
                                ),
                                cornerRadius = CornerRadius(innerR, innerR),
                                style = Stroke(width = 0.85.dp.toPx())
                            )
                            // Hairline top & bottom optical glass specular ridges
                            drawLine(
                                brush = waterTopRim,
                                start = Offset(r, 1.2f),
                                end = Offset((size.width - r).coerceAtLeast(r), 1.2f),
                                strokeWidth = 2.0f
                            )
                            drawLine(
                                brush = waterBottomRim,
                                start = Offset(r, size.height - 1.2f),
                                end = Offset((size.width - r).coerceAtLeast(r), size.height - 1.2f),
                                strokeWidth = 2.0f
                            )
                        }
                        isEmeraldAurora -> {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        CourseHubPalette.EmeraldChampagne.copy(alpha = 0.11f),
                                        CourseHubPalette.EmeraldCyanRing.copy(alpha = 0.04f),
                                        Color.Transparent
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.42f
                                ),
                                size = Size(size.width, size.height * 0.42f),
                                cornerRadius = CornerRadius(r, r)
                            )
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f)),
                                    startY = size.height * 0.68f,
                                    endY = size.height
                                ),
                                cornerRadius = CornerRadius(r, r)
                            )
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        CourseHubPalette.EmeraldCyanRing.copy(alpha = 0.36f),
                                        CourseHubPalette.EmeraldChampagne.copy(alpha = 0.50f),
                                        Color.Transparent
                                    )
                                ),
                                start = Offset(r, 1.2f),
                                end = Offset((size.width - r).coerceAtLeast(r), 1.2f),
                                strokeWidth = 1.6f
                            )
                            val hlAlpha = pressHighlightState.value
                            if (hlAlpha > 0.01f) {
                                drawRoundRect(
                                    color = CourseHubPalette.EmeraldChampagne.copy(alpha = 0.08f * hlAlpha),
                                    cornerRadius = CornerRadius(r, r)
                                )
                            }
                        }
                        isObsidianClear -> {
                            drawRoundRect(
                                brush = obsidianRimGloss,
                                size = Size(size.width, size.height * 0.38f),
                                cornerRadius = CornerRadius(r, r)
                            )
                            drawLine(
                                brush = obsidianBottomCaustic,
                                start = Offset(r, size.height - 1.5f),
                                end = Offset((size.width - r).coerceAtLeast(r), size.height - 1.5f),
                                strokeWidth = 2.2f
                            )
                        }
                        else -> {
                            drawRoundRect(
                                brush = glossBrush,
                                size = Size(size.width, size.height * 0.44f),
                                cornerRadius = CornerRadius(r, r)
                            )
                            val hlAlpha = pressHighlightState.value
                            if (hlAlpha > 0.01f) {
                                drawRoundRect(
                                    color = glass.accentPrimary.copy(alpha = 0.07f * hlAlpha),
                                    cornerRadius = CornerRadius(r, r)
                                )
                            }
                        }
                    }
                }
            }
            .border(1.dp, borderBrush, shape)
            .radialWaterTouchRipple(
                enabled = onClick != null,
                primaryColor = if (isEmeraldAurora) CourseHubPalette.EmeraldMint else glass.accentPrimary,
                secondaryColor = if (isEmeraldAurora) CourseHubPalette.EmeraldChampagne else glass.accentSecondary
            )
            .then(
                if (onClick != null && interactionSource != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) {
                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier
            )
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable BoxScope.() -> Unit
) {
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        onClick = null,
        content = content
    )
}

@Composable
fun LiquidDropletSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val isObsidianClear = uiStyle == GlassUiStyle.OBSIDIAN_LIQUID_CLEAR
    val isWaterRipple = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val triggerHaptic = rememberSafeHaptic()

    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioMediumBouncy
        ),
        label = "dropletSwitchFraction"
    )

    val trackColor by animateColorAsState(
        targetValue = when {
            isEmeraldAurora -> if (checked) CourseHubPalette.EmeraldTopLeft.copy(alpha = 0.88f) else CourseHubPalette.EmeraldCardCenter.copy(alpha = 0.85f)
            isWaterRipple -> if (checked) glass.accentPrimary.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.11f)
            isObsidianClear -> if (checked) glass.accentPrimary.copy(alpha = 0.30f) else Color(0xCC090B0E)
            checked -> glass.accentPrimary.copy(alpha = if (glass.isDark) 0.42f else 0.34f)
            else -> if (glass.isDark) Color.White.copy(alpha = 0.12f) else Color(0x260F172A)
        },
        animationSpec = if (reducedMotion) snap() else tween(240),
        label = "dropletTrackColor"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isEmeraldAurora -> if (checked) CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.84f) else CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.65f)
            isWaterRipple -> if (checked) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.36f)
            checked -> glass.accentPrimary.copy(alpha = 0.80f)
            else -> glass.glassBorder
        },
        animationSpec = if (reducedMotion) snap() else tween(240),
        label = "dropletBorderColor"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 44.dp)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
    ) {
        Canvas(
            modifier = Modifier
                .width(54.dp)
                .height(30.dp)
        ) {
            val w = size.width
            val h = size.height
            val cornerR = h / 2f
            val alphaMult = if (enabled) 1f else 0.45f

            drawRoundRect(
                color = trackColor.copy(alpha = trackColor.alpha * alphaMult),
                cornerRadius = CornerRadius(cornerR, cornerR)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f * alphaMult), Color.Transparent),
                    startY = 0f,
                    endY = h * 0.55f
                ),
                size = Size(w, h * 0.55f),
                cornerRadius = CornerRadius(cornerR, cornerR)
            )
            drawRoundRect(
                color = borderColor.copy(alpha = borderColor.alpha * alphaMult),
                cornerRadius = CornerRadius(cornerR, cornerR),
                style = Stroke(width = 1.2.dp.toPx())
            )

            val clampedF = fraction.coerceIn(0f, 1f)
            val pad = 3.5.dp.toPx()
            val baseRadius = (h / 2f) - pad
            val travel = w - (pad + baseRadius) * 2f
            val centerX = pad + baseRadius + travel * clampedF
            val centerY = h / 2f

            val motionWave = if (reducedMotion) 0f else sin(clampedF * PI.toFloat()).coerceAtLeast(0f)
            val rx = baseRadius * (1f + motionWave * 0.34f)
            val ry = baseRadius * (1f - motionWave * 0.14f)

            val thumbLeft = centerX - rx
            val thumbTop = centerY - ry
            val thumbBrush = Brush.radialGradient(
                colors = if (checked) {
                    listOf(Color.White, Color(0xFFE0F7FF), glass.accentPrimary.copy(alpha = 0.85f))
                } else {
                    listOf(Color.White, Color(0xFFDDE7F7), Color(0xFF94A3B8))
                },
                center = Offset(centerX - rx * 0.28f, centerY - ry * 0.30f),
                radius = rx * 1.4f
            )
            drawRoundRect(
                brush = thumbBrush,
                topLeft = Offset(thumbLeft, thumbTop),
                size = Size(rx * 2f, ry * 2f),
                cornerRadius = CornerRadius(ry, ry),
                alpha = alphaMult
            )

            drawCircle(
                color = Color.White.copy(alpha = 0.85f * alphaMult),
                radius = baseRadius * 0.26f,
                center = Offset(centerX - rx * 0.28f, centerY - ry * 0.28f)
            )
        }
    }
}

@Composable
fun AnimatedRefreshButton(
    isRefreshing: Boolean,
    onClick: () -> Unit,
    tint: Color = LocalGlassColors.current.accentPrimary
) {
    val triggerHaptic = rememberSafeHaptic()
    val rotation = remember { Animatable(0f) }
    var tapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(isRefreshing, tapCount) {
        if (isRefreshing) {
            while (true) {
                val start = rotation.value % 360f
                rotation.snapTo(start)
                rotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 680, easing = LinearEasing)
                )
            }
        } else if (tapCount > 0) {
            val current = rotation.value % 360f
            val target = 360f
            rotation.snapTo(current)
            val remainingFrac = ((target - current) / 360f).coerceIn(0.25f, 1f)
            rotation.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = (520 * remainingFrac).toInt().coerceAtLeast(180),
                    easing = FastOutSlowInEasing
                )
            )
            rotation.snapTo(0f)
        } else {
            val current = rotation.value % 360f
            if (current > 1f) {
                rotation.snapTo(current)
                rotation.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                )
            }
            rotation.snapTo(0f)
        }
    }

    LiquidGlassIconButton(
        onClick = {
            tapCount++
            onClick()
        }
    ) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh",
            tint = tint,
            modifier = Modifier.graphicsLayer {
                rotationZ = rotation.value
            }
        )
    }
}

/**
 * Apple-inspired circular Liquid Glass icon capsule in Water Ripple UI mode.
 * Preserves standard IconButton styling in Classic and Obsidian themes.
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val isWaterRipple = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val triggerHaptic = rememberSafeHaptic()

    if (!isWaterRipple && !isEmeraldAurora) {
        IconButton(
            onClick = {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            modifier = modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center, content = content)
        }
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.91f else 1f,
        animationSpec = if (reducedMotion) snap() else LiquidMotionTokens.buttonPressSpring,
        label = "glassIconScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (!reducedMotion) {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
            }
            .clip(CircleShape)
            .drawBehind {
                drawCircle(
                    brush = if (isEmeraldAurora) {
                        Brush.verticalGradient(
                            listOf(
                                CourseHubPalette.EmeraldCardTopLeft.copy(alpha = 0.76f),
                                CourseHubPalette.EmeraldCardCenter.copy(alpha = 0.86f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.24f),
                                glass.elevatedSurface.copy(alpha = 0.42f),
                                Color(0xFF060E1A).copy(alpha = 0.48f)
                            )
                        )
                    }
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.Transparent
                        ),
                        center = Offset(this.size.width * 0.34f, this.size.height * 0.22f),
                        radius = this.size.minDimension * 0.56f
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = if (isEmeraldAurora) {
                    Brush.linearGradient(
                        listOf(
                            CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.56f),
                            CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.50f),
                            CourseHubPalette.EmeraldCyanRing.copy(alpha = 0.36f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.72f),
                            glass.accentPrimary.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.42f)
                        )
                    )
                },
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        content = content
    )
}

@Composable
fun PrismaticAvatarRing(
    initials: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current

    val angleState: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(25f) }
    } else {
        val transition = rememberInfiniteTransition(label = "prismRing")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing)
            ),
            label = "prismAngle"
        )
    }

    val isEmeraldAurora = LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA
    val sweepColors = remember(glass, isEmeraldAurora) {
        if (isEmeraldAurora) {
            listOf(
                CourseHubPalette.EmeraldCyanRing,
                CourseHubPalette.EmeraldMint,
                CourseHubPalette.EmeraldChampagne,
                CourseHubPalette.EmeraldChampagneGlow,
                CourseHubPalette.EmeraldCyanRing
            )
        } else {
            listOf(
                CourseHubPalette.AuroraLime,
                glass.accentPrimary,
                glass.accentSecondary,
                CourseHubPalette.AuroraAmber,
                CourseHubPalette.AuroraMint,
                CourseHubPalette.AuroraLime
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .drawBehind {
                rotate(angleState.value) {
                    drawCircle(brush = Brush.sweepGradient(sweepColors))
                }
            }
            .padding(2.5.dp)
            .clip(CircleShape)
            .background(glass.baseBg)
    ) {
        Text(
            text = initials.trim().split(" ").filter { it.isNotBlank() }
                .take(2).joinToString("") { it.first().uppercase() }
                .ifBlank { "CH" },
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
        )
    }
}

@Composable
fun PearlPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val isWaterRipple = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val triggerHaptic = rememberSafeHaptic()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) LiquidMotionTokens.BUTTON_PRESS_SCALE else 1f,
        animationSpec = if (reducedMotion) snap() else CourseHubMotion.buttonCompressionSpring,
        label = "pearlScale"
    )
    val contentColor = when {
        isEmeraldAurora -> CourseHubPalette.EmeraldSoftWhite
        isWaterRipple -> Color.White
        else -> CourseHubPalette.PearlInk
    }
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                if (!reducedMotion) {
                    scaleX = scaleState.value
                    scaleY = scaleState.value
                }
            }
            .height(52.dp)
            .clip(pillShape)
            .then(
                if (isEmeraldAurora) {
                    Modifier.drawBehind {
                        val r = size.height / 2f
                        val alphaMult = if (enabled) 1f else 0.45f
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    CourseHubPalette.EmeraldTopLeft.copy(alpha = 0.88f * alphaMult),
                                    CourseHubPalette.EmeraldCardTopLeft.copy(alpha = 0.88f * alphaMult),
                                    CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.80f * alphaMult)
                                )
                            ),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(CourseHubPalette.EmeraldChampagne.copy(alpha = 0.14f * alphaMult), Color.Transparent),
                                startY = 0f,
                                endY = size.height * 0.46f
                            ),
                            size = Size(size.width, size.height * 0.46f),
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                } else if (isWaterRipple) {
                    Modifier.drawBehind {
                        val r = size.height / 2f
                        val alphaMult = if (enabled) 1f else 0.45f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.28f * alphaMult),
                                    glass.accentPrimary.copy(alpha = 0.26f * alphaMult),
                                    Color(0xFF0A1628).copy(alpha = 0.48f * alphaMult)
                                )
                            ),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.42f * alphaMult), Color.Transparent),
                                startY = 0f,
                                endY = size.height * 0.48f
                            ),
                            size = Size(size.width, size.height * 0.48f),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.85f * alphaMult),
                                    glass.accentPrimary.copy(alpha = 0.55f * alphaMult),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(r * 0.7f, 1.4f),
                            end = Offset((size.width - r * 0.7f).coerceAtLeast(r), 1.4f),
                            strokeWidth = 1.8f
                        )
                    }
                } else {
                    Modifier.background(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFFFFFFFF),
                                Color(0xFFEAF2FF),
                                Color(0xFFF6F1FF)
                            )
                        ),
                        alpha = if (enabled) 1f else 0.45f
                    )
                }
            )
            .border(
                width = if (isWaterRipple || isEmeraldAurora) 1.15.dp else 1.dp,
                brush = if (isEmeraldAurora) {
                    Brush.linearGradient(
                        listOf(
                            CourseHubPalette.EmeraldCyanRing.copy(alpha = 0.56f),
                            CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.48f),
                            CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.62f)
                        )
                    )
                } else if (isWaterRipple) {
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.82f),
                            glass.accentPrimary.copy(alpha = 0.62f),
                            Color.White.copy(alpha = 0.28f),
                            glass.accentSecondary.copy(alpha = 0.48f)
                        )
                    )
                } else {
                    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.85f)))
                },
                shape = pillShape
            )
            .radialWaterTouchRipple(
                enabled = enabled && !loading,
                primaryColor = if (isEmeraldAurora) CourseHubPalette.EmeraldMint else glass.accentPrimary,
                secondaryColor = if (isEmeraldAurora) CourseHubPalette.EmeraldChampagne else glass.accentSecondary
            )
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interactionSource,
                indication = null
            ) {
                triggerHaptic(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 24.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PrismaticPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val isObsidianClear = uiStyle == GlassUiStyle.OBSIDIAN_LIQUID_CLEAR
    val isWaterRipple = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val triggerHaptic = rememberSafeHaptic()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) LiquidMotionTokens.BUTTON_PRESS_SCALE else 1f,
        animationSpec = if (reducedMotion) snap() else CourseHubMotion.buttonCompressionSpring,
        label = "pillScale"
    )

    val gradient = remember(glass, isObsidianClear, isWaterRipple, isEmeraldAurora) {
        when {
            isEmeraldAurora -> Brush.horizontalGradient(
                listOf(
                    CourseHubPalette.EmeraldSubCardBronze.copy(alpha = 0.92f),
                    CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.88f),
                    CourseHubPalette.EmeraldChampagneGlow.copy(alpha = 0.78f)
                )
            )
            isWaterRipple -> Brush.linearGradient(
                listOf(
                    glass.accentPrimary.copy(alpha = 0.38f),
                    CourseHubPalette.WaterElectricBlue.copy(alpha = 0.30f),
                    glass.accentSecondary.copy(alpha = 0.28f)
                )
            )
            isObsidianClear -> Brush.linearGradient(
                listOf(
                    Color(0xFF232933),
                    glass.accentPrimary.copy(alpha = 0.58f),
                    Color(0xFF1A2029)
                )
            )
            else -> Brush.horizontalGradient(
                listOf(
                    glass.accentPrimary,
                    CourseHubPalette.AuroraIndigo,
                    glass.accentSecondary
                )
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                if (!reducedMotion) {
                    scaleX = scaleState.value
                    scaleY = scaleState.value
                }
            }
            .height(50.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                brush = gradient,
                alpha = if (enabled) 1f else 0.45f
            )
            .then(
                if (isWaterRipple) {
                    Modifier.drawBehind {
                        val r = size.height / 2f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                                startY = 0f,
                                endY = size.height * 0.48f
                            ),
                            size = Size(size.width, size.height * 0.48f),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.78f),
                                    glass.accentPrimary.copy(alpha = 0.55f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(r * 0.65f, 1.4f),
                            end = Offset((size.width - r * 0.65f).coerceAtLeast(r), 1.4f),
                            strokeWidth = 1.6f
                        )
                    }
                } else Modifier
            )
            .border(
                width = if (isWaterRipple || isEmeraldAurora) 1.2.dp else 1.dp,
                brush = if (isEmeraldAurora) {
                    Brush.linearGradient(
                        listOf(
                            CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.85f),
                            CourseHubPalette.EmeraldChampagne.copy(alpha = 0.68f),
                            CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.72f)
                        )
                    )
                } else if (isWaterRipple) {
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.78f),
                            glass.accentPrimary.copy(alpha = 0.65f),
                            glass.accentSecondary.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.35f)
                        )
                    )
                } else {
                    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.35f)))
                },
                shape = RoundedCornerShape(999.dp)
            )
            .radialWaterTouchRipple(
                enabled = enabled && !loading,
                primaryColor = if (isEmeraldAurora) CourseHubPalette.EmeraldChampagne else glass.accentPrimary,
                secondaryColor = if (isEmeraldAurora) CourseHubPalette.EmeraldMint else glass.accentSecondary
            )
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interactionSource,
                indication = null
            ) {
                triggerHaptic(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 22.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    leadingIcon: ImageVector? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val glass = LocalGlassColors.current
    val isWaterRipple = LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE
    val reducedMotion = LocalReducedMotion.current
    var passwordVisible by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }

    val focusGlowState = animateFloatAsState(
        targetValue = if (isFocused && isWaterRipple) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(LiquidMotionTokens.FOCUS_GLOW_MS),
        label = "fieldFocusGlow"
    )

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = if (isFocused && isWaterRipple) glass.accentPrimary else glass.textSecondary) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder, color = glass.textSecondary.copy(alpha = 0.65f)) }
        } else null,
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        leadingIcon = leadingIcon?.let {
            { Icon(it, contentDescription = null, tint = glass.accentPrimary) }
        },
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                        tint = glass.textSecondary
                    )
                }
            }
        } else null,
        visualTransformation = if (isPassword && !passwordVisible) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = glass.textPrimary,
            unfocusedTextColor = glass.textPrimary,
            cursorColor = glass.accentPrimary,
            focusedContainerColor = if (isWaterRipple) glass.elevatedSurface.copy(alpha = 0.88f) else glass.elevatedSurface,
            unfocusedContainerColor = glass.elevatedSurface.copy(alpha = 0.65f),
            focusedBorderColor = glass.accentPrimary,
            unfocusedBorderColor = glass.glassBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .then(
                if (isWaterRipple) {
                    Modifier.drawBehind {
                        val g = focusGlowState.value
                        if (g > 0.01f) {
                            drawRoundRect(
                                color = glass.accentPrimary.copy(alpha = 0.16f * g),
                                cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                                style = Stroke(width = 4.dp.toPx())
                            )
                        }
                    }
                } else Modifier
            )
    )
}

@Composable
fun <T> GlassDropdownSelector(
    label: String,
    items: List<T>,
    selectedItem: T?,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val isWaterRipple = LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE
    val triggerHaptic = rememberSafeHaptic()
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (isWaterRipple) {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.14f),
                                glass.elevatedSurface.copy(alpha = 0.56f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                glass.elevatedSurface.copy(alpha = 0.72f),
                                glass.elevatedSurface.copy(alpha = 0.72f)
                            )
                        )
                    }
                )
                .border(
                    1.dp,
                    if (isWaterRipple) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.52f),
                                glass.accentPrimary.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.16f)
                            )
                        )
                    } else {
                        Brush.linearGradient(listOf(glass.glassBorder, glass.glassBorder))
                    },
                    RoundedCornerShape(18.dp)
                )
                .clickable {
                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                    expanded = true
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 11.sp, color = glass.textSecondary)
                Text(
                    text = selectedItem?.let(itemLabel) ?: "Select...",
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = glass.accentPrimary)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(glass.baseBg)
        ) {
            if (items.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No items available", color = glass.textSecondary) },
                    onClick = { expanded = false }
                )
            } else {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(itemLabel(item), color = glass.textPrimary) },
                        onClick = {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            onSelect(item)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun GlassBadge(
    text: String,
    color: Color = LocalGlassColors.current.accentPrimary,
    modifier: Modifier = Modifier
) {
    val isWaterRipple = LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE
    val reducedMotion = LocalReducedMotion.current
    val animColor by animateColorAsState(
        targetValue = color,
        animationSpec = if (reducedMotion) snap() else CourseHubMotion.smallTween(200),
        label = "badgeColor"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (isWaterRipple) {
                    Brush.verticalGradient(
                        listOf(
                            animColor.copy(alpha = 0.22f),
                            animColor.copy(alpha = 0.11f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(
                            animColor.copy(alpha = 0.16f),
                            animColor.copy(alpha = 0.16f)
                        )
                    )
                }
            )
            .border(
                1.dp,
                if (isWaterRipple) {
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.40f),
                            animColor.copy(alpha = 0.52f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        listOf(
                            animColor.copy(alpha = 0.45f),
                            animColor.copy(alpha = 0.45f)
                        )
                    )
                },
                RoundedCornerShape(999.dp)
            )
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = animColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun AnimatedStatNumber(
    value: Int,
    suffix: String = "",
    color: Color,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val privacyBlur = LocalPrivacyBlur.current
    val animatedVal by animateIntAsState(
        targetValue = value,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "statCounter"
    )
    Text(
        text = if (privacyBlur) "•••" else "$animatedVal$suffix",
        color = color,
        style = style.copy(fontFeatureSettings = "tnum"),
        fontWeight = fontWeight,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
fun LiquidBrandingFooter(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val glass = LocalGlassColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 4.dp else 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(
                    if (LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA) {
                        Brush.horizontalGradient(
                            listOf(
                                CourseHubPalette.EmeraldCardTopLeft.copy(alpha = 0.94f),
                                CourseHubPalette.EmeraldCardCenter.copy(alpha = 0.95f)
                            )
                        )
                    } else if (LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE) {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color(0x420A1628)
                            )
                        )
                    } else {
                        val flat = if (glass.isDark) Color(0x660E1834) else Color(0xB8FFFFFF)
                        Brush.verticalGradient(listOf(flat, flat))
                    }
                )
                .border(
                    1.dp,
                    if (LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.60f),
                                glass.accentPrimary.copy(alpha = 0.48f),
                                glass.accentSecondary.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.38f)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            listOf(
                                glass.accentPrimary.copy(alpha = 0.45f),
                                glass.glassBorder,
                                glass.accentSecondary.copy(alpha = 0.45f)
                            )
                        )
                    },
                    RoundedCornerShape(999.dp)
                )
                .padding(
                    horizontal = if (compact) 14.dp else 18.dp,
                    vertical = if (compact) 6.dp else 8.dp
                )
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(glass.accentPrimary)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Developed by Hriddhi, Owned by Lucifer",
                color = glass.textPrimary.copy(alpha = 0.90f),
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassShimmerSkeleton(
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    cornerRadius: Dp = 22.dp
) {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current
    val shiftState: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        transition.animateFloat(
            initialValue = -300f,
            targetValue = 900f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing)
            ),
            label = "shimmerShift"
        )
    }
    val isEmeraldAurora = LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA
    val base = when {
        isEmeraldAurora -> CourseHubPalette.EmeraldSubCardGreen.copy(alpha = 0.62f)
        glass.isDark -> Color.White.copy(alpha = 0.06f)
        else -> Color(0x180F172A)
    }
    val highlight = when {
        isEmeraldAurora -> CourseHubPalette.EmeraldChampagne.copy(alpha = 0.16f)
        glass.isDark -> Color.White.copy(alpha = 0.15f)
        else -> Color(0x30FFFFFF)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .drawBehind {
                val brush = if (reducedMotion) {
                    Brush.linearGradient(listOf(base, base))
                } else {
                    val shift = shiftState.value
                    Brush.linearGradient(
                        colors = listOf(base, highlight, base),
                        start = Offset(shift, 0f),
                        end = Offset(shift + 320f, 180f)
                    )
                }
                drawRect(brush)
            }
            .border(1.dp, glass.glassBorder, RoundedCornerShape(cornerRadius))
    )
}

@Composable
fun DynamicGlassToast(
    message: String?,
    isError: Boolean = false,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = if (reducedMotion) fadeIn(snap()) else slideInVertically(CourseHubMotion.smallTween(240)) { -it } + fadeIn(CourseHubMotion.smallTween(220)),
        exit = if (reducedMotion) fadeOut(snap()) else slideOutVertically(CourseHubMotion.smallTween(180)) { -it } + fadeOut(CourseHubMotion.smallTween(160)),
        modifier = modifier
    ) {
        val isEmeraldToast = LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA
        val accent = when {
            isError -> CourseHubPalette.AuroraCoral
            isEmeraldToast -> CourseHubPalette.EmeraldMint
            else -> CourseHubPalette.AuroraLime
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    when (LocalGlassUiStyle.current) {
                        GlassUiStyle.EMERALD_AURORA -> Brush.horizontalGradient(
                            listOf(
                                CourseHubPalette.EmeraldCardTopLeft.copy(alpha = 0.95f),
                                CourseHubPalette.EmeraldCardCenter.copy(alpha = 0.96f),
                                CourseHubPalette.EmeraldCardBottomRight.copy(alpha = 0.94f)
                            )
                        )
                        GlassUiStyle.WATER_RIPPLE -> Brush.verticalGradient(
                            listOf(
                                Color(0xCC182840),
                                Color(0xDE08101C)
                            )
                        )
                        else -> Brush.verticalGradient(
                            listOf(
                                LocalGlassColors.current.baseBg.copy(alpha = 0.94f),
                                LocalGlassColors.current.baseBg.copy(alpha = 0.94f)
                            )
                        )
                    }
                )
                .border(
                    1.dp,
                    when (LocalGlassUiStyle.current) {
                        GlassUiStyle.EMERALD_AURORA -> Brush.linearGradient(
                            listOf(
                                CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.62f),
                                accent.copy(alpha = 0.58f)
                            )
                        )
                        GlassUiStyle.WATER_RIPPLE -> Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.65f), accent.copy(alpha = 0.65f))
                        )
                        else -> Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.58f), accent.copy(alpha = 0.58f))
                        )
                    },
                    RoundedCornerShape(999.dp)
                )
                .clickable { onDismiss() }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.NotificationsActive else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message.orEmpty(),
                color = LocalGlassColors.current.textPrimary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun OfflineStatusBanner(isOffline: Boolean, pendingSyncCount: Int) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = isOffline || pendingSyncCount > 0,
        enter = if (reducedMotion) fadeIn(snap()) else expandVertically() + fadeIn(),
        exit = if (reducedMotion) fadeOut(snap()) else shrinkVertically() + fadeOut()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isOffline) CourseHubPalette.AuroraAmber.copy(alpha = 0.2f)
                    else LocalGlassColors.current.accentPrimary.copy(alpha = 0.18f)
                )
                .border(
                    1.dp,
                    if (isOffline) CourseHubPalette.AuroraAmber.copy(alpha = 0.45f)
                    else LocalGlassColors.current.accentPrimary.copy(alpha = 0.45f),
                    RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = if (isOffline) CourseHubPalette.AuroraAmber else LocalGlassColors.current.accentPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    isOffline && pendingSyncCount > 0 -> "Offline mode • Showing cached data ($pendingSyncCount pending sync)"
                    isOffline -> "Offline mode • Showing cached courses & documents"
                    else -> "Syncing $pendingSyncCount offline updates..."
                },
                style = MaterialTheme.typography.labelMedium,
                color = LocalGlassColors.current.textPrimary
            )
        }
    }
}

data class GlassNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

@Composable
fun GlassFloatingNavBar(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pageOffset: Float? = null
) {
    val glass = LocalGlassColors.current
    val uiStyle = LocalGlassUiStyle.current
    val isObsidianClear = uiStyle == GlassUiStyle.OBSIDIAN_LIQUID_CLEAR
    val isWaterRipple = uiStyle == GlassUiStyle.WATER_RIPPLE
    val isDarkLiquidFluid = uiStyle == GlassUiStyle.DARK_LIQUID_FLUID
    val isEmeraldAurora = uiStyle == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val triggerHaptic = rememberSafeHaptic()
    val count = items.size.coerceAtLeast(1)

    val animatedIndex by animateFloatAsState(
        targetValue = (pageOffset ?: selectedIndex.toFloat()).coerceIn(0f, (count - 1).toFloat()),
        animationSpec = if (reducedMotion || pageOffset != null) snap() else CourseHubMotion.navFluidSpring,
        label = "liquidNavPos"
    )
    val effectivePos = if (reducedMotion) selectedIndex.toFloat() else (pageOffset ?: animatedIndex).coerceIn(0f, (count - 1).toFloat())

    val navBgBrush = remember(glass, isObsidianClear, isWaterRipple, isDarkLiquidFluid, isEmeraldAurora) {
        when {
            isEmeraldAurora -> Brush.horizontalGradient(
                colors = listOf(
                    Color(0xD61A2C2A),
                    Color(0xDE151E20),
                    Color(0xD6362C22)
                )
            )
            isDarkLiquidFluid -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xC2383436),
                    Color(0xD9241B19)
                )
            )
            isWaterRipple -> Brush.verticalGradient(
                colors = listOf(
                    Color(0x5E16253A),
                    Color(0x8208101C)
                )
            )
            isObsidianClear -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xEB1A1E25),
                    Color(0xF50E1116)
                )
            )
            else -> Brush.verticalGradient(
                colors = listOf(
                    if (glass.isDark) Color(0xA6162246) else Color(0xE0FFFFFF),
                    if (glass.isDark) Color(0xD60A1128) else Color(0xD4EDF4FF)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(navBgBrush)
                .then(
                    if (isWaterRipple) {
                        Modifier.drawBehind {
                            val r = 32.dp.toPx()
                            // Upper crystal dome sheen across the floating dock
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                                    startY = 0f,
                                    endY = size.height * 0.44f
                                ),
                                size = Size(size.width, size.height * 0.44f),
                                cornerRadius = CornerRadius(r, r)
                            )
                            // Crisp top optical specular ridge
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.78f),
                                        glass.accentPrimary.copy(alpha = 0.45f),
                                        Color.White.copy(alpha = 0.62f),
                                        Color.Transparent
                                    )
                                ),
                                start = Offset(r, 1.2f),
                                end = Offset((size.width - r).coerceAtLeast(r), 1.2f),
                                strokeWidth = 1.8f
                            )
                        }
                    } else Modifier
                )
                .border(
                    width = if (isWaterRipple || isEmeraldAurora) 1.1.dp else 1.dp,
                    brush = if (isEmeraldAurora) {
                        Brush.linearGradient(
                            listOf(
                                CourseHubPalette.EmeraldCyanRing.copy(alpha = 0.42f),
                                CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.46f),
                                CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.54f)
                            )
                        )
                    } else if (isWaterRipple) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.74f),
                                glass.accentPrimary.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0.16f),
                                glass.accentSecondary.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.46f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                glass.specularHighlight,
                                glass.glassBorder
                            )
                        )
                    },
                    shape = RoundedCornerShape(32.dp)
                )
                .padding(horizontal = 6.dp, vertical = 7.dp)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val slotW = size.width / count.toFloat()
                val frac = effectivePos - floor(effectivePos)
                val liquidStretch = if (reducedMotion) 0f else sin(frac * PI.toFloat()).coerceAtLeast(0f)
                val pillW = (slotW * (0.92f + liquidStretch * 0.24f)).coerceAtMost(size.width)
                val pillH = size.height * (1f - liquidStretch * 0.08f)
                val centerX = (effectivePos + 0.5f) * slotW
                val left = (centerX - pillW / 2f).coerceIn(0f, (size.width - pillW).coerceAtLeast(0f))
                val top = (size.height - pillH) / 2f
                val cr = CornerRadius(22.dp.toPx(), 22.dp.toPx())

                if (isWaterRipple) {
                    // Apple iOS 26 3D Morphing Optical Liquid Glass Lens Bubble
                    val lensW = (slotW * (0.96f + liquidStretch * 0.30f)).coerceAtMost(size.width)
                    val lensH = size.height * (1f - liquidStretch * 0.05f)
                    val lensLeft = (centerX - lensW / 2f).coerceIn(0f, (size.width - lensW).coerceAtLeast(0f))
                    val lensTop = (size.height - lensH) / 2f
                    val lensCr = CornerRadius(24.dp.toPx(), 24.dp.toPx())

                    // Luminous underwater caustic glow beneath the glass bubble
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glass.accentPrimary.copy(alpha = 0.34f),
                                glass.accentSecondary.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(lensLeft + lensW * 0.5f, lensTop + lensH * 0.62f),
                            radius = lensW * 0.78f
                        ),
                        topLeft = Offset(lensLeft, lensTop),
                        size = Size(lensW, lensH),
                        cornerRadius = lensCr
                    )

                    // Crystal-clear optical glass dome fill
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.30f),
                                glass.accentPrimary.copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.08f)
                            ),
                            startY = lensTop,
                            endY = lensTop + lensH
                        ),
                        topLeft = Offset(lensLeft, lensTop),
                        size = Size(lensW, lensH),
                        cornerRadius = lensCr
                    )

                    // Crisp curved upper optical specular reflection dome
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.58f), Color.Transparent),
                            startY = lensTop,
                            endY = lensTop + lensH * 0.38f
                        ),
                        topLeft = Offset(lensLeft + 3f, lensTop + 1.5f),
                        size = Size((lensW - 6f).coerceAtLeast(0f), lensH * 0.38f),
                        cornerRadius = lensCr
                    )

                    // Bottom optical bounce caustic line inside lens
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                glass.accentPrimary.copy(alpha = 0.65f),
                                Color.White.copy(alpha = 0.62f),
                                glass.accentSecondary.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(lensLeft + 16.dp.toPx(), lensTop + lensH - 1.5f),
                        end = Offset((lensLeft + lensW - 16.dp.toPx()).coerceAtLeast(lensLeft + 16.dp.toPx()), lensTop + lensH - 1.5f),
                        strokeWidth = 2.0f
                    )

                    // Prismatic chromatic edge refraction rim (pure white -> cyan -> violet -> silver)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.90f),
                                glass.accentPrimary.copy(alpha = 0.72f),
                                glass.accentSecondary.copy(alpha = 0.54f),
                                Color.White.copy(alpha = 0.68f)
                            ),
                            start = Offset(lensLeft, lensTop),
                            end = Offset(lensLeft + lensW, lensTop + lensH)
                        ),
                        topLeft = Offset(lensLeft, lensTop),
                        size = Size(lensW, lensH),
                        cornerRadius = lensCr,
                        style = Stroke(width = 1.35.dp.toPx())
                    )
                } else if (isEmeraldAurora) {
                    // Exact Reference Image 01 active nav pill: dark glass with warm champagne-gold bottom glow bar
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                CourseHubPalette.EmeraldCardTopLeft.copy(alpha = 0.72f),
                                CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.42f)
                            ),
                            startY = top,
                            endY = top + pillH
                        ),
                        topLeft = Offset(left, top),
                        size = Size(pillW, pillH),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                CourseHubPalette.EmeraldChampagne.copy(alpha = 0.56f),
                                CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.35f),
                                CourseHubPalette.EmeraldGoldBorder.copy(alpha = 0.64f)
                            ),
                            start = Offset(left, top),
                            end = Offset(left + pillW, top + pillH)
                        ),
                        topLeft = Offset(left, top),
                        size = Size(pillW, pillH),
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    val barW = (pillW * 0.44f).coerceAtLeast(18.dp.toPx())
                    val barLeft = left + (pillW - barW) / 2f
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                CourseHubPalette.EmeraldChampagne,
                                CourseHubPalette.EmeraldActiveGold,
                                Color.Transparent
                            )
                        ),
                        start = Offset(barLeft, top + pillH - 2.dp.toPx()),
                        end = Offset(barLeft + barW, top + pillH - 2.dp.toPx()),
                        strokeWidth = 2.6.dp.toPx()
                    )
                } else if (isObsidianClear) {
                    // WWDC Liquid Clear Morphing Glass Lens over Matte Obsidian Dock
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                glass.accentPrimary.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0.08f)
                            ),
                            startY = top,
                            endY = top + pillH
                        ),
                        topLeft = Offset(left, top),
                        size = Size(pillW, pillH),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.48f), Color.Transparent),
                            startY = top,
                            endY = top + pillH * 0.42f
                        ),
                        topLeft = Offset(left + 2f, top + 1f),
                        size = Size((pillW - 4f).coerceAtLeast(0f), pillH * 0.42f),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.70f),
                                glass.accentPrimary.copy(alpha = 0.55f),
                                Color.White.copy(alpha = 0.30f)
                            ),
                            start = Offset(left, top),
                            end = Offset(left + pillW, top + pillH)
                        ),
                        topLeft = Offset(left, top),
                        size = Size(pillW, pillH),
                        cornerRadius = cr,
                        style = Stroke(width = 1.15.dp.toPx())
                    )
                } else {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                glass.accentPrimary.copy(alpha = if (glass.isDark) 0.34f else 0.26f),
                                CourseHubPalette.AuroraIndigo.copy(alpha = if (glass.isDark) 0.44f else 0.22f)
                            ),
                            startY = top,
                            endY = top + pillH
                        ),
                        topLeft = Offset(left, top),
                        size = Size(pillW, pillH),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                            startY = top,
                            endY = top + pillH * 0.5f
                        ),
                        topLeft = Offset(left + 2f, top + 1f),
                        size = Size((pillW - 4f).coerceAtLeast(0f), pillH * 0.5f),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = glass.accentPrimary.copy(alpha = 0.62f),
                        topLeft = Offset(left, top),
                        size = Size(pillW, pillH),
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) (if (isEmeraldAurora) CourseHubPalette.EmeraldActiveGold else glass.accentPrimary) else glass.textSecondary,
                        animationSpec = if (reducedMotion) snap() else tween(220),
                        label = "navTint"
                    )
                    val bounceScale by animateFloatAsState(
                        targetValue = if (selected && !reducedMotion) 1.14f else 1f,
                        animationSpec = if (reducedMotion) snap() else spring(
                            stiffness = Spring.StiffnessMedium,
                            dampingRatio = Spring.DampingRatioMediumBouncy
                        ),
                        label = "navBounce"
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                triggerHaptic(HapticFeedbackType.TextHandleMove)
                                if (!selected) {
                                    onSelectIndex(index)
                                }
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    if (!reducedMotion) {
                                        scaleX = bounceScale
                                        scaleY = bounceScale
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = iconTint,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (item.badgeCount > 0) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(CourseHubPalette.AuroraCoral)
                                    ) {
                                        Text(
                                            text = if (item.badgeCount > 9) "9+" else "${item.badgeCount}",
                                            color = Color.White,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = iconTint,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
