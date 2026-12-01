package com.coursehub.hriddhi.lms.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Exact Course Hub Palette from tailwind.config.ts & globals.css
object CourseHubPalette {
    val Obsidian950 = Color(0xFF07090F)
    val Obsidian900 = Color(0xFF0B0F1A)
    val Obsidian850 = Color(0xFF101624)
    val Obsidian800 = Color(0xFF151D30)

    val LightBase = Color(0xFFF2F5FB)
    val LightTextPrimary = Color(0xFF0B1120)
    val LightTextSecondary = Color(0xFF475569)

    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFF94A3B8)

    // 4-Color Prismatic Aura
    val AuroraLime = Color(0xFFA3E635)
    val AuroraMint = Color(0xFF34D399)
    val AuroraAqua = Color(0xFF38BDF8)
    val AuroraViolet = Color(0xFFA855F7)
    val AuroraAmber = Color(0xFFFB923C)
    val AuroraCoral = Color(0xFFFB7185)
}

@Immutable
data class GlassColors(
    val isDark: Boolean,
    val baseBg: Color,
    val cardGradientStart: Color,
    val cardGradientMid: Color,
    val cardGradientEnd: Color,
    val elevatedSurface: Color,
    val glassBorder: Color,
    val specularHighlight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val aura1: Color,
    val aura2: Color,
    val aura3: Color,
    val aura4: Color
)

private val DarkGlassColors = GlassColors(
    isDark = true,
    baseBg = CourseHubPalette.Obsidian950,
    cardGradientStart = Color(0x14FFFFFF),
    cardGradientMid = Color(0xB3101624),
    cardGradientEnd = Color(0xD90B0F1A),
    elevatedSurface = Color(0xC2111726),
    glassBorder = Color(0x21FFFFFF),
    specularHighlight = Color(0x28FFFFFF),
    textPrimary = CourseHubPalette.DarkTextPrimary,
    textSecondary = CourseHubPalette.DarkTextSecondary,
    aura1 = CourseHubPalette.AuroraLime.copy(alpha = 0.16f),
    aura2 = CourseHubPalette.AuroraAqua.copy(alpha = 0.18f),
    aura3 = CourseHubPalette.AuroraViolet.copy(alpha = 0.18f),
    aura4 = CourseHubPalette.AuroraAmber.copy(alpha = 0.15f)
)

private val LightGlassColors = GlassColors(
    isDark = false,
    baseBg = CourseHubPalette.LightBase,
    cardGradientStart = Color(0xE6FFFFFF),
    cardGradientMid = Color(0xCCF4F8FF),
    cardGradientEnd = Color(0xBFEAF0FB),
    elevatedSurface = Color(0xD9FFFFFF),
    glassBorder = Color(0x1F0F172A),
    specularHighlight = Color(0xE6FFFFFF),
    textPrimary = CourseHubPalette.LightTextPrimary,
    textSecondary = CourseHubPalette.LightTextSecondary,
    aura1 = CourseHubPalette.AuroraLime.copy(alpha = 0.22f),
    aura2 = CourseHubPalette.AuroraAqua.copy(alpha = 0.22f),
    aura3 = CourseHubPalette.AuroraViolet.copy(alpha = 0.19f),
    aura4 = CourseHubPalette.AuroraAmber.copy(alpha = 0.19f)
)

val LocalGlassColors = compositionLocalOf { DarkGlassColors }
val LocalReducedMotion = compositionLocalOf { false }

private val DarkColorScheme = darkColorScheme(
    primary = CourseHubPalette.AuroraAqua,
    onPrimary = CourseHubPalette.Obsidian950,
    secondary = CourseHubPalette.AuroraViolet,
    onSecondary = Color.White,
    tertiary = CourseHubPalette.AuroraLime,
    background = CourseHubPalette.Obsidian950,
    onBackground = CourseHubPalette.DarkTextPrimary,
    surface = CourseHubPalette.Obsidian900,
    onSurface = CourseHubPalette.DarkTextPrimary,
    surfaceVariant = CourseHubPalette.Obsidian850,
    onSurfaceVariant = CourseHubPalette.DarkTextSecondary,
    error = CourseHubPalette.AuroraCoral,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    tertiary = Color(0xFF059669),
    background = CourseHubPalette.LightBase,
    onBackground = CourseHubPalette.LightTextPrimary,
    surface = Color.White,
    onSurface = CourseHubPalette.LightTextPrimary,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = CourseHubPalette.LightTextSecondary,
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val CourseHubTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

private val CourseHubShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun CourseHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    userReducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemReducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val glassColors = if (darkTheme) DarkGlassColors else LightGlassColors

    CompositionLocalProvider(
        LocalGlassColors provides glassColors,
        LocalReducedMotion provides (userReducedMotion || systemReducedMotion)
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = CourseHubTypography,
            shapes = CourseHubShapes,
            content = content
        )
    }
}
