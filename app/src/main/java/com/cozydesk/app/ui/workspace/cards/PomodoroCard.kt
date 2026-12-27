package com.cozydesk.app.ui.workspace.cards

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.ui.components.DeskCardContainer
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 番茄专注卡片（Phase 2 完整实装）：
 * - 支持 专注 / 短休 / 长休 / 正计时 4 种模式
 * - 中部圆形进度环（正计时附带柔和呼吸光晕）+ tnum 等宽大倒计时（点击可快速调整时长）
 * - 底部响应式统计今日完成番茄数与专注总分钟数
 * - 收起迷你胶囊态实时跳动显示时间，支持直接在胶囊上暂停/继续
 */
@Composable
fun PomodoroCard(
    state: PomodoroTimerState,
    todayStats: TodayFocusStats,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectMode: (PomodoroMode) -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onSetQuickDuration: (minutes: Int, saveAsDefault: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var showQuickDurationDialog by remember { mutableStateOf(false) }

    val activeAccent = if (state.mode.isBreak) {
        deskColors.secondaryAccent
    } else {
        deskColors.primaryAccent
    }

    val capsulePrefix = if (state.mode == PomodoroMode.STOPWATCH) "⏱" else "🍅"

    DeskCardContainer(
        title = "番茄专注",
        icon = Icons.Rounded.Timer,
        collapsedSummary = "$capsulePrefix ${state.formattedTime}",
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded,
        accentColor = activeAccent,
        useTabularSummary = true,
        headerAction = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (state.activeTaskTitle != null) {
                    activeAccent.copy(alpha = 0.16f)
                } else {
                    deskColors.trackInactive.copy(alpha = 0.65f)
                }
            ) {
                Text(
                    text = state.activeTaskTitle ?: "自由专注",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.activeTaskTitle != null) activeAccent else deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        },
        collapsedAction = {
            // 迷你胶囊内直接暂停/继续，无需展开卡片
            Surface(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleStartPause),
                shape = CircleShape,
                color = activeAccent.copy(alpha = 0.18f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isRunning) "暂停" else "开始",
                        tint = activeAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. 顶部模式切换胶囊（专注 / 短休 / 长休 / 正计时）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                shape = RoundedCornerShape(12.dp),
                color = deskColors.trackInactive.copy(alpha = 0.68f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    PomodoroMode.entries.forEach { mode ->
                        val selected = state.mode == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onSelectMode(mode) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                            shadowElevation = if (selected) 1.dp else 0.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 2. 中部圆形进度环 + 等宽倒计时大数字
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "stopwatchPulse")
                val pulseAlpha by infiniteTransition.animateFloat(
                    initialValue = 0.10f,
                    targetValue = 0.28f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulseAlpha"
                )

                Box(
                    modifier = Modifier
                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = deskColors.trackInactive

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 9.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        val topLeft = Offset(inset, inset)

                        if (state.mode == PomodoroMode.STOPWATCH && state.isRunning) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        activeAccent.copy(alpha = pulseAlpha),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = size.minDimension * 0.52f
                                )
                            )
                        }

                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        val sweep = if (state.mode == PomodoroMode.STOPWATCH && state.displaySeconds == 0) {
                            0f
                        } else {
                            360f * state.progress
                        }

                        drawArc(
                            color = activeAccent,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = state.mode != PomodoroMode.STOPWATCH) {
                                showQuickDurationDialog = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = state.mode.phaseTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                        Text(
                            text = state.formattedTime,
                            style = PomodoroTimerTextStyle.copy(
                                fontSize = if (state.formattedTime.length > 5) 38.sp else 48.sp,
                                lineHeight = if (state.formattedTime.length > 5) 44.sp else 54.sp
                            ),
                            color = deskColors.textPrimary,
                            maxLines = 1
                        )
                        if (state.mode != PomodoroMode.STOPWATCH) {
                            Text(
                                text = "轻点调时长",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.textSecondary.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            // 3. 操作栏：主按钮（开始/暂停）+ 辅助按钮（重置、跳过 / 正计时结束入账）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleStartPause,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Icon(
                        imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = when {
                            state.isRunning -> "暂停"
                            state.mode == PomodoroMode.STOPWATCH && state.displaySeconds > 0 -> "继续"
                            state.mode == PomodoroMode.STOPWATCH -> "开始计时"
                            state.mode.isBreak -> "开始休息"
                            else -> "开始专注"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                // 重置按钮
                Surface(
                    onClick = onReset,
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.72f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "重置计时",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 正计时：结束并记录；倒计时：跳过当前阶段
                if (state.mode == PomodoroMode.STOPWATCH) {
                    Surface(
                        onClick = onFinishStopwatchAndRecord,
                        enabled = state.canRecordStopwatch,
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.canRecordStopwatch) {
                            deskColors.secondaryAccent.copy(alpha = 0.22f)
                        } else {
                            deskColors.trackInactive.copy(alpha = 0.45f)
                        },
                        border = if (state.canRecordStopwatch) {
                            BorderStroke(1.dp, deskColors.secondaryAccent.copy(alpha = 0.65f))
                        } else {
                            null
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "结束并记录",
                                tint = if (state.canRecordStopwatch) {
                                    deskColors.secondaryAccent
                                } else {
                                    deskColors.textSecondary.copy(alpha = 0.55f)
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "入账",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.canRecordStopwatch) {
                                    deskColors.textPrimary
                                } else {
                                    deskColors.textSecondary.copy(alpha = 0.55f)
                                }
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = onSkipPhase,
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.72f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "跳过当前阶段",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 4. 底部极简今日统计条
            Text(
                text = "今日 🍅 ${todayStats.completedPomodoros} 个 · 专注 ${todayStats.totalFocusMinutes} 分钟",
                style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = deskColors.textSecondary,
                maxLines = 1
            )
        }
    }

    if (showQuickDurationDialog && state.mode != PomodoroMode.STOPWATCH) {
        QuickDurationDialog(
            mode = state.mode,
            initialMinutes = (state.totalSeconds / 60).coerceAtLeast(1),
            onConfirm = { minutes, saveAsDefault ->
                onSetQuickDuration(minutes, saveAsDefault)
                showQuickDurationDialog = false
            },
            onDismiss = { showQuickDurationDialog = false }
        )
    }
}

@Composable
private fun QuickDurationDialog(
    mode: PomodoroMode,
    initialMinutes: Int,
    onConfirm: (minutes: Int, saveAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val minVal = if (mode == PomodoroMode.LONG_BREAK) 5 else 1
    val maxVal = when (mode) {
        PomodoroMode.FOCUS -> 120
        PomodoroMode.SHORT_BREAK -> 45
        PomodoroMode.LONG_BREAK -> 60
        PomodoroMode.STOPWATCH -> 60
    }
    val presets = when (mode) {
        PomodoroMode.FOCUS -> listOf(15, 25, 35, 45, 60)
        PomodoroMode.SHORT_BREAK -> listOf(3, 5, 10, 15)
        PomodoroMode.LONG_BREAK -> listOf(10, 15, 20, 30)
        PomodoroMode.STOPWATCH -> emptyList()
    }

    var minutes by remember(mode, initialMinutes) { mutableIntStateOf(initialMinutes.coerceIn(minVal, maxVal)) }
    var saveAsDefault by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(360.dp),
            shape = RoundedCornerShape(20.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "调整${mode.phaseTitle}时长",
                    style = MaterialTheme.typography.titleLarge,
                    color = deskColors.textPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        onClick = { minutes = (minutes - 5).coerceAtLeast(minVal) },
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "减 5 分钟",
                                tint = deskColors.textPrimary
                            )
                        }
                    }

                    Text(
                        text = "$minutes 分钟",
                        style = PomodoroTimerTextStyle.copy(fontSize = 30.sp, lineHeight = 36.sp),
                        color = deskColors.primaryAccent
                    )

                    Surface(
                        onClick = { minutes = (minutes + 5).coerceAtMost(maxVal) },
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "加 5 分钟",
                                tint = deskColors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    presets.forEach { preset ->
                        val selected = minutes == preset
                        Surface(
                            onClick = { minutes = preset },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                deskColors.primaryAccent.copy(alpha = 0.22f)
                            } else {
                                deskColors.surfaceCard
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) deskColors.primaryAccent else deskColors.cardBorder
                            )
                        ) {
                            Text(
                                text = "${preset}m",
                                style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { saveAsDefault = !saveAsDefault }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = saveAsDefault,
                        onCheckedChange = { saveAsDefault = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = deskColors.primaryAccent,
                            uncheckedColor = deskColors.textSecondary,
                            checkmarkColor = deskColors.onPrimaryAccent
                        )
                    )
                    Text(
                        text = "同时保存为默认${mode.label}时长",
                        style = MaterialTheme.typography.bodyMedium,
                        color = deskColors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = deskColors.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(minutes, saveAsDefault) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Text("应用")
                    }
                }
            }
        }
    }
}
