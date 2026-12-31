package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle

@Composable
internal fun CompactProgressRing(
    mode: PomodoroMode,
    progress: Float,
    activeAccent: Color,
    haloAlpha: Float,
    completionWaveProgress: Float,
    ringSize: Dp,
    strokeWidth: Dp
) {
    val deskColors = CozyDeskTheme.colors
    val modeIcon = when (mode) {
        PomodoroMode.FOCUS -> Icons.AutoMirrored.Rounded.MenuBook
        PomodoroMode.SHORT_BREAK -> Icons.Rounded.Coffee
        PomodoroMode.LONG_BREAK -> Icons.Rounded.Spa
        PomodoroMode.STOPWATCH -> Icons.Rounded.Timer
    }

    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        val trackColor = deskColors.trackInactive

        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // 运行态柔和呼吸微光
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = haloAlpha),
                        activeAccent.copy(alpha = haloAlpha * 0.25f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.62f
                )
            )

            // 阶段完成柔和扩散光波
            if (completionWaveProgress > 0.005f && completionWaveProgress < 0.995f) {
                val baseRadius = size.minDimension * 0.40f
                val waveRadius = baseRadius + size.minDimension * 0.48f * completionWaveProgress
                val waveAlpha = (1f - completionWaveProgress) * 0.50f
                drawCircle(
                    color = activeAccent.copy(alpha = waveAlpha),
                    radius = waveRadius,
                    center = center,
                    style = Stroke(width = 2.8.dp.toPx() * (1f - completionWaveProgress * 0.5f))
                )
            }

            // 底层轨道圆环
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // 激活进度弧
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(
                    color = activeAccent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Icon(
            imageVector = modeIcon,
            contentDescription = mode.phaseTitle,
            tint = activeAccent,
            modifier = Modifier.size(ringSize * 0.42f)
        )
    }
}

@Composable
internal fun PomodoroRoundDots(
    completedInCycle: Int,
    mode: PomodoroMode,
    activeAccent: Color
) {
    val deskColors = CozyDeskTheme.colors
    val filledCount = (completedInCycle.coerceAtLeast(0)) % 4

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
    ) {
        repeat(4) { idx ->
            val isCompleted = idx < filledCount
            val isCurrent = idx == filledCount && mode == PomodoroMode.FOCUS
            Box(
                modifier = Modifier
                    .size(width = if (isCurrent) 9.dp else 6.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isCompleted -> activeAccent
                            isCurrent -> activeAccent.copy(alpha = 0.28f)
                            else -> deskColors.trackInactive
                        }
                    )
                    .then(
                        if (isCurrent) {
                            Modifier.border(1.dp, activeAccent.copy(alpha = 0.72f), CircleShape)
                        } else {
                            Modifier
                        }
                    )
            )
        }
    }
}

@Composable
internal fun ClickableTimerDisplay(
    formattedTime: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    clickable: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = clickable, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = formattedTime,
            style = PomodoroTimerTextStyle.copy(
                fontSize = fontSize,
                lineHeight = lineHeight
            ),
            color = deskColors.textPrimary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun TaskBindingPill(
    title: String?,
    activeAccent: Color,
    maxTextWidth: Dp,
    slim: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (title != null) {
            activeAccent.copy(alpha = 0.14f)
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            1.dp,
            if (title != null) {
                activeAccent.copy(alpha = 0.42f)
            } else {
                deskColors.cardBorder.copy(alpha = 0.8f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (slim) 8.dp else 10.dp,
                vertical = if (slim) 4.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.TaskAlt,
                contentDescription = null,
                tint = if (title != null) activeAccent else deskColors.textSecondary,
                modifier = Modifier.size(if (slim) 13.dp else 14.dp)
            )
            Text(
                text = title ?: "自由专注",
                style = MaterialTheme.typography.labelMedium,
                color = if (title != null) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = maxTextWidth)
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "切换绑定任务",
                tint = deskColors.textSecondary,
                modifier = Modifier.size(if (slim) 13.dp else 14.dp)
            )
        }
    }
}

@Composable
internal fun BannerActionControls(
    mode: PomodoroMode,
    isRunning: Boolean,
    canRecordStopwatch: Boolean,
    primaryButtonLabel: String,
    activeAccent: Color,
    buttonHeight: Dp,
    iconButtonSize: Dp,
    spacing: Dp,
    horizontalPadding: Dp,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onEnterPureFullscreen: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        Button(
            onClick = onToggleStartPause,
            modifier = Modifier.height(buttonHeight),
            shape = RoundedCornerShape(buttonHeight / 2f),
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = activeAccent,
                contentColor = deskColors.onPrimaryAccent
            )
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = primaryButtonLabel,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = primaryButtonLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false
            )
        }

        DeskIconActionCircle(
            icon = Icons.Rounded.Refresh,
            contentDescription = "重置",
            size = iconButtonSize,
            onClick = onReset
        )

        if (mode == PomodoroMode.STOPWATCH) {
            DeskActionPill(
                icon = Icons.Rounded.Check,
                label = "记录",
                height = iconButtonSize,
                enabled = canRecordStopwatch,
                highlighted = canRecordStopwatch,
                highlightColor = deskColors.secondaryAccent,
                onClick = onFinishStopwatchAndRecord
            )
        } else {
            DeskIconActionCircle(
                icon = Icons.Rounded.SkipNext,
                contentDescription = "跳过",
                size = iconButtonSize,
                onClick = onSkipPhase
            )
        }

        DeskIconActionCircle(
            icon = Icons.Rounded.Fullscreen,
            contentDescription = "纯净全屏",
            size = iconButtonSize,
            onClick = onEnterPureFullscreen
        )
    }
}

@Composable
private fun DeskIconActionCircle(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size),
        shape = CircleShape,
        color = deskColors.surfaceCardElevated.copy(alpha = if (enabled) 0.72f else 0.40f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = if (enabled) 1f else 0.45f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.48f),
                modifier = Modifier.size(size * 0.50f)
            )
        }
    }
}

@Composable
internal fun BannerProgressBar(
    progress: Float,
    activeAccent: Color
) {
    val deskColors = CozyDeskTheme.colors
    val safeProgress = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(deskColors.trackInactive.copy(alpha = 0.52f))
    ) {
        if (safeProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(safeProgress)
                    .background(activeAccent.copy(alpha = 0.88f))
            )
        }
    }
}

@Composable
private fun DeskActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    height: Dp = 34.dp,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    highlightColor: Color = CozyDeskTheme.colors.primaryAccent
) {
    val deskColors = CozyDeskTheme.colors
    val bgColor = when {
        !enabled -> deskColors.trackInactive.copy(alpha = 0.42f)
        highlighted -> highlightColor.copy(alpha = 0.20f)
        else -> deskColors.surfaceCardElevated.copy(alpha = 0.72f)
    }
    val borderColor = when {
        !enabled -> deskColors.cardBorder.copy(alpha = 0.4f)
        highlighted -> highlightColor.copy(alpha = 0.55f)
        else -> deskColors.cardBorder
    }
    val contentTint = when {
        !enabled -> deskColors.textSecondary.copy(alpha = 0.48f)
        highlighted -> highlightColor
        else -> deskColors.textPrimary
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(height),
        shape = RoundedCornerShape(height / 2f),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label.isEmpty()) 9.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (label.isEmpty()) 0.dp else 3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (label == "记录") "结束记录" else label.ifBlank { "操作" },
                tint = contentTint,
                modifier = Modifier.size(15.dp)
            )
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentTint,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
