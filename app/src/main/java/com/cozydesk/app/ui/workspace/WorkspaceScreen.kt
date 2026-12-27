package com.cozydesk.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.ui.components.CozyRoomBackground
import com.cozydesk.app.ui.components.FloatingToolbar
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.workspace.cards.MusicPlayerCard
import com.cozydesk.app.ui.workspace.cards.PlannerCard
import com.cozydesk.app.ui.workspace.cards.PomodoroCard
import com.cozydesk.app.ui.workspace.cards.WhiteNoiseCard

/**
 * 平板横屏三栏非对称沉浸式书桌主界面（左右齐平 + 悬浮工具栏居中）：
 * - 四周安全边距 24.dp，卡片间距 16.dp；
 * - 左栏专注区（宽 34%，上限 420.dp）：上番茄钟 (~48%) + 下今日计划 (~52%)；
 * - 中栏场景呼吸区（宽 32% 弹性伸缩）：顶部居中悬浮控制栏，底部居中当前专注状态胶囊；
 *   点击中栏空白区域一键切换「极简专注模式」（渐隐非核心卡片，保留番茄钟）；
 * - 右栏氛围区（宽 34%，上限 420.dp，与左栏顶部齐平）：上双源音乐 (~50%) + 下白噪音混音台 (~50%)。
 */
@Composable
fun WorkspaceScreen(
    uiState: WorkspaceUiState,
    onToggleTheme: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleMinimalFocus: () -> Unit,
    onToggleCardExpanded: (DeskCardType) -> Unit,
    onSetCardVisible: (DeskCardType, Boolean) -> Unit,
    onRestoreAllCards: () -> Unit,
    onUpdateFocusMinutes: (Int) -> Unit,
    onUpdateShortBreakMinutes: (Int) -> Unit,
    onUpdateLongBreakMinutes: (Int) -> Unit,
    onSetEnableSoundAlert: (Boolean) -> Unit,
    onSetEnableVibration: (Boolean) -> Unit,
    onSelectPomodoroMode: (PomodoroMode) -> Unit,
    onTogglePomodoroStartPause: () -> Unit,
    onResetPomodoro: () -> Unit,
    onSkipPomodoroPhase: () -> Unit,
    onFinishStopwatchAndRecord: () -> Unit,
    onSetQuickTimerDuration: (minutes: Int, saveAsDefault: Boolean) -> Unit,
    onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    onUpdateTask: (StudyTask) -> Unit,
    onToggleTaskCompleted: (StudyTask) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompletedTasks: () -> Unit,
    onSelectActiveTask: (Long?) -> Unit,
    onClearActiveTask: () -> Unit,
    onDismissNotice: () -> Unit,
    onSwitchMusicSource: (MusicSourceType) -> Unit,
    onToggleMusicPlaying: () -> Unit,
    onToggleWhiteNoise: (String) -> Unit,
    onWhiteNoiseVolumeChange: (String, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val pomodoroState = uiState.cardState(DeskCardType.POMODORO)
    val plannerState = uiState.cardState(DeskCardType.PLANNER)
    val musicState = uiState.cardState(DeskCardType.MUSIC)
    val noiseState = uiState.cardState(DeskCardType.WHITE_NOISE)

    val showPomodoro = pomodoroState.isVisible
    val showPlanner = plannerState.isVisible && !uiState.isMinimalFocusMode
    val showMusic = musicState.isVisible && !uiState.isMinimalFocusMode
    val showNoise = noiseState.isVisible && !uiState.isMinimalFocusMode

    val toolbarAlpha by animateFloatAsState(
        targetValue = if (uiState.isMinimalFocusMode) 0.62f else 1f,
        animationSpec = tween(320),
        label = "toolbarFocusAlpha"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1: 底层昼夜温馨小屋书桌场景
        CozyRoomBackground(themeMode = uiState.themeMode)

        // Layer 2: 左右齐平三栏非对称工作台布局
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            val sideColumnWidth = minOf(maxWidth * 0.34f, 420.dp)

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // === 左栏：专注区（宽 34%，上限 420.dp）===
                Column(
                    modifier = Modifier
                        .width(sideColumnWidth)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val leftBothVisible = showPomodoro && showPlanner
                    val pomodoroModifier = when {
                        !pomodoroState.isExpanded -> Modifier.fillMaxWidth()
                        leftBothVisible && plannerState.isExpanded -> Modifier
                            .fillMaxWidth()
                            .weight(0.48f)
                        uiState.isMinimalFocusMode -> Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.50f)
                        else -> Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    }

                    val plannerModifier = when {
                        !plannerState.isExpanded -> Modifier.fillMaxWidth()
                        leftBothVisible && pomodoroState.isExpanded -> Modifier
                            .fillMaxWidth()
                            .weight(0.52f)
                        else -> Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    }

                    AnimatedVisibility(
                        visible = showPomodoro,
                        enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f),
                        exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.96f),
                        modifier = pomodoroModifier
                    ) {
                        PomodoroCard(
                            state = uiState.pomodoro,
                            todayStats = uiState.todayStats,
                            isExpanded = pomodoroState.isExpanded,
                            onToggleExpanded = { onToggleCardExpanded(DeskCardType.POMODORO) },
                            onSelectMode = onSelectPomodoroMode,
                            onToggleStartPause = onTogglePomodoroStartPause,
                            onReset = onResetPomodoro,
                            onSkipPhase = onSkipPomodoroPhase,
                            onFinishStopwatchAndRecord = onFinishStopwatchAndRecord,
                            onSetQuickDuration = onSetQuickTimerDuration,
                            modifier = if (pomodoroState.isExpanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                        )
                    }

                    AnimatedVisibility(
                        visible = showPlanner,
                        enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f),
                        exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.96f),
                        modifier = plannerModifier
                    ) {
                        PlannerCard(
                            activeTasks = uiState.activeTasks,
                            completedTasks = uiState.completedTasks,
                            activeFocusTaskId = uiState.preferences.activeFocusTaskId,
                            isExpanded = plannerState.isExpanded,
                            onToggleExpanded = { onToggleCardExpanded(DeskCardType.PLANNER) },
                            onAddTask = onAddTask,
                            onUpdateTask = onUpdateTask,
                            onToggleTaskCompleted = onToggleTaskCompleted,
                            onDeleteTask = onDeleteTask,
                            onClearCompletedTasks = onClearCompletedTasks,
                            onSelectActiveTask = onSelectActiveTask,
                            modifier = if (plannerState.isExpanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                        )
                    }
                }

                // === 中栏：场景呼吸区（宽 32% 弹性伸缩），点击空白切换极简专注模式 ===
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleMinimalFocus
                        )
                ) {
                    FocusStatusCapsule(
                        activeTaskTitle = uiState.activeFocusTask?.title,
                        isMinimalFocusMode = uiState.isMinimalFocusMode,
                        isPomodoroRunning = uiState.pomodoro.isRunning,
                        onCapsuleClick = onToggleMinimalFocus,
                        onClearActiveTask = onClearActiveTask,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                    )
                }

                // === 右栏：氛围区（宽 34%，上限 420.dp，与左栏顶部齐平）===
                Column(
                    modifier = Modifier
                        .width(sideColumnWidth)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val rightBothVisible = showMusic && showNoise
                    val musicModifier = when {
                        !musicState.isExpanded -> Modifier.fillMaxWidth()
                        rightBothVisible && noiseState.isExpanded -> Modifier
                            .fillMaxWidth()
                            .weight(0.50f)
                        else -> Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    }

                    val noiseModifier = when {
                        !noiseState.isExpanded -> Modifier.fillMaxWidth()
                        rightBothVisible && musicState.isExpanded -> Modifier
                            .fillMaxWidth()
                            .weight(0.50f)
                        else -> Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    }

                    AnimatedVisibility(
                        visible = showMusic,
                        enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f),
                        exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.96f),
                        modifier = musicModifier
                    ) {
                        MusicPlayerCard(
                            state = uiState.musicPlayer,
                            isExpanded = musicState.isExpanded,
                            onToggleExpanded = { onToggleCardExpanded(DeskCardType.MUSIC) },
                            onSwitchSource = onSwitchMusicSource,
                            onTogglePlaying = onToggleMusicPlaying,
                            modifier = if (musicState.isExpanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                        )
                    }

                    AnimatedVisibility(
                        visible = showNoise,
                        enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f),
                        exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.96f),
                        modifier = noiseModifier
                    ) {
                        WhiteNoiseCard(
                            channels = uiState.whiteNoiseChannels,
                            selectedChannelId = uiState.selectedNoiseChannelId,
                            collapsedSummary = uiState.activeWhiteNoiseSummary,
                            isExpanded = noiseState.isExpanded,
                            onToggleExpanded = { onToggleCardExpanded(DeskCardType.WHITE_NOISE) },
                            onToggleChannel = onToggleWhiteNoise,
                            onVolumeChange = onWhiteNoiseVolumeChange,
                            modifier = if (noiseState.isExpanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Layer 3: 顶层居中悬浮控制栏（悬停于中栏呼吸区顶部，与左右两栏顶部齐平）
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FloatingToolbar(
                preferences = uiState.preferences,
                cardStates = uiState.cardStates,
                onToggleTheme = onToggleTheme,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                onSetCardVisible = onSetCardVisible,
                onRestoreAllCards = onRestoreAllCards,
                onUpdateFocusMinutes = onUpdateFocusMinutes,
                onUpdateShortBreakMinutes = onUpdateShortBreakMinutes,
                onUpdateLongBreakMinutes = onUpdateLongBreakMinutes,
                onSetEnableSoundAlert = onSetEnableSoundAlert,
                onSetEnableVibration = onSetEnableVibration,
                modifier = Modifier.alpha(toolbarAlpha)
            )

            // 轻量非侵入式完成/权限提示胶囊
            AnimatedVisibility(
                visible = uiState.bannerMessage != null,
                enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 2 }
            ) {
                val message = uiState.bannerMessage ?: return@AnimatedVisibility
                NoticeBannerPill(
                    message = message,
                    onDismiss = onDismissNotice
                )
            }
        }
    }
}

/**
 * 中栏底部居中极简专注状态胶囊：同步显示当前绑定任务，支持一键取消绑定或切换极简专注模式。
 */
@Composable
private fun FocusStatusCapsule(
    activeTaskTitle: String?,
    isMinimalFocusMode: Boolean,
    isPomodoroRunning: Boolean,
    onCapsuleClick: () -> Unit,
    onClearActiveTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    Surface(
        onClick = onCapsuleClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder),
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (isPomodoroRunning || isMinimalFocusMode) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.secondaryAccent
                        },
                        shape = CircleShape
                    )
            )

            val label = when {
                isMinimalFocusMode && activeTaskTitle != null -> "极简专注 · $activeTaskTitle"
                isMinimalFocusMode -> "极简专注中 · 轻点空白恢复桌面"
                activeTaskTitle != null -> "正在专注 · $activeTaskTitle"
                else -> "自由专注 · 轻点空白进入极简模式"
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = deskColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            if (activeTaskTitle != null && !isMinimalFocusMode) {
                Surface(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClearActiveTask),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.7f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "取消绑定当前专注任务",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeBannerPill(
    message: String,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onDismiss,
        shape = RoundedCornerShape(18.dp),
        color = deskColors.surfaceCardElevated,
        border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.55f)),
        shadowElevation = 4.dp
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = deskColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
