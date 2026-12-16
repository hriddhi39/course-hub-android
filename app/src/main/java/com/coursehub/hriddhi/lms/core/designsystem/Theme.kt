package com.coursehub.hriddhi.lms.core.designsystem

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coursehub.hriddhi.lms.core.designsystem.water.LocalWaterRippleEngine
import com.coursehub.hriddhi.lms.core.designsystem.water.WaterQualityPreset
import com.coursehub.hriddhi.lms.core.designsystem.water.WaterRippleEngine
import com.coursehub.hriddhi.lms.core.designsystem.water.rememberPerformanceQualityManager
import com.coursehub.hriddhi.lms.core.preferences.GlassAccentTint
import com.coursehub.hriddhi.lms.core.preferences.GlassUiStyle

object CourseHubPalette {
    val Obsidian950 = Color(0xFF050814)
    val Obsidian900 = Color(0xFF0A1024)
    val Obsidian850 = Color(0xFF111A36)
    val Obsidian800 = Color(0xFF1A264D)

    // Water Ripple UI (Deep Charcoal Liquid + Apple Optical Glass)
    val DeepWater950 = Color(0xFF05080E)
    val DeepWater900 = Color(0xFF0B111C)
    val DeepWater850 = Color(0xFF121B2B)
    val WaterCyan = Color(0xFF38BDF8)
    val WaterElectricBlue = Color(0xFF3B82F6)
    val WaterViolet = Color(0xFF8B5CF6)

    // Dark Liquid Fluid Glass (Double-Layer Frosted Twilight-Slate -> Warm Sunset -> Mahogany)
    val FluidBackdropTop = Color(0xFF343C48)
    val FluidBackdropUpper = Color(0xFF424D5C)
    val FluidBackdropMid = Color(0xFF595356)
    val FluidBackdropHorizon = Color(0xFF6A463A)
    val FluidBackdropLower = Color(0xFF523026)
    val FluidBackdropBottom = Color(0xFF33201B)
    val FluidBaseDark = Color(0xFF261F1D)
    val FluidSurfaceDark = Color(0xFF2E2523)
    val FluidSurfaceVariant = Color(0xFF3B2F2C)
    val FluidSunsetAccent = Color(0xFFE0784D)
    val FluidMistTeal = Color(0xFF6ECBB8)
    val FluidWarmWhite = Color(0xFFF6F4F2)
    val FluidWarmMuted = Color(0xFFD0CAC5)

    // iPhone-Inspired Calm Sage Frosted Glass Palette (Default v3.0.0)
    val SageBg = Color(0xFF12201A)
    val SageSurface = Color(0xFF294239)
    val SageSecondary = Color(0xFF4F6C62)
    val SageAccent = Color(0xFF7D9A8E)
    val SageSoft = Color(0xFFB7CEC2)
    val SageText = Color(0xFFEEF5F0)
    val SageTextMuted = Color(0xFF9EB3A8)
    val SageCardFill = Color(0x21B7CEC2) // rgba(183,206,194,0.13)
    val SageCardBorder = Color(0x24EEF5F0)
    val SageDockFill = Color(0x2BD6E8E0) // rgba(214,232,224,0.17)
    val SageActivePill = Color(0x29EEF5F0)
    val SageDangerSoft = Color(0xFFE88C84)

    // THEME 01 — Emerald Aurora Glass (Exact Pixel-Sampled Palette from Reference Image 01)
    val EmeraldDeepBase = Color(0xFF0C1819)
    val EmeraldTopLeft = Color(0xFF0A3534)
    val EmeraldMidTeal = Color(0xFF1E4141)
    val EmeraldForestBottom = Color(0xFF233632)
    val EmeraldChampagneGlow = Color(0xFF735B3C)
    val EmeraldAmberBronze = Color(0xFF523F28)
    val EmeraldBronzeBottom = Color(0xFF52422D)
    val EmeraldCardTopLeft = Color(0xFF273331)
    val EmeraldCardCenter = Color(0xFF151E20)
    val EmeraldCardBottomRight = Color(0xFF3E362B)
    val EmeraldSubCardGreen = Color(0xFF162423)
    val EmeraldSubCardBronze = Color(0xFF292924)
    val EmeraldMint = Color(0xFF56C87D)
    val EmeraldCyanRing = Color(0xFF84ECCC)
    val EmeraldChampagne = Color(0xFFFFC886)
    val EmeraldGoldBorder = Color(0xFFFFB26B)
    val EmeraldActiveGold = Color(0xFFEAAE6F)
    val EmeraldSoftWhite = Color(0xFFEEF3F0)
    val EmeraldSilverGrey = Color(0xFF9EB0AE)

    val LightBase = Color(0xFFEAF1FC)
    val LightTextPrimary = Color(0xFF0B1120)
    val LightTextSecondary = Color(0xFF475569)

    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFFB4C3DC)

    val PearlWhite = Color(0xFFF8FAFC)
    val PearlInk = Color(0xFF0B1120)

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
    val aura4: Color,
    val accentPrimary: Color = CourseHubPalette.AuroraAqua,
    val accentSecondary: Color = CourseHubPalette.AuroraViolet
)

private val DarkGlassColors = GlassColors(
    isDark = true,
    baseBg = CourseHubPalette.Obsidian950,
    cardGradientStart = Color(0x2EFFFFFF),
    cardGradientMid = Color(0x5216234A),
    cardGradientEnd = Color(0x7A0A1128),
    topGloss = Color(0x28FFFFFF),
    elevatedSurface = Color(0x88101A38),
    glassBorder = Color(0x38FFFFFF),
    specularHighlight = Color(0x75FFFFFF),
    textPrimary = CourseHubPalette.DarkTextPrimary,
    textSecondary = CourseHubPalette.DarkTextSecondary,
    aura1 = CourseHubPalette.AuroraIndigo.copy(alpha = 0.44f),
    aura2 = CourseHubPalette.AuroraAqua.copy(alpha = 0.34f),
    aura3 = CourseHubPalette.AuroraViolet.copy(alpha = 0.36f),
    aura4 = CourseHubPalette.AuroraMint.copy(alpha = 0.20f),
    accentPrimary = CourseHubPalette.AuroraAqua,
    accentSecondary = CourseHubPalette.AuroraViolet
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
    aura4 = CourseHubPalette.AuroraMint.copy(alpha = 0.22f),
    accentPrimary = Color(0xFF0284C7),
    accentSecondary = Color(0xFF7C3AED)
)

private val SageFrostedGlassColors = GlassColors(
    isDark = true,
    baseBg = CourseHubPalette.SageBg,
    cardGradientStart = CourseHubPalette.SageCardFill,
    cardGradientMid = CourseHubPalette.SageCardFill,
    cardGradientEnd = CourseHubPalette.SageCardFill,
    topGloss = Color(0x0DEEF5F0),
    elevatedSurface = Color(0x26B7CEC2),
    glassBorder = CourseHubPalette.SageCardBorder,
    specularHighlight = Color(0x26EEF5F0),
    textPrimary = CourseHubPalette.SageText,
    textSecondary = CourseHubPalette.SageTextMuted,
    aura1 = Color(0x424F6C62),
    aura2 = Color(0x30294239),
    aura3 = Color(0x367D9A8E),
    aura4 = Color(0x24294239),
    accentPrimary = CourseHubPalette.SageSoft,
    accentSecondary = CourseHubPalette.SageAccent
)

private val EmeraldAuroraGlassColors = GlassColors(
    isDark = true,
    baseBg = CourseHubPalette.EmeraldDeepBase,
    cardGradientStart = Color(0xC2273331),
    cardGradientMid = Color(0xC4151E20),
    cardGradientEnd = Color(0xCC3E362B),
    topGloss = Color(0x2EFFC886),
    elevatedSurface = Color(0xCC162423),
    glassBorder = Color(0x52FFB26B),
    specularHighlight = Color(0x70FFC886),
    textPrimary = CourseHubPalette.EmeraldSoftWhite,
    textSecondary = CourseHubPalette.EmeraldSilverGrey,
    aura1 = CourseHubPalette.EmeraldTopLeft.copy(alpha = 0.85f),
    aura2 = CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.72f),
    aura3 = CourseHubPalette.EmeraldChampagneGlow.copy(alpha = 0.72f),
    aura4 = CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.68f),
    accentPrimary = CourseHubPalette.EmeraldMint,
    accentSecondary = CourseHubPalette.EmeraldChampagne
)

private val DarkLiquidFluidGlassColors = GlassColors(
    isDark = true,
    baseBg = CourseHubPalette.FluidBaseDark,
    cardGradientStart = Color(0x22FFFFFF),
    cardGradientMid = Color(0x16FFFFFF),
    cardGradientEnd = Color(0x4A1A1413),
    topGloss = Color(0x3DFFFFFF),
    elevatedSurface = Color(0x702B2220),
    glassBorder = Color(0x2EFFFFFF),
    specularHighlight = Color(0x52FFFFFF),
    textPrimary = CourseHubPalette.FluidWarmWhite,
    textSecondary = CourseHubPalette.FluidWarmMuted,
    aura1 = Color(0x8FCE865C),
    aura2 = Color(0x85B26C42),
    aura3 = Color(0x9E4A5A6E),
    aura4 = CourseHubPalette.FluidMistTeal.copy(alpha = 0.20f),
    accentPrimary = CourseHubPalette.FluidSunsetAccent,
    accentSecondary = CourseHubPalette.FluidMistTeal
)

private val WaterRippleDarkGlassColors = GlassColors(
    isDark = true,
    baseBg = CourseHubPalette.DeepWater950,
    cardGradientStart = Color(0x3BFFFFFF),
    cardGradientMid = Color(0x28172D4A),
    cardGradientEnd = Color(0x45081322),
    topGloss = Color(0x52FFFFFF),
    elevatedSurface = Color(0x4A12243B),
    glassBorder = Color(0x58E8F4FF),
    specularHighlight = Color(0xE0FFFFFF),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFBCCEE4),
    aura1 = CourseHubPalette.WaterElectricBlue.copy(alpha = 0.46f),
    aura2 = CourseHubPalette.WaterCyan.copy(alpha = 0.42f),
    aura3 = CourseHubPalette.WaterViolet.copy(alpha = 0.35f),
    aura4 = CourseHubPalette.AuroraMint.copy(alpha = 0.24f),
    accentPrimary = CourseHubPalette.WaterCyan,
    accentSecondary = CourseHubPalette.WaterViolet
)

val LocalGlassColors = compositionLocalOf { DarkGlassColors }
val LocalReducedMotion = compositionLocalOf { false }
val LocalHapticsEnabled = compositionLocalOf { true }
val LocalPrivacyBlur = compositionLocalOf { false }
val LocalAccentTint = compositionLocalOf { GlassAccentTint.AURORA_AQUA }
val LocalGlassUiStyle = compositionLocalOf { GlassUiStyle.SAGE_FROSTED }
val LocalWaterQualityPreset = compositionLocalOf { WaterQualityPreset.AUTO }
val LocalAppInForeground = compositionLocalOf { true }

@Composable
fun rememberSafeHaptic(): (HapticFeedbackType) -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(haptic, enabled) {
        { type ->
            if (enabled) {
                haptic.performHapticFeedback(type)
            }
        }
    }
}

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

private val SageFrostedColorScheme = darkColorScheme(
    primary = CourseHubPalette.SageSoft,
    onPrimary = CourseHubPalette.SageBg,
    secondary = CourseHubPalette.SageAccent,
    onSecondary = CourseHubPalette.SageBg,
    tertiary = CourseHubPalette.SageSecondary,
    background = CourseHubPalette.SageBg,
    onBackground = CourseHubPalette.SageText,
    surface = CourseHubPalette.SageSurface,
    onSurface = CourseHubPalette.SageText,
    surfaceVariant = Color(0xFF1F332B),
    onSurfaceVariant = CourseHubPalette.SageTextMuted,
    error = CourseHubPalette.SageDangerSoft,
    onError = Color(0xFF1A0B0D)
)

private val EmeraldAuroraColorScheme = darkColorScheme(
    primary = CourseHubPalette.EmeraldMint,
    onPrimary = CourseHubPalette.EmeraldDeepBase,
    secondary = CourseHubPalette.EmeraldChampagne,
    onSecondary = CourseHubPalette.EmeraldDeepBase,
    tertiary = CourseHubPalette.EmeraldCyanRing,
    background = CourseHubPalette.EmeraldDeepBase,
    onBackground = CourseHubPalette.EmeraldSoftWhite,
    surface = CourseHubPalette.EmeraldCardCenter,
    onSurface = CourseHubPalette.EmeraldSoftWhite,
    surfaceVariant = CourseHubPalette.EmeraldSubCardGreen,
    onSurfaceVariant = CourseHubPalette.EmeraldSilverGrey,
    error = Color(0xFFE07A82),
    onError = Color(0xFF1A0B0D)
)

private val DarkLiquidFluidColorScheme = darkColorScheme(
    primary = CourseHubPalette.FluidSunsetAccent,
    onPrimary = Color(0xFF1A1210),
    secondary = CourseHubPalette.FluidMistTeal,
    onSecondary = Color(0xFF121C1A),
    tertiary = CourseHubPalette.AuroraLime,
    background = CourseHubPalette.FluidBaseDark,
    onBackground = CourseHubPalette.FluidWarmWhite,
    surface = CourseHubPalette.FluidSurfaceDark,
    onSurface = CourseHubPalette.FluidWarmWhite,
    surfaceVariant = CourseHubPalette.FluidSurfaceVariant,
    onSurfaceVariant = CourseHubPalette.FluidWarmMuted,
    error = CourseHubPalette.AuroraCoral,
    onError = Color.White
)

private val WaterRippleColorScheme = darkColorScheme(
    primary = CourseHubPalette.WaterCyan,
    onPrimary = CourseHubPalette.DeepWater950,
    secondary = CourseHubPalette.WaterViolet,
    onSecondary = Color.White,
    tertiary = CourseHubPalette.AuroraLime,
    background = CourseHubPalette.DeepWater950,
    onBackground = Color(0xFFF8FAFC),
    surface = CourseHubPalette.DeepWater900,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = CourseHubPalette.DeepWater850,
    onSurfaceVariant = Color(0xFFA7B8CE),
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

@Composable
private fun rememberPlusJakartaTypography(): Typography {
    val context = LocalContext.current
    val family = remember(context) {
        runCatching {
            val existing = context.assets.list("fonts")?.toSet().orEmpty()
            val required = listOf(
                "PlusJakartaSans-Regular.ttf" to FontWeight.Normal,
                "PlusJakartaSans-Medium.ttf" to FontWeight.Medium,
                "PlusJakartaSans-SemiBold.ttf" to FontWeight.SemiBold,
                "PlusJakartaSans-Bold.ttf" to FontWeight.Bold,
                "PlusJakartaSans-ExtraBold.ttf" to FontWeight.ExtraBold
            )
            val loaded = required.mapNotNull { (name, weight) ->
                if (name in existing) Font(path = "fonts/$name", assetManager = context.assets, weight = weight)
                else null
            }
            if (loaded.isNotEmpty()) FontFamily(loaded) else FontFamily.SansSerif
        }.getOrDefault(FontFamily.SansSerif)
    }
    return remember(family) {
        Typography(
            headlineLarge = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.6).sp
            ),
            headlineMedium = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.4).sp
            ),
            titleLarge = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                letterSpacing = (-0.25).sp
            ),
            titleMedium = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp,
                lineHeight = 21.sp
            ),
            bodyLarge = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 22.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.Normal,
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            ),
            labelMedium = TextStyle(
                fontFamily = family,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        )
    }
}

private val CourseHubShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private fun applyAccentTint(
    base: GlassColors,
    tint: GlassAccentTint,
    style: GlassUiStyle
): GlassColors {
    // Keep Sage Frosted Glass & Emerald Aurora Glass calm and faithful (zero purple/blue neon injection)
    if (style == GlassUiStyle.SAGE_FROSTED || style == GlassUiStyle.EMERALD_AURORA) {
        return base
    }
    if (style == GlassUiStyle.DARK_LIQUID_FLUID) {
        return when (tint) {
            GlassAccentTint.AURORA_AQUA -> base
            GlassAccentTint.ROYAL_VIOLET -> base.copy(
                aura4 = CourseHubPalette.AuroraViolet.copy(alpha = 0.22f),
                accentPrimary = CourseHubPalette.AuroraViolet,
                accentSecondary = CourseHubPalette.FluidSunsetAccent
            )
            GlassAccentTint.EMERALD_MINT -> base.copy(
                aura4 = CourseHubPalette.FluidMistTeal.copy(alpha = 0.28f),
                accentPrimary = CourseHubPalette.FluidMistTeal,
                accentSecondary = CourseHubPalette.FluidSunsetAccent
            )
        }
    }
    if (style == GlassUiStyle.WATER_RIPPLE) {
        return when (tint) {
            GlassAccentTint.AURORA_AQUA -> base
            GlassAccentTint.ROYAL_VIOLET -> base.copy(
                aura1 = CourseHubPalette.AuroraViolet.copy(alpha = 0.34f),
                aura2 = CourseHubPalette.WaterElectricBlue.copy(alpha = 0.26f),
                aura3 = CourseHubPalette.WaterCyan.copy(alpha = 0.22f),
                accentPrimary = CourseHubPalette.AuroraViolet,
                accentSecondary = CourseHubPalette.WaterCyan
            )
            GlassAccentTint.EMERALD_MINT -> base.copy(
                aura1 = CourseHubPalette.AuroraMint.copy(alpha = 0.30f),
                aura2 = CourseHubPalette.WaterCyan.copy(alpha = 0.26f),
                aura3 = CourseHubPalette.AuroraLime.copy(alpha = 0.18f),
                accentPrimary = CourseHubPalette.AuroraMint,
                accentSecondary = CourseHubPalette.WaterCyan
            )
        }
    }
    val isDark = base.isDark
    return when (tint) {
        GlassAccentTint.AURORA_AQUA -> base
        GlassAccentTint.ROYAL_VIOLET -> base.copy(
            aura1 = CourseHubPalette.AuroraViolet.copy(alpha = if (isDark) 0.48f else 0.30f),
            aura2 = CourseHubPalette.AuroraIndigo.copy(alpha = if (isDark) 0.38f else 0.28f),
            aura3 = CourseHubPalette.AuroraCoral.copy(alpha = if (isDark) 0.28f else 0.20f),
            aura4 = CourseHubPalette.AuroraAqua.copy(alpha = if (isDark) 0.20f else 0.18f),
            accentPrimary = if (isDark) CourseHubPalette.AuroraViolet else Color(0xFF7C3AED),
            accentSecondary = if (isDark) CourseHubPalette.AuroraAqua else Color(0xFF2563EB)
        )
        GlassAccentTint.EMERALD_MINT -> base.copy(
            aura1 = CourseHubPalette.AuroraMint.copy(alpha = if (isDark) 0.42f else 0.30f),
            aura2 = CourseHubPalette.AuroraAqua.copy(alpha = if (isDark) 0.32f else 0.26f),
            aura3 = CourseHubPalette.AuroraLime.copy(alpha = if (isDark) 0.26f else 0.22f),
            aura4 = CourseHubPalette.AuroraIndigo.copy(alpha = if (isDark) 0.24f else 0.18f),
            accentPrimary = if (isDark) CourseHubPalette.AuroraMint else Color(0xFF059669),
            accentSecondary = if (isDark) CourseHubPalette.AuroraAqua else Color(0xFF0284C7)
        )
    }
}

@Composable
fun CourseHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    userReducedMotion: Boolean = false,
    hapticsEnabled: Boolean = true,
    privacyBlurEnabled: Boolean = false,
    accentTint: String = GlassAccentTint.AURORA_AQUA.wire,
    uiStyle: String = GlassUiStyle.SAGE_FROSTED.wire,
    waterQuality: String = WaterQualityPreset.AUTO.wire,
    isAppInForeground: Boolean = true,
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
    val effectiveReducedMotion = userReducedMotion || systemReducedMotion
    val resolvedTint = remember(accentTint) { GlassAccentTint.fromWire(accentTint) }
    val resolvedStyle = remember(uiStyle) { GlassUiStyle.fromWire(uiStyle) }
    val resolvedQualityPreset = remember(waterQuality) { WaterQualityPreset.fromWire(waterQuality) }

    val qualityManager = rememberPerformanceQualityManager(userPreset = resolvedQualityPreset)
    val waterEngine = remember(qualityManager) { WaterRippleEngine(qualityManager) }

    val basePalette = when (resolvedStyle) {
        GlassUiStyle.SAGE_FROSTED -> SageFrostedGlassColors
        GlassUiStyle.EMERALD_AURORA -> EmeraldAuroraGlassColors
        GlassUiStyle.DARK_LIQUID_FLUID -> DarkLiquidFluidGlassColors
        GlassUiStyle.WATER_RIPPLE -> WaterRippleDarkGlassColors
        GlassUiStyle.CLASSIC -> if (darkTheme) DarkGlassColors else LightGlassColors
    }
    val targetGlass = remember(basePalette, resolvedTint, resolvedStyle) {
        applyAccentTint(basePalette, resolvedTint, resolvedStyle)
    }
    val colorSpec = if (effectiveReducedMotion) snap<Color>() else tween<Color>(340)

    val animBaseBg by animateColorAsState(targetGlass.baseBg, colorSpec, label = "baseBg")
    val animCardStart by animateColorAsState(targetGlass.cardGradientStart, colorSpec, label = "cardS")
    val animCardMid by animateColorAsState(targetGlass.cardGradientMid, colorSpec, label = "cardM")
    val animCardEnd by animateColorAsState(targetGlass.cardGradientEnd, colorSpec, label = "cardE")
    val animElevated by animateColorAsState(targetGlass.elevatedSurface, colorSpec, label = "elev")
    val animBorder by animateColorAsState(targetGlass.glassBorder, colorSpec, label = "border")
    val animSpec by animateColorAsState(targetGlass.specularHighlight, colorSpec, label = "spec")
    val animTextPrimary by animateColorAsState(targetGlass.textPrimary, colorSpec, label = "textP")
    val animTextSecondary by animateColorAsState(targetGlass.textSecondary, colorSpec, label = "textS")
    val animAura1 by animateColorAsState(targetGlass.aura1, colorSpec, label = "aura1")
    val animAura2 by animateColorAsState(targetGlass.aura2, colorSpec, label = "aura2")
    val animAura3 by animateColorAsState(targetGlass.aura3, colorSpec, label = "aura3")
    val animAura4 by animateColorAsState(targetGlass.aura4, colorSpec, label = "aura4")
    val animAccentPrimary by animateColorAsState(targetGlass.accentPrimary, colorSpec, label = "accentP")
    val animAccentSecondary by animateColorAsState(targetGlass.accentSecondary, colorSpec, label = "accentS")

    val glassColors = targetGlass.copy(
        baseBg = animBaseBg,
        cardGradientStart = animCardStart,
        cardGradientMid = animCardMid,
        cardGradientEnd = animCardEnd,
        elevatedSurface = animElevated,
        glassBorder = animBorder,
        specularHighlight = animSpec,
        textPrimary = animTextPrimary,
        textSecondary = animTextSecondary,
        aura1 = animAura1,
        aura2 = animAura2,
        aura3 = animAura3,
        aura4 = animAura4,
        accentPrimary = animAccentPrimary,
        accentSecondary = animAccentSecondary
    )

    val dynamicColorScheme = when {
        resolvedStyle == GlassUiStyle.SAGE_FROSTED ->
            SageFrostedColorScheme.copy(primary = animAccentPrimary, secondary = animAccentSecondary)
        resolvedStyle == GlassUiStyle.EMERALD_AURORA ->
            EmeraldAuroraColorScheme.copy(primary = animAccentPrimary, secondary = animAccentSecondary)
        resolvedStyle == GlassUiStyle.DARK_LIQUID_FLUID ->
            DarkLiquidFluidColorScheme.copy(primary = animAccentPrimary, secondary = animAccentSecondary)
        resolvedStyle == GlassUiStyle.WATER_RIPPLE ->
            WaterRippleColorScheme.copy(primary = animAccentPrimary, secondary = animAccentSecondary)
        darkTheme ->
            DarkColorScheme.copy(primary = animAccentPrimary, secondary = animAccentSecondary)
        else ->
            LightColorScheme.copy(primary = animAccentPrimary, secondary = animAccentSecondary)
    }

    CompositionLocalProvider(
        LocalGlassColors provides glassColors,
        LocalReducedMotion provides effectiveReducedMotion,
        LocalHapticsEnabled provides hapticsEnabled,
        LocalPrivacyBlur provides privacyBlurEnabled,
        LocalAccentTint provides resolvedTint,
        LocalGlassUiStyle provides resolvedStyle,
        LocalWaterQualityPreset provides resolvedQualityPreset,
        LocalAppInForeground provides isAppInForeground,
        LocalWaterRippleEngine provides if (resolvedStyle == GlassUiStyle.WATER_RIPPLE) waterEngine else null
    ) {
        val dynamicTypography = rememberPlusJakartaTypography()
        MaterialTheme(
            colorScheme = dynamicColorScheme,
            typography = dynamicTypography,
            shapes = CourseHubShapes,
            content = content
        )
    }
}
