package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import com.cozydesk.app.ui.components.DialogWindowBlurEffect
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.theme.WindowLayoutPolicy
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.MenuBook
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
 * 专注空间顶部居中番茄钟横幅（将下方书房窗景与木桌完整留给用户欣赏）：
 * - 可用宽度 `>= 600.dp`（宽屏/中宽平板）：居中单行暖色毛玻璃横幅（上限 `760.dp`），
 *   左侧紧凑呼吸圆环 + 阶段状态/4 轮进度点 + 今日统计，中间等宽 `tnum` 倒计时（点击调时长）与任务胶囊，
 *   右侧开始/暂停暖色主按钮与重置/跳过(或正计时结束记录)/纯净全屏快捷图标，底部贴合 3.dp 细进度条；
 * - 可用宽度 `360–599.dp`（分屏/窄窗）：居中双行紧凑横幅（上限 `560.dp`），保证零裁切零重叠；
 * - 可用宽度 `< 360.dp`（极限分屏开抽屉）：居中三行微缩横幅，确保最窄 `268.dp` 下仍对称舒展。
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
    modifier: Modifier = Modifier,
    compactLayout: Boolean = false
) {
    val deskColors = CozyDeskTheme.colors
    val motionConfig = LocalDeskMotionConfig.current
    var showQuickDurationDialog by remember { mutableStateOf(false) }
    var showTaskSelectDialog by remember { mutableStateOf(false) }

    val activeAccent = if (state.mode.isBreak) {
        deskColors.secondaryAccent
    } else {
        deskColors.primaryAccent
    }

    val statusText = remember(state.mode, state.isRunning, state.displaySeconds) {
        when (state.mode) {
            PomodoroMode.FOCUS -> if (state.isRunning) "正在专注" else "准备专注"
            PomodoroMode.SHORT_BREAK -> if (state.isRunning) "短暂休息" else "短休就绪"
            PomodoroMode.LONG_BREAK -> if (state.isRunning) "深度长休" else "长休就绪"
            PomodoroMode.STOPWATCH -> when {
                state.isRunning -> "沉浸正计时"
                state.displaySeconds > 0 -> "正计时暂停"
                else -> "正计时"
            }
        }
    }

    val primaryButtonLabel = remember(state.mode, state.isRunning, state.displaySeconds) {
        when {
            state.isRunning -> "暂停"
            state.mode == PomodoroMode.STOPWATCH && state.displaySeconds > 0 -> "继续"
            state.mode == PomodoroMode.STOPWATCH -> "开始"
            state.mode.isBreak -> "休息"
            else -> "专注"
        }
    }

    val displayProgress = if (state.mode == PomodoroMode.STOPWATCH && state.displaySeconds == 0) {
        0f
    } else {
        state.progress.coerceIn(0f, 1f)
    }

    // 运行态柔和呼吸微光（尊重系统「移除动画」设置）
    val haloAlpha = if (state.isRunning && motionConfig.allowMicroAnimations) {
        val infiniteTransition = rememberInfiniteTransition(label = "deskRingHalo")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.32f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "deskRingHaloAlpha"
        )
        animated
    } else if (state.isRunning) {
        0.20f
    } else {
        0.07f
    }

    // 阶段完成柔和扩散光波（仅在 completionPulseId 递增且允许微动效时触发）
    val completionWave = remember { Animatable(0f) }
    LaunchedEffect(state.completionPulseId, motionConfig.allowMicroAnimations) {
        if (state.completionPulseId > 0L && motionConfig.allowMicroAnimations) {
            completionWave.snapTo(0.01f)
            completionWave.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
            completionWave.snapTo(0f)
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWideBanner = maxWidth >= WindowLayoutPolicy.POMODORO_WIDE_BANNER_MIN_WIDTH
        val showInlineTaskPill = maxWidth >= WindowLayoutPolicy.POMODORO_INLINE_TASK_MIN_WIDTH
        val isUltraNarrow = maxWidth < WindowLayoutPolicy.POMODORO_ULTRA_NARROW_MAX_WIDTH

        val bannerWidthModifier = if (isWideBanner) {
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
        } else {
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        }

        Surface(
            modifier = bannerWidthModifier,
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                when {
                    isWideBanner -> {
                        WidePomodoroBannerContent(
                            state = state,
                            todayStats = todayStats,
                            statusText = statusText,
                            primaryButtonLabel = primaryButtonLabel,
                            displayProgress = displayProgress,
                            activeAccent = activeAccent,
                            haloAlpha = haloAlpha,
                            completionWaveProgress = completionWave.value,
                            showInlineTaskPill = showInlineTaskPill,
                            compactVertical = compactLayout,
                            onTimerClick = {
                                if (state.mode != PomodoroMode.STOPWATCH) {
                                    showQuickDurationDialog = true
                                }
                            },
                            onTaskClick = { showTaskSelectDialog = true },
                            onToggleStartPause = onToggleStartPause,
                            onReset = onReset,
                            onSkipPhase = onSkipPhase,
                            onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
                            onEnterPureFullscreen = onEnterPureFullscreen
                        )
                    }

                    !isUltraNarrow -> {
                        CompactPomodoroBannerContent(
                            state = state,
                            todayStats = todayStats,
                            statusText = statusText,
                            primaryButtonLabel = primaryButtonLabel,
                            displayProgress = displayProgress,
                            activeAccent = activeAccent,
                            haloAlpha = haloAlpha,
                            completionWaveProgress = completionWave.value,
                            onTimerClick = {
                                if (state.mode != PomodoroMode.STOPWATCH) {
                                    showQuickDurationDialog = true
                                }
                            },
                            onTaskClick = { showTaskSelectDialog = true },
                            onToggleStartPause = onToggleStartPause,
                            onReset = onReset,
                            onSkipPhase = onSkipPhase,
                            onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
                            onEnterPureFullscreen = onEnterPureFullscreen
                        )
                    }

                    else -> {
                        UltraNarrowPomodoroBannerContent(
                            state = state,
                            statusText = statusText,
                            primaryButtonLabel = primaryButtonLabel,
                            displayProgress = displayProgress,
                            activeAccent = activeAccent,
                            haloAlpha = haloAlpha,
                            completionWaveProgress = completionWave.value,
                            onTimerClick = {
                                if (state.mode != PomodoroMode.STOPWATCH) {
                                    showQuickDurationDialog = true
                                }
                            },
                            onTaskClick = { showTaskSelectDialog = true },
                            onToggleStartPause = onToggleStartPause,
                            onReset = onReset,
                            onSkipPhase = onSkipPhase,
                            onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
                            onEnterPureFullscreen = onEnterPureFullscreen
                        )
                    }
                }

                // 底部贴合卡片边缘的细暖色进度条
                BannerProgressBar(
                    progress = displayProgress,
                    activeAccent = activeAccent
                )
            }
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
private fun WidePomodoroBannerContent(
    state: PomodoroTimerState,
    todayStats: TodayFocusStats,
    statusText: String,
    primaryButtonLabel: String,
    displayProgress: Float,
    activeAccent: Color,
    haloAlpha: Float,
    completionWaveProgress: Float,
    showInlineTaskPill: Boolean,
    compactVertical: Boolean,
    onTimerClick: () -> Unit,
    onTaskClick: () -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onEnterPureFullscreen: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val hasHours = state.formattedTime.length > 5
    val timerFontSize = when {
        showInlineTaskPill && hasHours -> 25.sp
        showInlineTaskPill -> 32.sp
        hasHours -> 24.sp
        else -> 30.sp
    }
    val timerLineHeight = when {
        showInlineTaskPill && hasHours -> 30.sp
        showInlineTaskPill -> 36.sp
        hasHours -> 28.sp
        else -> 34.sp
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 16.dp,
                vertical = if (compactVertical) 9.dp else 11.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 左侧区：呼吸进度圆环 + 阶段标签 / 4 轮番茄点 + 今日统计
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactProgressRing(
                mode = state.mode,
                progress = displayProgress,
                activeAccent = activeAccent,
                haloAlpha = haloAlpha,
                completionWaveProgress = completionWaveProgress,
                ringSize = 46.dp,
                strokeWidth = 4.dp
            )

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                color = if (state.isRunning) activeAccent else deskColors.textSecondary.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = deskColors.textPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    PomodoroRoundDots(
                        completedInCycle = state.completedFocusInCycle,
                        mode = state.mode,
                        activeAccent = activeAccent
                    )
                }

                Text(
                    text = "今日 ${todayStats.completedPomodoros} 轮 · ${todayStats.totalFocusMinutes} 分钟",
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        lineHeight = MaterialTheme.typography.labelSmall.lineHeight
                    ),
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // 中间区：醒目等宽倒计时（点击调整时长）+ 任务绑定胶囊
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (showInlineTaskPill) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    ClickableTimerDisplay(
                        formattedTime = state.formattedTime,
                        fontSize = timerFontSize,
                        lineHeight = timerLineHeight,
                        clickable = state.mode != PomodoroMode.STOPWATCH,
                        onClick = onTimerClick
                    )

                    TaskBindingPill(
                        title = state.activeTaskTitle,
                        activeAccent = activeAccent,
                        maxTextWidth = 112.dp,
                        slim = false,
                        onClick = onTaskClick,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ClickableTimerDisplay(
                        formattedTime = state.formattedTime,
                        fontSize = timerFontSize,
                        lineHeight = timerLineHeight,
                        clickable = state.mode != PomodoroMode.STOPWATCH,
                        onClick = onTimerClick
                    )

                    TaskBindingPill(
                        title = state.activeTaskTitle,
                        activeAccent = activeAccent,
                        maxTextWidth = 132.dp,
                        slim = true,
                        onClick = onTaskClick
                    )
                }
            }
        }

        // 右侧区：开始/暂停暖色主按钮 + 重置 + 跳过/结束记录 + 纯净全屏
        BannerActionControls(
            mode = state.mode,
            isRunning = state.isRunning,
            canRecordStopwatch = state.canRecordStopwatch,
            primaryButtonLabel = primaryButtonLabel,
            activeAccent = activeAccent,
            buttonHeight = 36.dp,
            iconButtonSize = 34.dp,
            spacing = 6.dp,
            horizontalPadding = 13.dp,
            onToggleStartPause = onToggleStartPause,
            onReset = onReset,
            onSkipPhase = onSkipPhase,
            onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
            onEnterPureFullscreen = onEnterPureFullscreen
        )
    }
}

@Composable
private fun CompactPomodoroBannerContent(
    state: PomodoroTimerState,
    todayStats: TodayFocusStats,
    statusText: String,
    primaryButtonLabel: String,
    displayProgress: Float,
    activeAccent: Color,
    haloAlpha: Float,
    completionWaveProgress: Float,
    onTimerClick: () -> Unit,
    onTaskClick: () -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onEnterPureFullscreen: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val hasHours = state.formattedTime.length > 5

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 第一行：紧凑进度圆环 + 状态与 4 轮进度点 + 右侧等宽倒计时
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactProgressRing(
                mode = state.mode,
                progress = displayProgress,
                activeAccent = activeAccent,
                haloAlpha = haloAlpha,
                completionWaveProgress = completionWaveProgress,
                ringSize = 40.dp,
                strokeWidth = 3.5.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                color = if (state.isRunning) activeAccent else deskColors.textSecondary.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = deskColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    PomodoroRoundDots(
                        completedInCycle = state.completedFocusInCycle,
                        mode = state.mode,
                        activeAccent = activeAccent
                    )
                }

                Text(
                    text = "今日 ${todayStats.completedPomodoros} 轮 · ${todayStats.totalFocusMinutes} 分钟",
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        lineHeight = MaterialTheme.typography.labelSmall.lineHeight
                    ),
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            ClickableTimerDisplay(
                formattedTime = state.formattedTime,
                fontSize = if (hasHours) 22.sp else 28.sp,
                lineHeight = if (hasHours) 26.sp else 32.sp,
                clickable = state.mode != PomodoroMode.STOPWATCH,
                onClick = onTimerClick
            )
        }

        // 第二行：任务绑定胶囊 + 紧凑操作按钮组
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TaskBindingPill(
                title = state.activeTaskTitle,
                activeAccent = activeAccent,
                maxTextWidth = 180.dp,
                slim = true,
                onClick = onTaskClick,
                modifier = Modifier.weight(1f, fill = false)
            )

            Spacer(modifier = Modifier.width(8.dp))

            BannerActionControls(
                mode = state.mode,
                isRunning = state.isRunning,
                canRecordStopwatch = state.canRecordStopwatch,
                primaryButtonLabel = primaryButtonLabel,
                activeAccent = activeAccent,
                buttonHeight = 34.dp,
                iconButtonSize = 32.dp,
                spacing = 5.dp,
                horizontalPadding = 11.dp,
                onToggleStartPause = onToggleStartPause,
                onReset = onReset,
                onSkipPhase = onSkipPhase,
                onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
                onEnterPureFullscreen = onEnterPureFullscreen
            )
        }
    }
}

@Composable
private fun UltraNarrowPomodoroBannerContent(
    state: PomodoroTimerState,
    statusText: String,
    primaryButtonLabel: String,
    displayProgress: Float,
    activeAccent: Color,
    haloAlpha: Float,
    completionWaveProgress: Float,
    onTimerClick: () -> Unit,
    onTaskClick: () -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onEnterPureFullscreen: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val hasHours = state.formattedTime.length > 5

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // 第一行：紧凑进度圆环 + 阶段与轮次点 + 等宽倒计时
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                CompactProgressRing(
                    mode = state.mode,
                    progress = displayProgress,
                    activeAccent = activeAccent,
                    haloAlpha = haloAlpha,
                    completionWaveProgress = completionWaveProgress,
                    ringSize = 34.dp,
                    strokeWidth = 3.dp
                )

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    PomodoroRoundDots(
                        completedInCycle = state.completedFocusInCycle,
                        mode = state.mode,
                        activeAccent = activeAccent
                    )
                }
            }

            ClickableTimerDisplay(
                formattedTime = state.formattedTime,
                fontSize = if (hasHours) 19.sp else 24.sp,
                lineHeight = if (hasHours) 23.sp else 28.sp,
                clickable = state.mode != PomodoroMode.STOPWATCH,
                onClick = onTimerClick
            )
        }

        // 第二行：居中任务绑定胶囊
        TaskBindingPill(
            title = state.activeTaskTitle,
            activeAccent = activeAccent,
            maxTextWidth = 200.dp,
            slim = true,
            onClick = onTaskClick
        )

        // 第三行：居中操作按钮组
        BannerActionControls(
            mode = state.mode,
            isRunning = state.isRunning,
            canRecordStopwatch = state.canRecordStopwatch,
            primaryButtonLabel = primaryButtonLabel,
            activeAccent = activeAccent,
            buttonHeight = 32.dp,
            iconButtonSize = 30.dp,
            spacing = 5.dp,
            horizontalPadding = 10.dp,
            onToggleStartPause = onToggleStartPause,
            onReset = onReset,
            onSkipPhase = onSkipPhase,
            onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
            onEnterPureFullscreen = onEnterPureFullscreen
        )
    }
}

@Composable
private fun CompactProgressRing(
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
private fun PomodoroRoundDots(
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
private fun ClickableTimerDisplay(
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
private fun TaskBindingPill(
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
private fun BannerActionControls(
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
private fun BannerProgressBar(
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

@Composable
private fun TaskQuickSelectDialog(
    activeTasks: List<StudyTask>,
    selectedTaskId: Long?,
    onSelectTask: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier.width(400.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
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
    val minVal = 1
    val maxVal = when (mode) {
        PomodoroMode.FOCUS -> 180
        PomodoroMode.SHORT_BREAK -> 60
        PomodoroMode.LONG_BREAK -> 90
        PomodoroMode.STOPWATCH -> 180
    }
    val presets = when (mode) {
        PomodoroMode.FOCUS -> listOf(15, 25, 45, 60, 90, 120)
        PomodoroMode.SHORT_BREAK -> listOf(3, 5, 10, 15)
        PomodoroMode.LONG_BREAK -> listOf(10, 15, 20, 30)
        PomodoroMode.STOPWATCH -> emptyList()
    }

    var minutes by remember(mode, initialMinutes) {
        mutableIntStateOf(initialMinutes.coerceIn(minVal, maxVal))
    }
    var saveAsDefault by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier.width(396.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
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
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "支持 ±1 / ±5 分钟精细调节（范围 $minVal–$maxVal 分钟）",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DurationStepChip(
                        label = "-5",
                        enabled = minutes > minVal,
                        onClick = { minutes = (minutes - 5).coerceAtLeast(minVal) }
                    )
                    DurationStepChip(
                        label = "-1",
                        enabled = minutes > minVal,
                        onClick = { minutes = (minutes - 1).coerceAtLeast(minVal) }
                    )

                    Text(
                        text = "$minutes 分钟",
                        style = PomodoroTimerTextStyle.copy(fontSize = 28.sp, lineHeight = 34.sp),
                        color = deskColors.primaryAccent,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )

                    DurationStepChip(
                        label = "+1",
                        enabled = minutes < maxVal,
                        onClick = { minutes = (minutes + 1).coerceAtMost(maxVal) }
                    )
                    DurationStepChip(
                        label = "+5",
                        enabled = minutes < maxVal,
                        onClick = { minutes = (minutes + 5).coerceAtMost(maxVal) }
                    )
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

@Composable
private fun DurationStepChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) deskColors.trackInactive else deskColors.trackInactive.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = if (enabled) 0.9f else 0.4f))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelLarge.fontSize
                ),
                color = if (enabled) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.45f)
            )
        }
    }
}
