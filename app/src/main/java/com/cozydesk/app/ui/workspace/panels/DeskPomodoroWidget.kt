package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.theme.WindowLayoutPolicy
import com.cozydesk.app.ui.workspace.coordinator.PomodoroActions
import com.cozydesk.app.ui.workspace.coordinator.TaskActions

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
    pomodoroActions: PomodoroActions,
    taskActions: TaskActions,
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

        DeskSurface(
            modifier = bannerWidthModifier,
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder)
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
                            onToggleStartPause = pomodoroActions.onTogglePomodoroStartPause,
                            onReset = pomodoroActions.onResetPomodoro,
                            onSkipPhase = pomodoroActions.onSkipPomodoroPhase,
                            onFinishStopwatchAndRecord = pomodoroActions.onFinishStopwatchAndRecord,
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
                            onToggleStartPause = pomodoroActions.onTogglePomodoroStartPause,
                            onReset = pomodoroActions.onResetPomodoro,
                            onSkipPhase = pomodoroActions.onSkipPomodoroPhase,
                            onFinishStopwatchAndRecord = pomodoroActions.onFinishStopwatchAndRecord,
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
                            onToggleStartPause = pomodoroActions.onTogglePomodoroStartPause,
                            onReset = pomodoroActions.onResetPomodoro,
                            onSkipPhase = pomodoroActions.onSkipPomodoroPhase,
                            onFinishStopwatchAndRecord = pomodoroActions.onFinishStopwatchAndRecord,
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
                pomodoroActions.onSetQuickTimerDuration(minutes, saveAsDefault)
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
                taskActions.onSelectActiveTask(taskId)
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
