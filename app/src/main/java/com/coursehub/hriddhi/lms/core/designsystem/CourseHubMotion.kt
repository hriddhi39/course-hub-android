package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Unified, reusable spring-based animation system for Course Hub Android.
 * Respects Android reduced-motion accessibility settings via [LocalReducedMotion].
 */
object CourseHubMotion {
    const val BUTTON_PRESS_MS = 140
    const val SMALL_UI_MS = 220
    const val PAGE_ENTER_MS = 340
    const val PAGE_EXIT_MS = 260
    const val SHEET_DIALOG_MS = 360
    const val RADIAL_RIPPLE_MS = 560

    val premiumEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    val buttonCompressionSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 620f
    )

    val cardDepthSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.74f,
        stiffness = 380f
    )

    val navFluidSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 340f
    )

    fun <T> smallTween(durationMs: Int = SMALL_UI_MS): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = premiumEasing)

    fun <T> pageEnterTween(durationMs: Int = PAGE_ENTER_MS): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = premiumEasing)

    fun <T> pageExitTween(durationMs: Int = PAGE_EXIT_MS): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = FastOutSlowInEasing)

    fun <T> sheetTween(durationMs: Int = SHEET_DIALOG_MS): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = premiumEasing)
}

/**
 * Non-blocking tactile radial water ripple originating from exact touch coordinates.
 */
fun Modifier.radialWaterTouchRipple(
    enabled: Boolean,
    primaryColor: Color,
    secondaryColor: Color
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    if (!enabled || reducedMotion) return@composed this

    val scope = rememberCoroutineScope()
    var origin by remember { mutableStateOf<Offset?>(null) }
    val progress = remember { Animatable(1f) }

    this
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                    if (down != null) {
                        origin = down.position
                        scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = CourseHubMotion.RADIAL_RIPPLE_MS,
                                    easing = CourseHubMotion.premiumEasing
                                )
                            )
                        }
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            val center = origin
            val t = progress.value
            if (center != null && t < 0.995f) {
                val maxDx = maxOf(center.x, size.width - center.x)
                val maxDy = maxOf(center.y, size.height - center.y)
                val maxRadius = hypot(maxDx, maxDy).coerceAtLeast(48f) * 1.15f
                val currentRadius = (maxRadius * t).coerceAtLeast(4f)
                val fade = (1f - t).coerceIn(0f, 1f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.14f * fade),
                            secondaryColor.copy(alpha = 0.18f * fade),
                            Color.Transparent
                        ),
                        center = center,
                        radius = currentRadius
                    ),
                    radius = currentRadius,
                    center = center
                )

                drawCircle(
                    color = primaryColor.copy(alpha = 0.34f * fade),
                    radius = currentRadius * 0.92f,
                    center = center,
                    style = Stroke(width = (1.35.dp.toPx() * (0.6f + 0.4f * fade)))
                )

                if (t > 0.14f) {
                    val echoT = ((t - 0.14f) / 0.86f).coerceIn(0f, 1f)
                    val echoFade = (1f - echoT) * 0.65f
                    drawCircle(
                        color = secondaryColor.copy(alpha = 0.24f * echoFade),
                        radius = (maxRadius * 0.68f * echoT).coerceAtLeast(3f),
                        center = center,
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
            }
        }
}

/**
 * Staggered non-blocking card entrance for dashboards & lists.
 */
@Composable
fun StaggeredGlassEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) {
        Box(modifier = modifier) { content() }
        return
    }

    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, 6) * 42L)
        if (delayMs > 0L) delay(delayMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 320,
                easing = CourseHubMotion.premiumEasing
            )
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 26f
            val s = 0.976f + 0.024f * p
            scaleX = s
            scaleY = s
        }
    ) {
        content()
    }
}

@Composable
fun AnimatedGlassExpandable(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) fadeIn(tween(0)) else expandVertically(CourseHubMotion.smallTween(260)) + fadeIn(CourseHubMotion.smallTween(220)),
        exit = if (reducedMotion) fadeOut(tween(0)) else shrinkVertically(CourseHubMotion.smallTween(220)) + fadeOut(CourseHubMotion.smallTween(180)),
        modifier = modifier
    ) {
        content()
    }
}

@Composable
fun AnimatedGlassPopupReveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(CourseHubMotion.sheetTween(260)) + scaleIn(CourseHubMotion.sheetTween(320), initialScale = 0.94f),
        exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(CourseHubMotion.smallTween(180)) + scaleOut(CourseHubMotion.smallTween(200), targetScale = 0.96f),
        modifier = modifier
    ) {
        content()
    }
}
