package com.coursehub.hriddhi.lms.core.designsystem

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object CourseHubPalette {
    // Deep Obsidian-Indigo base for true Liquid Glass refraction
    val Obsidian950 = Color(0xFF050814)
    val Obsidian900 = Color(0xFF0A1024)
    val Obsidian850 = Color(0xFF111A36)
    val Obsidian800 = Color(0xFF1A264D)

    val LightBase = Color(0xFFEAF1FC)
    val LightTextPrimary = Color(0xFF0B1120)
    val LightTextSecondary = Color(0xFF475569)

    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFFB4C3DC)

    // Luminous Pearl CTA
    val PearlWhite = Color(0xFFF8FAFC)
    val PearlInk = Color(0xFF0B1120)

    // Refined Prismatic Accents
    val AuroraLime = Color(0xFFA3E635)
    val AuroraMint = Color(0xFF34D399)
    val AuroraAqua = Color(0xFF38BDF8)
    val AuroraIndigo = Color(0xFF4F6EF7)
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
    val topGloss: Color,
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
    // True translucent water-glass layers so ambient liquid orbs refract clearly through cards
    cardGradientStart = Color(0x2EFFFFFF),
    cardGradientMid = Color(0x5216234A),
    cardGradientEnd = Color(0x7A0A1128),
    topGloss = Color(0x24FFFFFF),
    elevatedSurface = Color(0x88101A38),
    glassBorder = Color(0x38FFFFFF),
    specularHighlight = Color(0x6BFFFFFF),
    textPrimary = CourseHubPalette.DarkTextPrimary,
    textSecondary = CourseHubPalette.DarkTextSecondary,
    aura1 = CourseHubPalette.AuroraIndigo.copy(alpha = 0.44f),
    aura2 = CourseHubPalette.AuroraAqua.copy(alpha = 0.34f),
    aura3 = CourseHubPalette.AuroraViolet.copy(alpha = 0.36f),
    aura4 = CourseHubPalette.AuroraMint.copy(alpha = 0.20f)
)

private val LightGlassColors = GlassColors(
    isDark = false,
    baseBg = CourseHubPalette.LightBase,
    cardGradientStart = Color(0xCCFFFFFF),
    cardGradientMid = Color(0x99F3F7FF),
    cardGradientEnd = Color(0x8AE1ECFC),
    topGloss = Color(0xB3FFFFFF),
    elevatedSurface = Color(0xBFFFFFFF),
    glassBorder = Color(0x260F172A),
    specularHighlight = Color(0xFFFFFFFF),
    textPrimary = CourseHubPalette.LightTextPrimary,
    textSecondary = CourseHubPalette.LightTextSecondary,
    aura1 = CourseHubPalette.AuroraIndigo.copy(alpha = 0.28f),
    aura2 = CourseHubPalette.AuroraAqua.copy(alpha = 0.32f),
    aura3 = CourseHubPalette.AuroraViolet.copy(alpha = 0.24f),
    aura4 = CourseHubPalette.AuroraMint.copy(alpha = 0.22f)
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
    primary = Color(0xFF1D4ED8),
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
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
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

    val targetGlass = if (darkTheme) DarkGlassColors else LightGlassColors
    val animBaseBg by animateColorAsState(targetGlass.baseBg, tween(320), label = "baseBg")
    val animTextPrimary by animateColorAsState(targetGlass.textPrimary, tween(320), label = "textP")
    val animTextSecondary by animateColorAsState(targetGlass.textSecondary, tween(320), label = "textS")

    val glassColors = targetGlass.copy(
        baseBg = animBaseBg,
        textPrimary = animTextPrimary,
        textSecondary = animTextSecondary
    )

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
