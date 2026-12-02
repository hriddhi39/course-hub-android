package com.coursehub.hriddhi.lms.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.coursehub.hriddhi.lms.core.designsystem.LocalReducedMotion
import kotlin.math.roundToInt

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Applies Android FLAG_SECURE for non-admin users to block screenshots & screen recording.
 * When enabled == false (e.g. for Admins / Super Admins), FLAG_SECURE is explicitly cleared.
 */
@Composable
fun SecureScreenEffect(enabled: Boolean = true) {
    val context = LocalContext.current
    androidx.compose.runtime.SideEffect {
        val window = context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    DisposableEffect(enabled) {
        val window = context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }
}

object WatermarkFormatter {
    fun maskEmailForWatermark(email: String, userId: String, fullName: String = ""): String {
        val parts = email.split("@")
        val name = parts.getOrNull(0).orEmpty()
        val domain = parts.getOrNull(1) ?: "coursehub"
        val safeName = if (name.length >= 2) {
            "${name.take(2)}***${name.takeLast(1)}"
        } else {
            "user"
        }
        val shortId = userId.take(8).uppercase()
        val prefix = fullName.trim().takeIf { it.isNotBlank() }?.let { "$it • " } ?: ""
        return "$prefix$safeName@$domain • ID:$shortId"
    }
}

@Composable
fun DynamicWatermarkOverlay(
    email: String,
    userId: String,
    fullName: String = "",
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val watermark = WatermarkFormatter.maskEmailForWatermark(email, userId, fullName)
    val transition = rememberInfiniteTransition(label = "watermarkDrift")
    val driftX by transition.animateFloat(
        initialValue = -55f,
        targetValue = 55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wmX"
    )
    val driftY by transition.animateFloat(
        initialValue = -70f,
        targetValue = 70f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wmY"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Text(
            text = watermark,
            color = Color.White.copy(alpha = 0.22f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    if (reducedMotion) IntOffset.Zero
                    else IntOffset(driftX.roundToInt(), driftY.roundToInt())
                }
                .rotate(-20f)
        )
    }
}
