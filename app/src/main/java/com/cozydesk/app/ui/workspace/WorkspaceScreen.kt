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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.WorkspaceDestination
import com.cozydesk.app.ui.checkin.CheckInScreen
import com.cozydesk.app.ui.components.CozyRoomBackground
import com.cozydesk.app.ui.components.LocalBackdropBlurState
import com.cozydesk.app.ui.components.LocalOverlayMenuController
import com.cozydesk.app.ui.components.OverlayMenuHost
import com.cozydesk.app.ui.components.recordBackdrop
import com.cozydesk.app.ui.components.rememberBackdropBlurState
import com.cozydesk.app.ui.components.rememberOverlayMenuController
import com.cozydesk.app.ui.dashboard.DashboardScreen
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.WindowLayoutPolicy
import com.cozydesk.app.ui.workspace.panels.CountdownManagerDialog
import com.cozydesk.app.ui.workspace.panels.DeskNavigationRail
import com.cozydesk.app.ui.workspace.panels.DeskPomodoroWidget
import com.cozydesk.app.ui.workspace.panels.FloatingTopBar
import com.cozydesk.app.ui.workspace.panels.FocusCompanionCard
import com.cozydesk.app.ui.workspace.panels.FocusCountdownPillBar
import com.cozydesk.app.ui.workspace.panels.MusicStationDrawer
import com.cozydesk.app.ui.workspace.panels.NeteaseQrLoginDialog
import com.cozydesk.app.ui.workspace.panels.PlannerFullView
import com.cozydesk.app.ui.workspace.panels.PureFullscreenOverlay
import com.cozydesk.app.ui.workspace.panels.QuickPlannerOverlay
import com.cozydesk.app.ui.workspace.panels.SettingsFullView
import kotlinx.coroutines.delay

/**
 * Phase 5/6 平板大屏 + 分屏三档响应式沉浸式 CozyDesk 主工作台：
 * - `>= 1100.dp`（OPPO Pad 5 Pro 13.8 寸全屏）：左栏、中央书桌、右侧音乐台三栏舒展共存；
 * - `720–1099.dp`（中等横屏/2:1 分屏）：展开右侧音乐台时自动收起左栏避让，保障中央番茄钟清晰舒展；
 * - `< 720.dp` 或高度 `< 580.dp`（窄分屏/小窗）：右侧音乐台转为模态抽屉覆盖，番茄钟切换紧凑圆环与字号防截断。
 */
@Composable
fun WorkspaceScreen(
    uiState: WorkspaceUiState,
    actions: WorkspaceActions,
    modifier: Modifier = Modifier
) {
    val bannerMessage = uiState.bannerMessage
    val backdropBlurState = rememberBackdropBlurState()
    val overlayMenuController = rememberOverlayMenuController()
    LaunchedEffect(bannerMessage) {
        if (bannerMessage != null) {
            delay(3_400L)
            actions.shell.onDismissNotice()
        }
    }
    LaunchedEffect(uiState.isPureFullscreen, uiState.destination) {
        overlayMenuController.dismiss()
    }

    CompositionLocalProvider(
        LocalBackdropBlurState provides backdropBlurState,
        LocalOverlayMenuController provides overlayMenuController
    ) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val isWideScreen = WindowLayoutPolicy.isWideScreen(maxWidth, maxHeight)
            val isCompactWindow = WindowLayoutPolicy.isCompactWindow(maxWidth, maxHeight)
            val useModalMusicDrawer = isCompactWindow
            val effectiveNavRailCollapsed = when {
                isWideScreen -> uiState.isNavRailCollapsed
                maxWidth < WindowLayoutPolicy.COMPACT_MIN_WIDTH -> true
                // 720–1099.dp：打开右侧音乐台时自动折叠左栏，为中央书桌番茄钟留出充裕宽度
                else -> uiState.isNavRailCollapsed || uiState.isMusicDrawerOpen
            }
            val sideDrawerWidth = WindowLayoutPolicy.sideDrawerWidth(maxWidth)
            val outerPadding = if (isCompactWindow) 10.dp else 16.dp
            val columnSpacing = if (isCompactWindow) 10.dp else 14.dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .recordBackdrop(backdropBlurState)
            ) {
                // Layer 1: 全屏多场景 / 自定义壁纸温馨书房背景（保持清晰锐利）
                CozyRoomBackground(
                    scene = uiState.deskScene,
                    themeMode = uiState.themeMode,
                    customWallpaperPath = uiState.preferences.customWallpaperPath,
                    customWallpaperScrimAlpha = uiState.preferences.customWallpaperScrimAlpha
                )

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
                    .padding(outerPadding),
                horizontalArrangement = Arrangement.spacedBy(columnSpacing)
            ) {
                // 左侧可折叠导航栏
                DeskNavigationRail(
                    selectedDestination = uiState.destination,
                    isCollapsed = effectiveNavRailCollapsed,
                    todayStats = uiState.todayStats,
                    activeTaskCount = uiState.activeTasks.size,
                    onSelectDestination = actions.shell.onSelectDestination,
                    onToggleCollapse = actions.shell.onToggleNavRail
                )

                // 中央主工作区：顶部 3 胶囊悬浮栏 + 一级页面内容
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    FloatingTopBar(
                        currentScene = uiState.deskScene,
                        hasCustomWallpaper = !uiState.preferences.customWallpaperPath.isNullOrBlank(),
                        customWallpaperScrimAlpha = uiState.preferences.customWallpaperScrimAlpha,
                        customWallpaperUseDarkTheme = uiState.preferences.customWallpaperUseDarkTheme,
                        pomodoroMode = uiState.pomodoro.mode,
                        isMusicDrawerOpen = uiState.isMusicDrawerOpen,
                        isQuickPlannerOpen = uiState.isQuickPlannerOverlayOpen,
                        isKeepScreenOn = uiState.isKeepScreenOn,
                        activeTaskCount = uiState.activeTasks.size,
                        onSelectScene = actions.shell.onSelectScene,
                        onPickCustomWallpaper = actions.shell.onPickCustomWallpaper,
                        onCustomWallpaperScrimChange = actions.shell.onCustomWallpaperScrimChange,
                        onCustomWallpaperDarkThemeChange = actions.shell.onCustomWallpaperDarkThemeChange,
                        onSelectPomodoroMode = actions.pomodoro.onSelectPomodoroMode,
                        onToggleMusicDrawer = actions.shell.onToggleMusicDrawer,
                        onToggleQuickPlanner = actions.shell.onToggleQuickPlanner,
                        onToggleKeepScreenOn = actions.shell.onToggleKeepScreenOn
                    )

                    Spacer(modifier = Modifier.height(if (isCompactWindow) 8.dp else 12.dp))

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
                                    // 专注空间：顶部番茄钟横幅 + 同宽同风格倒数日卡片 + 同宽可折叠「杂念速记 / 草稿纸」卡片
                                    BoxWithConstraints(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        val focusBannerMaxWidth =
                                            WindowLayoutPolicy.focusBannerMaxWidth(maxWidth)

                                        Column(
                                            modifier = Modifier
                                                .widthIn(max = focusBannerMaxWidth)
                                                .fillMaxWidth()
                                                .fillMaxHeight(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(if (isCompactWindow) 8.dp else 10.dp)
                                        ) {
                                            DeskPomodoroWidget(
                                                state = uiState.pomodoro,
                                                todayStats = uiState.todayStats,
                                                activeTasks = uiState.activeTasks,
                                                compactLayout = isCompactWindow,
                                                pomodoroActions = actions.pomodoro,
                                                taskActions = actions.tasks,
                                                onEnterPureFullscreen = actions.shell.onEnterPureFullscreen,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            if (uiState.preferences.showFocusCountdownPill) {
                                                FocusCountdownPillBar(
                                                    pill = uiState.companion.focusCountdownPill,
                                                    compactLayout = isCompactWindow,
                                                    onOpenManager = actions.companion.onOpenCountdownManager,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }

                                            FocusCompanionCard(
                                                state = uiState.companion,
                                                actions = actions.companion,
                                                compactLayout = isCompactWindow,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f, fill = false)
                                            )
                                        }
                                    }
                                }

                                WorkspaceDestination.DASHBOARD -> {
                                    DashboardScreen(
                                        checkInStats = uiState.checkInStats,
                                        todayCheckIn = uiState.todayCheckIn,
                                        todayStats = uiState.todayStats,
                                        weeklyFocusMinutes = uiState.weeklyFocusMinutes,
                                        activeTasks = uiState.activeTasks,
                                        completedTasksCount = uiState.completedTasks.size,
                                        pomodoroState = uiState.pomodoro,
                                        activeFocusTask = uiState.activeFocusTask,
                                        countdownEvents = uiState.companion.countdownEvents,
                                        todayEpochDay = uiState.companion.todayEpochDay,
                                        onOpenCountdownManager = actions.companion.onOpenCountdownManager,
                                        dailyFocusGoalMinutes = uiState.preferences.dailyFocusGoalMinutes,
                                        weeklyFocusGoalMinutes = uiState.preferences.weeklyFocusGoalMinutes,
                                        onUpdateDailyFocusGoalMinutes = actions.pomodoro.onUpdateDailyFocusGoalMinutes,
                                        onUpdateWeeklyFocusGoalMinutes = actions.pomodoro.onUpdateWeeklyFocusGoalMinutes,
                                        onNavigateToCheckIn = {
                                            actions.shell.onSelectDestination(WorkspaceDestination.CHECK_IN)
                                        },
                                        onNavigateToFocusSpace = {
                                            actions.shell.onSelectDestination(WorkspaceDestination.FOCUS_SPACE)
                                        },
                                        onNavigateToPlanner = {
                                            actions.shell.onSelectDestination(WorkspaceDestination.PLANNER)
                                        },
                                        onToggleTaskCompleted = actions.tasks.onToggleTaskCompleted,
                                        onFocusTaskAndOpenSpace = actions.tasks.onFocusTaskAndOpenSpace,
                                        onToggleTimerStartPause = actions.pomodoro.onTogglePomodoroStartPause,
                                        onEnterPureFullscreen = actions.shell.onEnterPureFullscreen
                                    )
                                }

                                WorkspaceDestination.PLANNER -> {
                                    PlannerFullView(
                                        activeTasks = uiState.activeTasks,
                                        completedTasks = uiState.completedTasks,
                                        activeFocusTask = uiState.activeFocusTask,
                                        todayStats = uiState.todayStats,
                                        todayEpochDay = uiState.todayEpochDay,
                                        onAddTask = actions.tasks.onAddTask,
                                        onAddRecurringTask = actions.tasks.onAddRecurringTask,
                                        onUpdateTask = actions.tasks.onUpdateTask,
                                        onToggleTaskCompleted = actions.tasks.onToggleTaskCompleted,
                                        onToggleTaskPinned = actions.tasks.onToggleTaskPinned,
                                        onMoveTaskUp = actions.tasks.onMoveTaskUp,
                                        onMoveTaskDown = actions.tasks.onMoveTaskDown,
                                        onDeleteTask = actions.tasks.onDeleteTask,
                                        onClearCompletedTasks = actions.tasks.onClearCompletedTasks,
                                        onSelectActiveTask = actions.tasks.onSelectActiveTask,
                                        onFocusTaskAndOpenSpace = actions.tasks.onFocusTaskAndOpenSpace
                                    )
                                }

                                WorkspaceDestination.CHECK_IN -> {
                                    CheckInScreen(
                                        stats = uiState.checkInStats,
                                        todayCheckIn = uiState.todayCheckIn,
                                        allCheckIns = uiState.allCheckIns,
                                        heatmapCells = uiState.heatmapCells,
                                        recentRecords = uiState.recentCheckIns,
                                        onSaveCheckIn = actions.insightsBackup.onSaveCheckIn,
                                        focusSessions = uiState.focusSessions,
                                        tasks = uiState.tasks,
                                        todayFocusMinutes = uiState.todayStats.totalFocusMinutes,
                                        weeklyFocusMinutes = uiState.weeklyFocusMinutes,
                                        dailyFocusGoalMinutes = uiState.preferences.dailyFocusGoalMinutes,
                                        weeklyFocusGoalMinutes = uiState.preferences.weeklyFocusGoalMinutes,
                                        todayEpochDay = uiState.todayEpochDay,
                                        onNavigateToFocusSpace = {
                                            actions.shell.onSelectDestination(WorkspaceDestination.FOCUS_SPACE)
                                        },
                                        onUpdateDailyFocusGoalMinutes = actions.pomodoro.onUpdateDailyFocusGoalMinutes,
                                        onUpdateWeeklyFocusGoalMinutes = actions.pomodoro.onUpdateWeeklyFocusGoalMinutes
                                    )
                                }

                                WorkspaceDestination.SETTINGS -> {
                                    SettingsFullView(
                                        preferences = uiState.preferences,
                                        musicState = uiState.musicState,
                                        neteaseState = uiState.neteaseState,
                                        isBackupBusy = uiState.isBackupBusy,
                                        backupStatusMessage = uiState.backupStatusMessage,
                                        pendingNoteConflictMerge = uiState.pendingNoteConflictMerge,
                                        shellActions = actions.shell,
                                        pomodoroActions = actions.pomodoro,
                                        musicActions = actions.music,
                                        neteaseActions = actions.netease,
                                        insightsBackupActions = actions.insightsBackup,
                                        audioLinkageActions = actions.audioLinkage,
                                        companionActions = actions.companion
                                    )
                                }
                            }
                        }
                    }
                }

                // 右侧常驻滑入抽屉（>= 720.dp 且高度 >= 580.dp）
                if (!useModalMusicDrawer) {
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
                            whiteNoisePresets = uiState.preferences.whiteNoisePresets,
                            activeWhiteNoisePresetSlot = uiState.preferences.activeWhiteNoisePresetSlot,
                            lastWhiteNoiseToggleSnapshot = uiState.preferences.lastWhiteNoiseToggleSnapshot,
                            musicActions = actions.music,
                            whiteNoiseActions = actions.whiteNoise,
                            neteaseActions = actions.netease,
                            onClose = actions.shell.onToggleMusicDrawer,
                            onOpenSettings = {
                                actions.shell.onSelectDestination(WorkspaceDestination.SETTINGS)
                            },
                            sleepTimerState = uiState.sleepTimerState,
                            sleepTimerActions = actions.sleepTimer,
                            modifier = Modifier.width(sideDrawerWidth)
                        )
                    }
                }
            }
        }
        }

        // Layer 2.5: 窄屏/分屏模式下的右侧模态专注音乐台抽屉（不挤压中央番茄钟）
        if (useModalMusicDrawer) {
            AnimatedVisibility(
                visible = !uiState.isPureFullscreen && uiState.isMusicDrawerOpen,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 半透暖咖遮罩（严禁纯黑），点击背景关闭抽屉
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1A1410).copy(alpha = 0.42f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = actions.shell.onToggleMusicDrawer
                            )
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(outerPadding)
                    ) {
                        MusicStationDrawer(
                            musicState = uiState.musicState,
                            whiteNoiseState = uiState.whiteNoiseState,
                            neteaseState = uiState.neteaseState,
                            whiteNoisePresets = uiState.preferences.whiteNoisePresets,
                            activeWhiteNoisePresetSlot = uiState.preferences.activeWhiteNoisePresetSlot,
                            lastWhiteNoiseToggleSnapshot = uiState.preferences.lastWhiteNoiseToggleSnapshot,
                            musicActions = actions.music,
                            whiteNoiseActions = actions.whiteNoise,
                            neteaseActions = actions.netease,
                            onClose = actions.shell.onToggleMusicDrawer,
                            onOpenSettings = {
                                actions.shell.onToggleMusicDrawer()
                                actions.shell.onSelectDestination(WorkspaceDestination.SETTINGS)
                            },
                            sleepTimerState = uiState.sleepTimerState,
                            sleepTimerActions = actions.sleepTimer,
                            modifier = Modifier.width(sideDrawerWidth)
                        )
                    }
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
                todayEpochDay = uiState.todayEpochDay,
                onAddTask = actions.tasks.onAddTask,
                onAddRecurringTask = actions.tasks.onAddRecurringTask,
                onToggleTaskCompleted = actions.tasks.onToggleTaskCompleted,
                onFocusTaskAndOpenSpace = { taskId ->
                    actions.shell.onToggleQuickPlanner()
                    actions.tasks.onFocusTaskAndOpenSpace(taskId)
                },
                onOpenFullPlanner = {
                    actions.shell.onToggleQuickPlanner()
                    actions.shell.onSelectDestination(WorkspaceDestination.PLANNER)
                },
                onDismiss = actions.shell.onToggleQuickPlanner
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
                musicState = uiState.musicState,
                currentLyrics = uiState.currentLyrics,
                isLoadingLyrics = uiState.isLoadingLyrics,
                lyricsErrorMessage = uiState.lyricsErrorMessage,
                lyricStyle = uiState.preferences.lyricStyle,
                onUpdateLyricStyle = actions.netease::updateLyricStyle,
                onToggleStartPause = actions.pomodoro.onTogglePomodoroStartPause,
                onExitPureFullscreen = actions.shell.onExitPureFullscreen
            )
        }

        // Layer 4.5: 同窗口毛玻璃二级下拉菜单宿主（场景选择 / 白噪音预设等）
        OverlayMenuHost(controller = overlayMenuController)

        // Layer 5: 非侵入式顶部提示胶囊（专注空间自动避让顶部番茄钟横幅，自动淡出 / 点击立即关闭）
        val estimatedCentralWidth = maxWidth - (outerPadding * 2) -
            (if (effectiveNavRailCollapsed) WindowLayoutPolicy.RAIL_COLLAPSED_WIDTH else WindowLayoutPolicy.RAIL_EXPANDED_WIDTH) -
            columnSpacing -
            (if (!useModalMusicDrawer && uiState.isMusicDrawerOpen) sideDrawerWidth + columnSpacing else 0.dp)
        val noticeTopPadding = when {
            uiState.isPureFullscreen -> 22.dp
            uiState.destination == WorkspaceDestination.FOCUS_SPACE -> {
                val topBarBottom = outerPadding + 44.dp + if (isCompactWindow) 8.dp else 12.dp
                val estimatedBannerHeight = WindowLayoutPolicy.estimatedPomodoroBannerHeight(estimatedCentralWidth)
                topBarBottom + estimatedBannerHeight + 10.dp
            }
            else -> 72.dp
        }
        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = noticeTopPadding)
        ) {
            val message = bannerMessage ?: return@AnimatedVisibility
            NoticeBannerPill(
                message = message,
                onDismiss = actions.shell.onDismissNotice
            )
        }

        // Layer 6: 网易云扫码登录弹窗
        if (uiState.neteaseState.isQrDialogOpen) {
            NeteaseQrLoginDialog(
                qrLoginState = uiState.neteaseState.qrLoginState,
                onDismiss = actions.netease::dismissQrLogin,
                onStopPolling = actions.netease::stopQrPolling,
                onRefreshQr = actions.netease::refreshQrLogin
            )
        }

        // Layer 6.5: 备考 / 重要节点倒数日管理弹窗
        if (uiState.companion.isCountdownManagerOpen) {
            CountdownManagerDialog(
                events = uiState.companion.countdownEvents,
                todayEpochDay = uiState.companion.todayEpochDay,
                onAddEvent = actions.companion.onAddCountdown,
                onUpdateEvent = actions.companion.onUpdateCountdown,
                onDeleteEvent = actions.companion.onDeleteCountdown,
                onToggleFocus = actions.companion.onToggleFocusCountdown,
                onDismiss = actions.companion.onDismissCountdownManager
            )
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
    DeskSurface(
        onClick = onDismiss,
        shape = RoundedCornerShape(18.dp),
        color = deskColors.surfaceCardElevated,
        border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.55f))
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
