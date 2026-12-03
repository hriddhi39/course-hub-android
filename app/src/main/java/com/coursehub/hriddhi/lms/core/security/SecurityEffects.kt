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
    fun shortUserId(userId: String): String =
        userId.trim().take(8).uppercase().ifBlank { "USER" }

    /**
     * Compact, privacy-clean anti-piracy watermark: displays ONLY Name + Short Student ID
     * (never exposes email address, keeps overlay compact and unobtrusive).
     */
    fun maskEmailForWatermark(email: String, userId: String, fullName: String = ""): String {
        val shortId = shortUserId(userId)
        val cleanName = fullName.trim()
        return if (cleanName.isNotBlank()) {
            "$cleanName • ID:$shortId"
        } else {
            "ID:$shortId"
        }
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
        initialValue = -50f,
        targetValue = 50f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wmX"
    )
    val driftY by transition.animateFloat(
        initialValue = -60f,
        targetValue = 60f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wmY"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Text(
            text = watermark,
            color = Color.White.copy(alpha = 0.12f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    if (reducedMotion) IntOffset.Zero
                    else IntOffset(driftX.roundToInt(), driftY.roundToInt())
                }
                .rotate(-16f)
        )
    }
}
