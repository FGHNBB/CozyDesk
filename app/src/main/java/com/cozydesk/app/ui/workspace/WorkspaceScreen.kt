package com.cozydesk.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.ui.components.CozyRoomBackground
import com.cozydesk.app.ui.components.FloatingToolbar
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.workspace.cards.MusicPlayerCard
import com.cozydesk.app.ui.workspace.cards.PlannerCard
import com.cozydesk.app.ui.workspace.cards.PomodoroCard
import com.cozydesk.app.ui.workspace.cards.WhiteNoiseCard

/**
 * 平板横屏三栏非对称沉浸式书桌主界面：
 * - 四周安全边距 24.dp，卡片间距 16.dp；
 * - 左栏专注区（宽 34%，上限 420.dp）：上番茄钟 (~48%) + 下今日计划 (~52%)；
 * - 中栏场景呼吸区（宽 32% 弹性伸缩）：透出小屋窗景与书桌，点击空白区域一键切换「极简专注模式」；
 * - 右栏氛围区（宽 34%，上限 420.dp）：上双源音乐 (~50%) + 下白噪音混音台 (~50%)；
 * - 右上角顶层悬浮控制栏（高 44.dp 暖色半透胶囊）。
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
    onTogglePomodoroRunning: () -> Unit,
    onResetPomodoro: () -> Unit,
    onToggleTaskCompleted: (String) -> Unit,
    onSelectActiveTask: (String) -> Unit,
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

        // Layer 2: 三栏非对称工作台布局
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
                            isExpanded = pomodoroState.isExpanded,
                            onToggleExpanded = { onToggleCardExpanded(DeskCardType.POMODORO) },
                            onToggleRunning = onTogglePomodoroRunning,
                            onReset = onResetPomodoro,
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
                            tasks = uiState.tasks,
                            isExpanded = plannerState.isExpanded,
                            onToggleExpanded = { onToggleCardExpanded(DeskCardType.PLANNER) },
                            onToggleTaskCompleted = onToggleTaskCompleted,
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
                        activeTaskTitle = uiState.activeFocusTaskTitle,
                        isMinimalFocusMode = uiState.isMinimalFocusMode,
                        isPomodoroRunning = uiState.pomodoro.isRunning,
                        onClick = onToggleMinimalFocus,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                    )
                }

                // === 右栏：氛围区（宽 34%，上限 420.dp）===
                Column(
                    modifier = Modifier
                        .width(sideColumnWidth)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 为右上角 44.dp 悬浮工具栏预留净空（44dp + 12dp），保证绝不遮挡音乐卡片顶栏
                    Spacer(modifier = Modifier.height(40.dp))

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

        // Layer 3: 顶层右上角悬浮控制栏
        FloatingToolbar(
            themeMode = uiState.themeMode,
            isKeepScreenOn = uiState.isKeepScreenOn,
            cardStates = uiState.cardStates,
            onToggleTheme = onToggleTheme,
            onToggleKeepScreenOn = onToggleKeepScreenOn,
            onSetCardVisible = onSetCardVisible,
            onRestoreAllCards = onRestoreAllCards,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 24.dp, end = 24.dp)
                .alpha(toolbarAlpha)
        )
    }
}

/**
 * 中栏底部居中极简专注状态胶囊。
 */
@Composable
private fun FocusStatusCapsule(
    activeTaskTitle: String,
    isMinimalFocusMode: Boolean,
    isPomodoroRunning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder),
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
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

            Text(
                text = if (isMinimalFocusMode) {
                    "极简专注中 · 轻点空白处恢复桌面"
                } else {
                    "当前专注：$activeTaskTitle"
                },
                style = MaterialTheme.typography.labelMedium,
                color = deskColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
