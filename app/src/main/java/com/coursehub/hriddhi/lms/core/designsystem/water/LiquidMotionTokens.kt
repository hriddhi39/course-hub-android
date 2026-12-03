package com.coursehub.hriddhi.lms.core.designsystem.water

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Centralized motion language for the Course Hub Water Ripple UI theme.
 * All animation durations and spring physics constants live here to avoid
 * hardcoded inconsistencies across screens.
 */
object LiquidMotionTokens {
    const val BUTTON_PRESS_MS = 130
    const val CARD_INTERACTION_MS = 260
    const val FOCUS_GLOW_MS = 240
    const val NAV_MORPH_MS = 400
    const val PAGE_TRANSITION_MS = 380
    const val MODAL_TRANSITION_MS = 380
    const val WATER_RIPPLE_DURATION_MS = 880

    const val BUTTON_PRESS_SCALE = 0.968f
    const val CARD_PRESS_SCALE = 0.976f
    const val NAV_ACTIVE_ICON_SCALE = 1.13f

    val buttonPressSpring: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    val cardRecoverySpring: SpringSpec<Float> = spring(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMediumLow
    )

    val navMorphSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.76f,
        stiffness = 320f
    )

    val iconScaleSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.64f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> pageEnterTween(durationMs: Int = PAGE_TRANSITION_MS): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = FastOutSlowInEasing)

    fun <T> pageExitTween(durationMs: Int = (PAGE_TRANSITION_MS * 0.72f).toInt()): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
}
