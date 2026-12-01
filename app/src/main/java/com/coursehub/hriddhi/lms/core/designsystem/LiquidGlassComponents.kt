package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * GPU-friendly Ambient Multi-Color Liquid Aura Canvas inspired by Course Hub Web globals.css.
 * Automatically stops motion when Reduced Motion accessibility setting is enabled.
 */
@Composable
fun LiquidAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "liquidAura")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraDrift"
    )
    val t = if (reducedMotion) 0.35f else drift

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.baseBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top-left Aurora Lime -> Aqua orb
            val topCenter = Offset(
                x = w * (0.12f + 0.10f * t),
                y = h * (0.08f + 0.06f * (1f - t))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.aura1, glass.aura2, Color.Transparent),
                    center = topCenter,
                    radius = w * 0.82f
                ),
                center = topCenter,
                radius = w * 0.82f
            )

            // Bottom-right Orchid Violet -> Warm Amber orb
            val bottomCenter = Offset(
                x = w * (0.88f - 0.12f * t),
                y = h * (0.88f - 0.08f * t)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.aura3, glass.aura4, Color.Transparent),
                    center = bottomCenter,
                    radius = w * 0.88f
                ),
                center = bottomCenter,
                radius = w * 0.88f
            )
        }
        content()
    }
}

/**
 * Signature Liquid Water-Glass Card with layered translucency, crisp top specular highlight,
 * and smooth spring press feedback.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && !reducedMotion) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "glassCardScale"
    )

    val cardBrush = remember(glass) {
        Brush.linearGradient(
            colors = listOf(
                glass.cardGradientStart,
                glass.cardGradientMid,
                glass.cardGradientEnd
            )
        )
    }
    val borderBrush = remember(glass) {
        Brush.verticalGradient(
            colors = listOf(
                glass.specularHighlight,
                glass.glassBorder,
                glass.glassBorder.copy(alpha = glass.glassBorder.alpha * 0.5f)
            )
        )
    }

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(cardBrush, shape)
            .border(1.dp, borderBrush, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Signature Google-style 4-color Prismatic Spinning Avatar Ring.
 */
@Composable
fun PrismaticAvatarRing(
    initials: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val reducedMotion = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "prismRing")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = LinearEasing)
        ),
        label = "prismAngle"
    )

    val sweepColors = remember {
        listOf(
            CourseHubPalette.AuroraLime,
            CourseHubPalette.AuroraAqua,
            CourseHubPalette.AuroraViolet,
            CourseHubPalette.AuroraAmber,
            CourseHubPalette.AuroraMint,
            CourseHubPalette.AuroraLime
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .drawBehind {
                rotate(if (reducedMotion) 25f else angle) {
                    drawCircle(brush = Brush.sweepGradient(sweepColors))
                }
            }
            .padding(2.5.dp)
            .clip(CircleShape)
            .background(glass.baseBg)
    ) {
        Text(
            text = initials.take(2).uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
        )
    }
}

/**
 * Prismatic Aura Pill Primary CTA Button with haptic feedback and press spring.
 */
@Composable
fun PrismaticPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pillScale"
    )

    val gradient = remember {
        Brush.horizontalGradient(
            listOf(
                CourseHubPalette.AuroraAqua,
                CourseHubPalette.AuroraViolet,
                CourseHubPalette.AuroraAmber
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .scale(scale)
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                brush = gradient,
                alpha = if (enabled) 1f else 0.45f
            )
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 24.dp)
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
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * High-contrast Liquid Glass TextField with built-in password visibility toggle.
 * Guarantees legible contrast on both Dark Glass and Light Glass themes.
 */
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
    leadingIcon: ImageVector? = null
) {
    val glass = LocalGlassColors.current
    var passwordVisible by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = glass.textSecondary) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder, color = glass.textSecondary.copy(alpha = 0.65f)) }
        } else null,
        singleLine = singleLine,
        maxLines = maxLines,
        leadingIcon = leadingIcon?.let {
            { Icon(it, contentDescription = null, tint = CourseHubPalette.AuroraAqua) }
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
            cursorColor = CourseHubPalette.AuroraAqua,
            focusedContainerColor = glass.elevatedSurface,
            unfocusedContainerColor = glass.elevatedSurface.copy(alpha = 0.72f),
            focusedBorderColor = CourseHubPalette.AuroraAqua,
            unfocusedBorderColor = glass.glassBorder
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun GlassBadge(
    text: String,
    color: Color = CourseHubPalette.AuroraAqua,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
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
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing)
        ),
        label = "shimmerShift"
    )
    val base = if (glass.isDark) Color.White.copy(alpha = 0.06f) else Color(0x180F172A)
    val highlight = if (glass.isDark) Color.White.copy(alpha = 0.14f) else Color(0x30FFFFFF)
    val brush = if (reducedMotion) {
        Brush.linearGradient(listOf(base, base))
    } else {
        Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(shift, 0f),
            end = Offset(shift + 320f, 180f)
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
            .border(1.dp, glass.glassBorder, RoundedCornerShape(cornerRadius))
    )
}

@Composable
fun OfflineStatusBanner(isOffline: Boolean, pendingSyncCount: Int) {
    AnimatedVisibility(
        visible = isOffline || pendingSyncCount > 0,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isOffline) CourseHubPalette.AuroraAmber.copy(alpha = 0.2f)
                    else CourseHubPalette.AuroraAqua.copy(alpha = 0.18f)
                )
                .border(
                    1.dp,
                    if (isOffline) CourseHubPalette.AuroraAmber.copy(alpha = 0.45f)
                    else CourseHubPalette.AuroraAqua.copy(alpha = 0.45f),
                    RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = if (isOffline) CourseHubPalette.AuroraAmber else CourseHubPalette.AuroraAqua,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    isOffline && pendingSyncCount > 0 -> "Offline mode • Showing cached data ($pendingSyncCount pending sync)"
                    isOffline -> "Offline mode • Showing cached courses & downloaded documents"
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

/**
 * Floating Liquid Glass Pill Bottom Navigation with smooth color & sliding pill feedback.
 */
@Composable
fun GlassFloatingNavBar(
    items: List<GlassNavItem>,
    currentRoute: String?,
    onSelect: (GlassNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(glass.elevatedSurface)
                .border(1.dp, glass.glassBorder, RoundedCornerShape(30.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.route
                val pillBg by animateColorAsState(
                    targetValue = if (selected) CourseHubPalette.AuroraAqua.copy(alpha = 0.22f) else Color.Transparent,
                    label = "navPillBg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) CourseHubPalette.AuroraAqua else glass.textSecondary,
                    label = "navTint"
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(pillBg)
                        .clickable {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(item)
                            }
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                            if (item.badgeCount > 0) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(CourseHubPalette.AuroraCoral)
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 9) "9+" else "${item.badgeCount}",
                                        color = Color.White,
                                        fontSize = 9.sp,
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
