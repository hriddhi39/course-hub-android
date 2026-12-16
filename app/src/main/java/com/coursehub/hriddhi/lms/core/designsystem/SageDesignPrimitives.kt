package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun computeUserInitials(nameOrEmail: String?): String {
    val clean = nameOrEmail?.trim().orEmpty()
    if (clean.isBlank()) return "CH"
    val parts = clean.split(Regex("""\s+""")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        clean.length >= 2 -> clean.take(2).uppercase()
        else -> clean.uppercase()
    }
}

@Composable
fun SageInitialsAvatar(
    initials: String,
    size: Dp = 50.dp,
    cornerRadius: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    val bg = if (glass.isDark) CourseHubPalette.SageText else CourseHubPalette.SageSurface
    val fg = if (glass.isDark) CourseHubPalette.SageBg else CourseHubPalette.SageText
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
    ) {
        Text(
            text = computeUserInitials(initials),
            fontSize = (size.value * 0.34f).sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun SageRoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 21.dp,
    badgeCount: Int = 0
) {
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
            .border(1.dp, glass.glassBorder, CircleShape)
            .clickable {
                triggerHaptic(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = glass.textPrimary,
            modifier = Modifier.size(iconSize)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 9.dp, end = 9.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(CourseHubPalette.SageSoft)
            )
        }
    }
}

@Composable
fun SageSubScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val glass = LocalGlassColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        SageRoundIconButton(
            icon = LucideIcons.ChevronLeft,
            contentDescription = "Back",
            onClick = onBack,
            size = 44.dp,
            iconSize = 20.dp
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke(this)
    }
}

@Composable
fun SageSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    Text(
        text = text.uppercase(),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.0.sp,
        color = glass.textSecondary,
        modifier = modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
    )
}

@Composable
fun SageGroupedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalGlassColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface)
            .border(1.dp, glass.glassBorder, RoundedCornerShape(cornerRadius)),
        content = content
    )
}

@Composable
fun SageGroupDivider() {
    val glass = LocalGlassColors.current
    HorizontalDivider(
        color = glass.glassBorder.copy(alpha = 0.65f),
        thickness = 0.8.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
fun SageSettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingText: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val glass = LocalGlassColors.current
    val triggerHaptic = rememberSafeHaptic()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (glass.isDark) Color(0x1FEEF5F0) else glass.glassBorder.copy(alpha = 0.35f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = glass.textPrimary.copy(alpha = 0.90f),
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = glass.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.5.sp,
                    color = glass.textSecondary,
                    lineHeight = 17.sp
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.5.sp,
                color = glass.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(10.dp))
            trailingContent()
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = LucideIcons.ChevronRight,
                contentDescription = null,
                tint = glass.textSecondary.copy(alpha = 0.78f),
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun SageLabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = label,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = glass.textSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = glass.textSecondary.copy(alpha = 0.65f)) },
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = glass.textPrimary,
                unfocusedTextColor = glass.textPrimary,
                cursorColor = glass.accentPrimary,
                focusedContainerColor = if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface,
                unfocusedContainerColor = if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface.copy(alpha = 0.7f),
                focusedBorderColor = glass.accentPrimary.copy(alpha = 0.7f),
                unfocusedBorderColor = glass.glassBorder
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

fun formatCompactStudyTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    if (safe == 0) return "0m"
    val mins = (safe / 60).coerceAtLeast(1)
    val hrs = mins / 60
    val rem = mins % 60
    return when {
        hrs <= 0 -> "${mins}m"
        rem == 0 -> "${hrs}h"
        else -> "${hrs}h ${rem}m"
    }
}
