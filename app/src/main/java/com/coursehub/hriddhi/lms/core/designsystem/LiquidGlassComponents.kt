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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * GPU-friendly Ambient Liquid Indigo-Aurora Background matching the Course Hub Web identity.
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
            animation = tween(durationMillis = 15000, easing = FastOutSlowInEasing),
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

            val topCenter = Offset(
                x = w * (0.16f + 0.12f * t),
                y = h * (0.10f + 0.08f * (1f - t))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.aura1, glass.aura2, Color.Transparent),
                    center = topCenter,
                    radius = w * 0.92f
                ),
                center = topCenter,
                radius = w * 0.92f
            )

            val bottomCenter = Offset(
                x = w * (0.85f - 0.14f * t),
                y = h * (0.82f - 0.10f * t)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.aura3, glass.aura4, Color.Transparent),
                    center = bottomCenter,
                    radius = w * 0.92f
                ),
                center = bottomCenter,
                radius = w * 0.92f
            )
        }
        content()
    }
}

/**
 * Bespoke Liquid Glass Card with subtle touch-follow radial RGB/specular sheen,
 * crisp 1dp top-to-bottom specular border, and smooth spring press feedback.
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
    var touchSpot by remember { mutableStateOf<Offset?>(null) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && !reducedMotion) 0.98f else 1f,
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
                glass.glassBorder.copy(alpha = glass.glassBorder.alpha * 0.45f)
            )
        )
    }

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(cardBrush, shape)
            .drawWithContent {
                drawContent()
                val spot = touchSpot
                if (spot != null && !reducedMotion) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CourseHubPalette.AuroraAqua.copy(alpha = 0.22f),
                                CourseHubPalette.AuroraViolet.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = spot,
                            radius = size.maxDimension * 0.55f
                        ),
                        center = spot,
                        radius = size.maxDimension * 0.55f
                    )
                }
            }
            .border(1.dp, borderBrush, shape)
            .pointerInput(reducedMotion) {
                if (reducedMotion) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchSpot = down.position
                    waitForUpOrCancellation()
                    touchSpot = null
                }
            }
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
 * Refined 4-color Prismatic Spinning Avatar Ring matching the website header.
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
            animation = tween(durationMillis = 6000, easing = LinearEasing)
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

/**
 * Signature Luminous Pearl-White Primary CTA matching the Course Hub Web Login & Dashboard buttons.
 */
@Composable
fun PearlPrimaryButton(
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
        targetValue = if (pressed && enabled && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pearlScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .scale(scale)
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFEAF2FF),
                        Color(0xFFF6F1FF)
                    )
                ),
                alpha = if (enabled) 1f else 0.45f
            )
            .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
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
                color = CourseHubPalette.PearlInk,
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
                        tint = CourseHubPalette.PearlInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = CourseHubPalette.PearlInk,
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
 * Refined Aurora Pill Button for secondary/accent actions (like + Grant Manual Enrollment).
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
                CourseHubPalette.AuroraIndigo,
                CourseHubPalette.AuroraViolet
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .scale(scale)
            .height(50.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                brush = gradient,
                alpha = if (enabled) 1f else 0.45f
            )
            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(999.dp))
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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

/**
 * High-contrast Liquid Glass TextField with IME KeyboardOptions & Actions support.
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
    leadingIcon: ImageVector? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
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
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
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

/**
 * Clean Glass Dropdown Selector (eliminates manual UUID typing in Admin forms).
 */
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
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(glass.elevatedSurface.copy(alpha = 0.8f))
                .border(1.dp, glass.glassBorder, RoundedCornerShape(18.dp))
                .clickable { expanded = true }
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
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = CourseHubPalette.AuroraAqua)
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
    color: Color = CourseHubPalette.AuroraAqua,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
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
fun DynamicGlassToast(
    message: String?,
    isError: Boolean = false,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val accent = if (isError) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraLime
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(LocalGlassColors.current.baseBg.copy(alpha = 0.94f))
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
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
                .border(1.dp, glass.specularHighlight.copy(alpha = 0.45f), RoundedCornerShape(30.dp))
                .padding(horizontal = 6.dp, vertical = 7.dp)
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.route
                val pillBg by animateColorAsState(
                    targetValue = if (selected) CourseHubPalette.AuroraIndigo.copy(alpha = 0.36f) else Color.Transparent,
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
                        .then(
                            if (selected) Modifier.border(
                                1.dp,
                                CourseHubPalette.AuroraAqua.copy(alpha = 0.45f),
                                RoundedCornerShape(22.dp)
                            ) else Modifier
                        )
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
