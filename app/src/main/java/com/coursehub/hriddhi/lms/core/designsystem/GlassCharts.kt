package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Circular Progress Ring matching the Student Dashboard screenshot.
 */
@Composable
fun CircularProgressRing(
    percent: Int,
    size: Dp = 104.dp,
    strokeWidth: Dp = 11.dp,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val animatedSweep by animateFloatAsState(
        targetValue = (percent.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "ringSweep"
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
                    listOf(
                        CourseHubPalette.AuroraAqua,
                        CourseHubPalette.AuroraLime,
                        CourseHubPalette.AuroraViolet,
                        CourseHubPalette.AuroraAqua
                    )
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
                text = "$percent%",
                style = MaterialTheme.typography.titleLarge,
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

/**
 * 7-Day Activity Capsule Bar Chart matching the Student Dashboard screenshot.
 */
@Composable
fun WeeklyActivityBarChart(
    values: List<Float>,
    highlightIndex: Int = 4,
    modifier: Modifier = Modifier
) {
    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val glass = LocalGlassColors.current
    val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
    ) {
        days.forEachIndexed { idx, day ->
            val v = values.getOrElse(idx) { 0.2f }
            val fraction = (v / maxVal).coerceIn(0.18f, 1f)
            val isHighlight = idx == highlightIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .height((68f * fraction).dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isHighlight) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFFFFFFFF),
                                        CourseHubPalette.AuroraAqua,
                                        CourseHubPalette.AuroraIndigo
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        CourseHubPalette.AuroraIndigo.copy(alpha = 0.65f),
                                        CourseHubPalette.AuroraIndigo.copy(alpha = 0.25f)
                                    )
                                )
                            }
                        )
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = day,
                    fontSize = 10.sp,
                    color = if (isHighlight) glass.textPrimary else glass.textSecondary,
                    fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

/**
 * Enrollment Growth Trajectory Area-Line Chart matching the Admin Analytics Overview screenshot.
 */
@Composable
fun EnrollmentGrowthLineChart(
    points: List<Float>,
    labels: List<String> = listOf("Wk 1", "Wk 2", "Wk 3", "Wk 4", "Now"),
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val safePoints = if (points.size >= 2) points else listOf(0f, 1f, 1f, 2f, 3f)
    val maxVal = (safePoints.maxOrNull() ?: 1f).coerceAtLeast(1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val stepX = w / (safePoints.size - 1).coerceAtLeast(1)

            val coords = safePoints.mapIndexed { i, v ->
                val x = i * stepX
                val y = h - ((v / maxVal) * (h * 0.85f)) - (h * 0.08f)
                Offset(x, y)
            }

            val fillPath = Path().apply {
                moveTo(coords.first().x, h)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        CourseHubPalette.AuroraViolet.copy(alpha = 0.45f),
                        CourseHubPalette.AuroraIndigo.copy(alpha = 0.16f),
                        Color.Transparent
                    )
                )
            )

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    lineTo(coords[i].x, coords[i].y)
                }
            }
            drawPath(
                path = linePath,
                color = Color.White,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            coords.forEach { pt ->
                drawCircle(color = CourseHubPalette.AuroraAqua, radius = 5.dp.toPx(), center = pt)
                drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = pt)
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
        ) {
            labels.forEach { lbl ->
                Text(lbl, fontSize = 10.sp, color = glass.textSecondary)
            }
        }
    }
}
