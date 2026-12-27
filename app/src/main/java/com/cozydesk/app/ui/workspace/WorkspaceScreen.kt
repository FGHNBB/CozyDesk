package com.cozydesk.app.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.WorkspaceDestination
import com.cozydesk.app.ui.components.CozyRoomBackground
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.workspace.panels.DeskNavigationRail
import com.cozydesk.app.ui.workspace.panels.DeskPomodoroWidget
import com.cozydesk.app.ui.workspace.panels.FloatingTopBar
import com.cozydesk.app.ui.workspace.panels.MusicStationDrawer
import com.cozydesk.app.ui.workspace.panels.NeteaseQrLoginDialog
import com.cozydesk.app.ui.workspace.panels.PlannerFullView
import com.cozydesk.app.ui.workspace.panels.PureFullscreenOverlay
import com.cozydesk.app.ui.workspace.panels.QuickPlannerOverlay
import com.cozydesk.app.ui.workspace.panels.SettingsFullView
import kotlinx.coroutines.delay

/**
 * Phase 3 平板横屏沉浸式 CozyDesk 主工作台：
 * - Layer 1：全屏底层温馨书房实景/程序化画布（昼夜平滑过渡）；
 * - Layer 2：左侧可折叠导航栏 + 中央主工作区（3 胶囊悬浮顶栏 + 专注空间 / 待办计划 / 设置）+ 右侧滑入专注音乐台；
 * - Layer 3：顶栏「待办速览」轻量浮层；
 * - Layer 4：「纯净全屏」极致沉浸覆盖层（仅保留全屏场景与底部极简倒计时）；
 * - Layer 5：顶部非侵入式自动淡出提示胶囊。
 */
@Composable
fun WorkspaceScreen(
    uiState: WorkspaceUiState,
    actions: WorkspaceActions,
    modifier: Modifier = Modifier
) {
    val bannerMessage = uiState.bannerMessage
    LaunchedEffect(bannerMessage) {
        if (bannerMessage != null) {
            delay(3_400L)
            actions.onDismissNotice()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1: 全屏昼夜温馨书房场景
        CozyRoomBackground(themeMode = uiState.themeMode)

        // Layer 2: 标准工作台布局（进入纯净全屏时平滑淡出）
        AnimatedVisibility(
            visible = !uiState.isPureFullscreen,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 左侧可折叠导航栏
                DeskNavigationRail(
                    selectedDestination = uiState.destination,
                    isCollapsed = uiState.isNavRailCollapsed,
                    todayStats = uiState.todayStats,
                    activeTaskCount = uiState.activeTasks.size,
                    onSelectDestination = actions.onSelectDestination,
                    onToggleCollapse = actions.onToggleNavRail
                )

                // 中央主工作区：顶部 3 胶囊悬浮栏 + 一级页面内容
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    FloatingTopBar(
                        themeMode = uiState.themeMode,
                        pomodoroMode = uiState.pomodoro.mode,
                        isMusicDrawerOpen = uiState.isMusicDrawerOpen,
                        isQuickPlannerOpen = uiState.isQuickPlannerOverlayOpen,
                        isKeepScreenOn = uiState.isKeepScreenOn,
                        activeTaskCount = uiState.activeTasks.size,
                        onToggleTheme = actions.onToggleTheme,
                        onSelectPomodoroMode = actions.onSelectPomodoroMode,
                        onToggleMusicDrawer = actions.onToggleMusicDrawer,
                        onToggleQuickPlanner = actions.onToggleQuickPlanner,
                        onToggleKeepScreenOn = actions.onToggleKeepScreenOn
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = uiState.destination,
                            transitionSpec = {
                                fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                            },
                            label = "workspaceDestinationContent"
                        ) { destination ->
                            when (destination) {
                                WorkspaceDestination.FOCUS_SPACE -> {
                                    // 专注空间：上方大面积留白展示窗景，书桌番茄钟锚定于底部木桌中央
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        DeskPomodoroWidget(
                                            state = uiState.pomodoro,
                                            todayStats = uiState.todayStats,
                                            activeTasks = uiState.activeTasks,
                                            onToggleStartPause = actions.onTogglePomodoroStartPause,
                                            onReset = actions.onResetPomodoro,
                                            onSkipPhase = actions.onSkipPomodoroPhase,
                                            onFinishStopwatchAndRecord = actions.onFinishStopwatchAndRecord,
                                            onSetQuickDuration = actions.onSetQuickTimerDuration,
                                            onSelectActiveTask = actions.onSelectActiveTask,
                                            onEnterPureFullscreen = actions.onEnterPureFullscreen,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                }

                                WorkspaceDestination.PLANNER -> {
                                    PlannerFullView(
                                        activeTasks = uiState.activeTasks,
                                        completedTasks = uiState.completedTasks,
                                        activeFocusTask = uiState.activeFocusTask,
                                        todayStats = uiState.todayStats,
                                        onAddTask = actions.onAddTask,
                                        onUpdateTask = actions.onUpdateTask,
                                        onToggleTaskCompleted = actions.onToggleTaskCompleted,
                                        onDeleteTask = actions.onDeleteTask,
                                        onClearCompletedTasks = actions.onClearCompletedTasks,
                                        onSelectActiveTask = actions.onSelectActiveTask,
                                        onFocusTaskAndOpenSpace = actions.onFocusTaskAndOpenSpace
                                    )
                                }

                                WorkspaceDestination.SETTINGS -> {
                                    SettingsFullView(
                                        preferences = uiState.preferences,
                                        musicState = uiState.musicState,
                                        neteaseState = uiState.neteaseState,
                                        onUpdateFocusMinutes = actions.onUpdateFocusMinutes,
                                        onUpdateShortBreakMinutes = actions.onUpdateShortBreakMinutes,
                                        onUpdateLongBreakMinutes = actions.onUpdateLongBreakMinutes,
                                        onSetEnableSoundAlert = actions.onSetEnableSoundAlert,
                                        onSetEnableVibration = actions.onSetEnableVibration,
                                        onToggleKeepScreenOn = actions.onToggleKeepScreenOn,
                                        onImportMusicFolder = actions.onImportMusicFolder,
                                        onImportSingleMusicFiles = actions.onImportSingleMusicFiles,
                                        onRescanFolders = actions.onRescanFolders,
                                        onRemoveFolder = actions.onRemoveFolder,
                                        onOpenNeteaseQrLogin = actions.onOpenNeteaseQrLogin,
                                        onLogoutNetease = actions.onLogoutNetease,
                                        onUpdateNeteaseQuality = actions.onUpdateNeteaseQuality,
                                        onSetSkipVipPreview = actions.onSetSkipVipPreview,
                                        onApplyNeteasePublicUid = actions.onApplyNeteasePublicUid,
                                        onApplyNeteaseManualCookie = actions.onApplyNeteaseManualCookie
                                    )
                                }
                            }
                        }
                    }
                }

                // 右侧滑入一体化专注音乐台抽屉
                AnimatedVisibility(
                    visible = uiState.isMusicDrawerOpen,
                    enter = fadeIn(tween(240)) +
                        slideInHorizontally(tween(280)) { it / 2 } +
                        expandHorizontally(tween(280), expandFrom = Alignment.End),
                    exit = fadeOut(tween(180)) +
                        slideOutHorizontally(tween(220)) { it / 2 } +
                        shrinkHorizontally(tween(220), shrinkTowards = Alignment.End)
                ) {
                    MusicStationDrawer(
                        musicState = uiState.musicState,
                        whiteNoiseState = uiState.whiteNoiseState,
                        neteaseState = uiState.neteaseState,
                        onClose = actions.onToggleMusicDrawer,
                        onOpenSettings = { actions.onSelectDestination(WorkspaceDestination.SETTINGS) },
                        onSelectMusicSource = actions.onSelectMusicSource,
                        onImportMusicFolder = actions.onImportMusicFolder,
                        onImportSingleMusicFiles = actions.onImportSingleMusicFiles,
                        onSelectFolderFilter = actions.onSelectFolderFilter,
                        onPlayTrack = actions.onPlayTrack,
                        onToggleMusicPlayPause = actions.onToggleMusicPlayPause,
                        onSeekMusic = actions.onSeekMusic,
                        onSkipMusicNext = actions.onSkipMusicNext,
                        onSkipMusicPrevious = actions.onSkipMusicPrevious,
                        onCycleRepeatMode = actions.onCycleRepeatMode,
                        onMusicVolumeChange = actions.onMusicVolumeChange,
                        onToggleWhiteNoise = actions.onToggleWhiteNoise,
                        onWhiteNoiseVolumeChange = actions.onWhiteNoiseVolumeChange,
                        onWhiteNoiseMasterVolumeChange = actions.onWhiteNoiseMasterVolumeChange,
                        onTurnOffAllWhiteNoise = actions.onTurnOffAllWhiteNoise,
                        onOpenNeteaseQrLogin = actions.onOpenNeteaseQrLogin,
                        onSelectNeteasePlaylist = actions.onSelectNeteasePlaylist,
                        onRefreshNeteasePlaylists = actions.onRefreshNeteasePlaylists,
                        onPlayNeteaseTrack = actions.onPlayNeteaseTrack
                    )
                }
            }
        }

        // Layer 3: 顶栏「待办速览」轻量浮层
        AnimatedVisibility(
            visible = !uiState.isPureFullscreen && uiState.isQuickPlannerOverlayOpen,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            QuickPlannerOverlay(
                activeTasks = uiState.activeTasks,
                activeFocusTaskId = uiState.preferences.activeFocusTaskId,
                onAddTask = actions.onAddTask,
                onToggleTaskCompleted = actions.onToggleTaskCompleted,
                onFocusTaskAndOpenSpace = { taskId ->
                    actions.onToggleQuickPlanner()
                    actions.onFocusTaskAndOpenSpace(taskId)
                },
                onOpenFullPlanner = {
                    actions.onToggleQuickPlanner()
                    actions.onSelectDestination(WorkspaceDestination.PLANNER)
                },
                onDismiss = actions.onToggleQuickPlanner
            )
        }

        // Layer 4: 纯净全屏专注覆盖层
        AnimatedVisibility(
            visible = uiState.isPureFullscreen,
            enter = fadeIn(tween(340)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            PureFullscreenOverlay(
                state = uiState.pomodoro,
                todayStats = uiState.todayStats,
                onToggleStartPause = actions.onTogglePomodoroStartPause,
                onExitPureFullscreen = actions.onExitPureFullscreen
            )
        }

        // Layer 5: 非侵入式顶部提示胶囊（自动淡出 / 点击立即关闭）
        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (uiState.isPureFullscreen) 22.dp else 72.dp)
        ) {
            val message = bannerMessage ?: return@AnimatedVisibility
            NoticeBannerPill(
                message = message,
                onDismiss = actions.onDismissNotice
            )
        }

        // Layer 6: 网易云扫码登录弹窗
        if (uiState.neteaseState.isQrDialogOpen) {
            NeteaseQrLoginDialog(
                qrLoginState = uiState.neteaseState.qrLoginState,
                onDismiss = actions.onDismissNeteaseQrLogin,
                onStopPolling = actions.onStopNeteaseQrPolling,
                onRefreshQr = actions.onRefreshNeteaseQrLogin
            )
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
