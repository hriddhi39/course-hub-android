package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coursehub.hriddhi.lms.core.preferences.GlassUiStyle
import kotlin.math.abs

@Composable
fun CircularProgressRing(
    percent: Int,
    size: Dp = 104.dp,
    strokeWidth: Dp = 11.dp,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val isEmeraldAurora = LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val privacyBlur = LocalPrivacyBlur.current
    val clamped = percent.coerceIn(0, 100)

    val animatedSweep by animateFloatAsState(
        targetValue = (clamped / 100f) * 360f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "ringSweep"
    )
    val animatedPercent by animateIntAsState(
        targetValue = clamped,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "ringPercent"
    )

    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = glass.glassBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    if (isEmeraldAurora) {
                        listOf(
                            CourseHubPalette.EmeraldChampagne,
                            CourseHubPalette.EmeraldMint,
                            CourseHubPalette.EmeraldCyanRing,
                            CourseHubPalette.EmeraldChampagne
                        )
                    } else {
                        listOf(
                            glass.accentPrimary,
                            CourseHubPalette.AuroraLime,
                            glass.accentSecondary,
                            glass.accentPrimary
                        )
                    }
                ),
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (privacyBlur) "••%" else "$animatedPercent%",
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = glass.textPrimary
            )
            Text(
                text = "Overall",
                fontSize = 10.sp,
                color = glass.textSecondary
            )
        }
    }
}

@Composable
fun WeeklyActivityBarChart(
    values: List<Float>,
    highlightIndex: Int = 6,
    dayLabels: List<String> = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
    dayDetails: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val isEmeraldAurora = LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA
    val reducedMotion = LocalReducedMotion.current
    val privacyBlur = LocalPrivacyBlur.current
    val triggerHaptic = rememberSafeHaptic()

    val safeLabels = if (dayLabels.size == 7) dayLabels else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val safeHighlight = highlightIndex.coerceIn(0, safeLabels.lastIndex)
    var selectedIdx by remember(safeHighlight) { mutableIntStateOf(safeHighlight) }
    val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)

    val selectedLabel = safeLabels.getOrElse(selectedIdx) { "Day" }
    val selectedValue = values.getOrElse(selectedIdx) { 0f }
    val tooltipText = when {
        privacyBlur -> "$selectedLabel • Hidden (Privacy Blur)"
        dayDetails.getOrNull(selectedIdx) != null -> dayDetails[selectedIdx]
        selectedValue <= 0f -> "$selectedLabel • No recorded activity"
        else -> "$selectedLabel • ${selectedValue.toInt()} activity pts"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE) {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                glass.elevatedSurface.copy(alpha = 0.42f)
                            )
                        )
                    } else {
                        val c = glass.elevatedSurface.copy(alpha = 0.55f)
                        Brush.verticalGradient(listOf(c, c))
                    }
                )
                .border(
                    1.dp,
                    if (LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.56f),
                                glass.accentPrimary.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.22f)
                            )
                        )
                    } else {
                        Brush.linearGradient(listOf(glass.glassBorder, glass.glassBorder))
                    },
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = tooltipText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = glass.accentPrimary
            )
            Text(
                text = "Tap bars",
                fontSize = 10.sp,
                color = glass.textSecondary
            )
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
        ) {
            safeLabels.forEachIndexed { idx, day ->
                val v = values.getOrElse(idx) { 0f }
                val targetFraction = if (v <= 0f) 0.14f else (v / maxVal).coerceIn(0.20f, 1f)
                val animatedFraction by animateFloatAsState(
                    targetValue = targetFraction,
                    animationSpec = if (reducedMotion) snap() else tween(durationMillis = 520, easing = FastOutSlowInEasing),
                    label = "barFrac_$idx"
                )
                val isSelected = idx == selectedIdx
                val isToday = idx == safeHighlight

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                        .padding(vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 20.dp else 16.dp)
                            .height((72f * animatedFraction).dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (isEmeraldAurora) {
                                    when {
                                        isSelected -> Brush.verticalGradient(
                                            listOf(
                                                CourseHubPalette.EmeraldChampagne,
                                                CourseHubPalette.EmeraldMint,
                                                CourseHubPalette.EmeraldTopLeft
                                            )
                                        )
                                        isToday -> Brush.verticalGradient(
                                            listOf(
                                                CourseHubPalette.EmeraldActiveGold.copy(alpha = 0.88f),
                                                CourseHubPalette.EmeraldAmberBronze.copy(alpha = 0.45f)
                                            )
                                        )
                                        else -> Brush.verticalGradient(
                                            listOf(
                                                CourseHubPalette.EmeraldMidTeal.copy(alpha = 0.75f),
                                                CourseHubPalette.EmeraldSubCardGreen.copy(alpha = 0.40f)
                                            )
                                        )
                                    }
                                } else if (isSelected) {
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFFFFFFFF),
                                            glass.accentPrimary,
                                            CourseHubPalette.AuroraIndigo
                                        )
                                    )
                                } else if (isToday) {
                                    Brush.verticalGradient(
                                        listOf(
                                            glass.accentPrimary.copy(alpha = 0.78f),
                                            glass.accentSecondary.copy(alpha = 0.35f)
                                        )
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        listOf(
                                            CourseHubPalette.AuroraIndigo.copy(alpha = 0.62f),
                                            CourseHubPalette.AuroraIndigo.copy(alpha = 0.22f)
                                        )
                                    )
                                }
                            )
                            .then(
                                if (isSelected) Modifier.border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.7f),
                                    RoundedCornerShape(999.dp)
                                ) else Modifier
                            )
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = day,
                        fontSize = 10.sp,
                        color = if (isSelected) glass.accentPrimary else glass.textSecondary,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
fun EnrollmentGrowthLineChart(
    points: List<Float>,
    labels: List<String> = listOf("Wk 1", "Wk 2", "Wk 3", "Wk 4", "Now"),
    valueSuffix: String = "active seats",
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val isEmeraldAurora = LocalGlassUiStyle.current == GlassUiStyle.EMERALD_AURORA
    val privacyBlur = LocalPrivacyBlur.current
    val triggerHaptic = rememberSafeHaptic()

    val safePoints = if (points.size >= 2) points else listOf(0f, 0f, 0f, 0f, 0f)
    val safeLabels = if (labels.size == safePoints.size) labels else safePoints.indices.map { "P${it + 1}" }
    val maxVal = (safePoints.maxOrNull() ?: 1f).coerceAtLeast(1f)
    var selectedIdx by remember(safePoints.size) { mutableIntStateOf(safePoints.lastIndex) }
    val clampedIdx = selectedIdx.coerceIn(0, safePoints.lastIndex)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE) {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                glass.elevatedSurface.copy(alpha = 0.42f)
                            )
                        )
                    } else {
                        val c = glass.elevatedSurface.copy(alpha = 0.55f)
                        Brush.verticalGradient(listOf(c, c))
                    }
                )
                .border(
                    1.dp,
                    if (LocalGlassUiStyle.current == GlassUiStyle.WATER_RIPPLE) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.56f),
                                glass.accentPrimary.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.22f)
                            )
                        )
                    } else {
                        Brush.linearGradient(listOf(glass.glassBorder, glass.glassBorder))
                    },
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            val countVal = safePoints[clampedIdx].toInt()
            Text(
                text = if (privacyBlur) {
                    "${safeLabels[clampedIdx]} • Hidden"
                } else {
                    "${safeLabels[clampedIdx]} • $countVal $valueSuffix"
                },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = glass.accentPrimary
            )
            Text(
                text = "Tap points",
                fontSize = 10.sp,
                color = glass.textSecondary
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .pointerInput(safePoints) {
                    detectTapGestures { offset ->
                        val stepX = size.width.toFloat() / (safePoints.size - 1).coerceAtLeast(1)
                        var nearest = 0
                        var bestDist = Float.MAX_VALUE
                        for (i in safePoints.indices) {
                            val d = abs(offset.x - i * stepX)
                            if (d < bestDist) {
                                bestDist = d
                                nearest = i
                            }
                        }
                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                        selectedIdx = nearest
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val stepX = w / (safePoints.size - 1).coerceAtLeast(1)

            val coords = safePoints.mapIndexed { i, v ->
                val x = i * stepX
                val y = h - ((v / maxVal) * (h * 0.80f)) - (h * 0.10f)
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, h)
                lineTo(coords.first().x, h)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glass.accentSecondary.copy(alpha = 0.44f),
                        glass.accentPrimary.copy(alpha = 0.16f),
                        Color.Transparent
                    )
                )
            )

            drawPath(
                path = linePath,
                brush = if (isEmeraldAurora) {
                    Brush.horizontalGradient(
                        listOf(CourseHubPalette.EmeraldMint, CourseHubPalette.EmeraldChampagne)
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.White, Color.White))
                },
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            coords.forEachIndexed { idx, pt ->
                val isSelected = idx == clampedIdx
                if (isSelected) {
                    drawCircle(
                        color = glass.accentPrimary.copy(alpha = 0.28f),
                        radius = 12.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = glass.accentPrimary,
                        radius = 6.5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(color = Color.White, radius = 3.dp.toPx(), center = pt)
                } else {
                    drawCircle(color = glass.accentPrimary, radius = 4.5.dp.toPx(), center = pt)
                    drawCircle(color = Color.White, radius = 2.dp.toPx(), center = pt)
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            safeLabels.forEachIndexed { idx, lbl ->
                val isSelected = idx == clampedIdx
                Text(
                    text = lbl,
                    fontSize = 10.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) glass.accentPrimary else glass.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}
