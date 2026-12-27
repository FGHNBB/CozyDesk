package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.TaskAlt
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
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 书桌中下区沉浸式番茄钟核心组件（锚定于木质桌垫区域，留出上方大片窗景视野）：
 * - 顶部轻状态与轮次提示；
 * - 中部微光圆环（正计时附带柔和呼吸光晕）+ 52.sp tnum 等宽倒计时（点击调时长）+ 任务快捷绑定胶囊；
 * - 底部紧凑操作胶囊行：开始/暂停、重置、跳过/结束记录、纯净全屏；
 * - 最底部极简今日专注统计条。
 */
@Composable
fun DeskPomodoroWidget(
    state: PomodoroTimerState,
    todayStats: TodayFocusStats,
    activeTasks: List<StudyTask>,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onSetQuickDuration: (minutes: Int, saveAsDefault: Boolean) -> Unit,
    onSelectActiveTask: (Long?) -> Unit,
    onEnterPureFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var showQuickDurationDialog by remember { mutableStateOf(false) }
    var showTaskSelectDialog by remember { mutableStateOf(false) }

    val activeAccent = if (state.mode.isBreak) {
        deskColors.secondaryAccent
    } else {
        deskColors.primaryAccent
    }

    val statusText = remember(state.mode, state.isRunning, state.completedFocusInCycle, state.displaySeconds) {
        when (state.mode) {
            PomodoroMode.FOCUS -> {
                val round = state.completedFocusInCycle + 1
                if (state.isRunning) "· 正在专注 · 第 $round 轮" else "· 准备专注 · 第 $round 轮"
            }
            PomodoroMode.SHORT_BREAK -> {
                if (state.isRunning) "· 短暂休息中 · 放松片刻" else "· 短暂休息 · 准备就绪"
            }
            PomodoroMode.LONG_BREAK -> {
                if (state.isRunning) "· 深度长休中 · 舒展身心" else "· 深度长休 · 准备就绪"
            }
            PomodoroMode.STOPWATCH -> when {
                state.isRunning -> "· 沉浸正计时 · 持续专注中"
                state.displaySeconds > 0 -> "· 沉浸正计时 · 已暂停"
                else -> "· 沉浸正计时 · 自由记录"
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "deskRingHalo")
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "deskRingHaloAlpha"
    )

    Surface(
        modifier = modifier.widthIn(min = 360.dp, max = 484.dp),
        shape = RoundedCornerShape(26.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. 顶部状态与轮次轻文本
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            color = if (state.isRunning) activeAccent else deskColors.textSecondary.copy(alpha = 0.55f),
                            shape = CircleShape
                        )
                )
                Text(
                    text = statusText,
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelLarge.fontSize
                    ),
                    color = deskColors.textSecondary,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. 中部微光圆环 + 52.sp 等宽倒计时大数字
            Box(
                modifier = Modifier.size(192.dp),
                contentAlignment = Alignment.Center
            ) {
                val trackColor = deskColors.trackInactive

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 8.dp.toPx()
                    val inset = strokeWidth / 2f + 4.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)

                    // 正计时柔和呼吸光晕 / 专注运行时的微弱暖光
                    val glowStrength = when {
                        state.mode == PomodoroMode.STOPWATCH && state.isRunning -> haloAlpha
                        state.isRunning -> 0.14f
                        else -> 0.06f
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeAccent.copy(alpha = glowStrength),
                                activeAccent.copy(alpha = glowStrength * 0.25f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.52f
                        )
                    )

                    // 底层轨道圆环
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    // 激活进度弧
                    val sweep = if (state.mode == PomodoroMode.STOPWATCH && state.displaySeconds == 0) {
                        0f
                    } else {
                        360f * state.progress
                    }
                    if (sweep > 0f) {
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
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = state.mode != PomodoroMode.STOPWATCH) {
                            showQuickDurationDialog = true
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = state.formattedTime,
                        style = PomodoroTimerTextStyle.copy(
                            fontSize = if (state.formattedTime.length > 5) 38.sp else 52.sp,
                            lineHeight = if (state.formattedTime.length > 5) 44.sp else 58.sp
                        ),
                        color = deskColors.textPrimary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (state.mode != PomodoroMode.STOPWATCH) "轻点调整时长" else "不限时正计时",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary.copy(alpha = 0.78f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. 当前绑定专注任务胶囊（点击呼出快捷任务选择弹窗）
            Surface(
                onClick = { showTaskSelectDialog = true },
                shape = RoundedCornerShape(16.dp),
                color = if (state.activeTaskTitle != null) {
                    activeAccent.copy(alpha = 0.15f)
                } else {
                    deskColors.surfaceCardElevated.copy(alpha = 0.72f)
                },
                border = BorderStroke(
                    1.dp,
                    if (state.activeTaskTitle != null) {
                        activeAccent.copy(alpha = 0.42f)
                    } else {
                        deskColors.cardBorder.copy(alpha = 0.8f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TaskAlt,
                        contentDescription = null,
                        tint = if (state.activeTaskTitle != null) activeAccent else deskColors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = state.activeTaskTitle ?: "自由专注",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.activeTaskTitle != null) deskColors.textPrimary else deskColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 220.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = "切换绑定任务",
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. 底部紧凑操作胶囊行：开始/暂停 · 重置 · 跳过/结束记录 · 纯净全屏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleStartPause,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(20.dp),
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

                DeskActionPill(
                    icon = Icons.Rounded.Refresh,
                    label = "重置",
                    onClick = onReset
                )

                if (state.mode == PomodoroMode.STOPWATCH) {
                    DeskActionPill(
                        icon = Icons.Rounded.Check,
                        label = "结束记录",
                        enabled = state.canRecordStopwatch,
                        highlighted = state.canRecordStopwatch,
                        highlightColor = deskColors.secondaryAccent,
                        onClick = onFinishStopwatchAndRecord
                    )
                } else {
                    DeskActionPill(
                        icon = Icons.Rounded.SkipNext,
                        label = "跳过",
                        onClick = onSkipPhase
                    )
                }

                DeskActionPill(
                    icon = Icons.Rounded.Fullscreen,
                    label = "纯净全屏",
                    onClick = onEnterPureFullscreen
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 5. 最底部极简今日专注统计行
            Text(
                text = "今日已专注：${todayStats.completedPomodoros} 轮 (${todayStats.totalFocusMinutes} 分钟)",
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                ),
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

    if (showTaskSelectDialog) {
        TaskQuickSelectDialog(
            activeTasks = activeTasks,
            selectedTaskId = state.activeTaskId,
            onSelectTask = { taskId ->
                onSelectActiveTask(taskId)
                showTaskSelectDialog = false
            },
            onDismiss = { showTaskSelectDialog = false }
        )
    }
}

@Composable
private fun DeskActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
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
        modifier = Modifier.height(40.dp),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(16.dp)
            )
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

@Composable
private fun TaskQuickSelectDialog(
    activeTasks: List<StudyTask>,
    selectedTaskId: Long?,
    onSelectTask: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(400.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "选择当前专注任务",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.65f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 自由专注选项
                val isFreeFocus = selectedTaskId == null
                Surface(
                    onClick = { onSelectTask(null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isFreeFocus) {
                        deskColors.primaryAccent.copy(alpha = 0.16f)
                    } else {
                        deskColors.surfaceCard
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isFreeFocus) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "自由专注",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isFreeFocus) deskColors.primaryAccent else deskColors.textPrimary
                            )
                            Text(
                                text = "不绑定特定待办，专注时长仍自动计入今日统计",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                        if (isFreeFocus) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已选中",
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (activeTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无进行中的待办任务，可前往「待办计划」添加",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeTasks, key = { it.id }) { task ->
                            val selected = task.id == selectedTaskId
                            Surface(
                                onClick = { onSelectTask(task.id) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    deskColors.primaryAccent.copy(alpha = 0.16f)
                                } else {
                                    deskColors.surfaceCard
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (selected) deskColors.primaryAccent else deskColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!task.subjectTag.isNullOrBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = deskColors.trackInactive.copy(alpha = 0.72f)
                                                ) {
                                                    Text(
                                                        text = task.subjectTag,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = deskColors.textSecondary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "🍅 ${task.completedPomodoros}/${task.estimatedPomodoros}",
                                                style = TabularNumberTextStyle.copy(
                                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                                ),
                                                color = deskColors.textSecondary
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已选中",
                                            tint = deskColors.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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

    var minutes by remember(mode, initialMinutes) {
        mutableIntStateOf(initialMinutes.coerceIn(minVal, maxVal))
    }
    var saveAsDefault by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(360.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 4.dp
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
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                                ),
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
