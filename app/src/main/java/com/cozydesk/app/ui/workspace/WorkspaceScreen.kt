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
            actions.onDismissNotice()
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
            val isWideScreen = maxWidth >= 1100.dp && maxHeight >= 580.dp
            val isCompactWindow = maxWidth < 720.dp || maxHeight < 580.dp
            val useModalMusicDrawer = isCompactWindow
            val effectiveNavRailCollapsed = when {
                isWideScreen -> uiState.isNavRailCollapsed
                maxWidth < 720.dp -> true
                // 720–1099.dp：打开右侧音乐台时自动折叠左栏，为中央书桌番茄钟留出充裕宽度
                else -> uiState.isNavRailCollapsed || uiState.isMusicDrawerOpen
            }
            val sideDrawerWidth = when {
                maxWidth >= 1100.dp -> 368.dp
                maxWidth >= 720.dp -> 340.dp
                else -> (maxWidth - 28.dp).coerceIn(290.dp, 368.dp)
            }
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
                        currentScene = uiState.deskScene,
                        hasCustomWallpaper = !uiState.preferences.customWallpaperPath.isNullOrBlank(),
                        customWallpaperScrimAlpha = uiState.preferences.customWallpaperScrimAlpha,
                        customWallpaperUseDarkTheme = uiState.preferences.customWallpaperUseDarkTheme,
                        pomodoroMode = uiState.pomodoro.mode,
                        isMusicDrawerOpen = uiState.isMusicDrawerOpen,
                        isQuickPlannerOpen = uiState.isQuickPlannerOverlayOpen,
                        isKeepScreenOn = uiState.isKeepScreenOn,
                        activeTaskCount = uiState.activeTasks.size,
                        onSelectScene = actions.onSelectScene,
                        onPickCustomWallpaper = actions.onPickCustomWallpaper,
                        onCustomWallpaperScrimChange = actions.onCustomWallpaperScrimChange,
                        onCustomWallpaperDarkThemeChange = actions.onCustomWallpaperDarkThemeChange,
                        onSelectPomodoroMode = actions.onSelectPomodoroMode,
                        onToggleMusicDrawer = actions.onToggleMusicDrawer,
                        onToggleQuickPlanner = actions.onToggleQuickPlanner,
                        onToggleKeepScreenOn = actions.onToggleKeepScreenOn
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
                                    // 专注空间：番茄钟横幅置顶居中紧随顶栏之下，将下方书房窗景与木桌完整留白展现
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        DeskPomodoroWidget(
                                            state = uiState.pomodoro,
                                            todayStats = uiState.todayStats,
                                            activeTasks = uiState.activeTasks,
                                            compactLayout = isCompactWindow,
                                            onToggleStartPause = actions.onTogglePomodoroStartPause,
                                            onReset = actions.onResetPomodoro,
                                            onSkipPhase = actions.onSkipPomodoroPhase,
                                            onFinishStopwatchAndRecord = actions.onFinishStopwatchAndRecord,
                                            onSetQuickDuration = actions.onSetQuickTimerDuration,
                                            onSelectActiveTask = actions.onSelectActiveTask,
                                            onEnterPureFullscreen = actions.onEnterPureFullscreen
                                        )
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
                                        onNavigateToCheckIn = {
                                            actions.onSelectDestination(WorkspaceDestination.CHECK_IN)
                                        },
                                        onNavigateToFocusSpace = {
                                            actions.onSelectDestination(WorkspaceDestination.FOCUS_SPACE)
                                        },
                                        onNavigateToPlanner = {
                                            actions.onSelectDestination(WorkspaceDestination.PLANNER)
                                        },
                                        onToggleTaskCompleted = actions.onToggleTaskCompleted,
                                        onFocusTaskAndOpenSpace = actions.onFocusTaskAndOpenSpace,
                                        onToggleTimerStartPause = actions.onTogglePomodoroStartPause,
                                        onEnterPureFullscreen = actions.onEnterPureFullscreen
                                    )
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

                                WorkspaceDestination.CHECK_IN -> {
                                    CheckInScreen(
                                        stats = uiState.checkInStats,
                                        todayCheckIn = uiState.todayCheckIn,
                                        allCheckIns = uiState.allCheckIns,
                                        heatmapCells = uiState.heatmapCells,
                                        recentRecords = uiState.recentCheckIns,
                                        onSaveCheckIn = actions.onSaveCheckIn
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
                                        onSelectScene = actions.onSelectScene,
                                        onPickCustomWallpaper = actions.onPickCustomWallpaper,
                                        onClearCustomWallpaper = actions.onClearCustomWallpaper,
                                        onCustomWallpaperScrimChange = actions.onCustomWallpaperScrimChange,
                                        onCustomWallpaperDarkThemeChange = actions.onCustomWallpaperDarkThemeChange,
                                        onSetStaticBackgroundPowerSave = actions.onSetStaticBackgroundPowerSave,
                                        onUpdateDefaultMusicSource = actions.onUpdateDefaultMusicSource,
                                        onImportMusicFolder = actions.onImportMusicFolder,
                                        onImportSingleMusicFiles = actions.onImportSingleMusicFiles,
                                        onRescanFolders = actions.onRescanFolders,
                                        onRemoveFolder = actions.onRemoveFolder,
                                        onOpenNeteaseQrLogin = actions.onOpenNeteaseQrLogin,
                                        onLogoutNetease = actions.onLogoutNetease,
                                        onUpdateNeteaseQuality = actions.onUpdateNeteaseQuality,
                                        onSetSkipVipPreview = actions.onSetSkipVipPreview,
                                        onApplyNeteasePublicUid = actions.onApplyNeteasePublicUid,
                                        onApplyNeteaseManualCookie = actions.onApplyNeteaseManualCookie,
                                        isBackupBusy = uiState.isBackupBusy,
                                        backupStatusMessage = uiState.backupStatusMessage,
                                        onExportBackupJson = actions.onExportBackupJson,
                                        onImportBackupJson = actions.onImportBackupJson,
                                        onCopyDiagnostics = actions.onCopyDiagnostics,
                                        onOpenGitHubBugIssue = actions.onOpenGitHubBugIssue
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
                            onClose = actions.onToggleMusicDrawer,
                            onOpenSettings = { actions.onSelectDestination(WorkspaceDestination.SETTINGS) },
                            onSelectMusicSource = actions.onSelectMusicSource,
                            onImportMusicFolder = actions.onImportMusicFolder,
                            onImportSingleMusicFiles = actions.onImportSingleMusicFiles,
                            onSelectFolderFilter = actions.onSelectFolderFilter,
                            onPlayTrack = actions.onPlayTrack,
                            onDeleteLocalTrack = actions.onDeleteLocalTrack,
                            onToggleMusicPlayPause = actions.onToggleMusicPlayPause,
                            onSeekMusic = actions.onSeekMusic,
                            onSkipMusicNext = actions.onSkipMusicNext,
                            onSkipMusicPrevious = actions.onSkipMusicPrevious,
                            onCycleRepeatMode = actions.onCycleRepeatMode,
                            onMusicVolumeChange = actions.onMusicVolumeChange,
                            onToggleWhiteNoise = actions.onToggleWhiteNoise,
                            onWhiteNoiseVolumeChange = actions.onWhiteNoiseVolumeChange,
                            onWhiteNoiseMasterVolumeChange = actions.onWhiteNoiseMasterVolumeChange,
                            onToggleAllWhiteNoise = actions.onToggleAllWhiteNoise,
                            whiteNoisePresets = uiState.preferences.whiteNoisePresets,
                            activeWhiteNoisePresetSlot = uiState.preferences.activeWhiteNoisePresetSlot,
                            lastWhiteNoiseToggleSnapshot = uiState.preferences.lastWhiteNoiseToggleSnapshot,
                            onSelectWhiteNoisePreset = actions.onSelectWhiteNoisePreset,
                            onSaveWhiteNoisePreset = actions.onSaveWhiteNoisePreset,
                            onClearWhiteNoisePreset = actions.onClearWhiteNoisePreset,
                            onOpenNeteaseQrLogin = actions.onOpenNeteaseQrLogin,
                            onSelectNeteasePlaylist = actions.onSelectNeteasePlaylist,
                            onRefreshNeteasePlaylists = actions.onRefreshNeteasePlaylists,
                            onPlayNeteaseTrack = actions.onPlayNeteaseTrack,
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
                                onClick = actions.onToggleMusicDrawer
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
                            onClose = actions.onToggleMusicDrawer,
                            onOpenSettings = {
                                actions.onToggleMusicDrawer()
                                actions.onSelectDestination(WorkspaceDestination.SETTINGS)
                            },
                            onSelectMusicSource = actions.onSelectMusicSource,
                            onImportMusicFolder = actions.onImportMusicFolder,
                            onImportSingleMusicFiles = actions.onImportSingleMusicFiles,
                            onSelectFolderFilter = actions.onSelectFolderFilter,
                            onPlayTrack = actions.onPlayTrack,
                            onDeleteLocalTrack = actions.onDeleteLocalTrack,
                            onToggleMusicPlayPause = actions.onToggleMusicPlayPause,
                            onSeekMusic = actions.onSeekMusic,
                            onSkipMusicNext = actions.onSkipMusicNext,
                            onSkipMusicPrevious = actions.onSkipMusicPrevious,
                            onCycleRepeatMode = actions.onCycleRepeatMode,
                            onMusicVolumeChange = actions.onMusicVolumeChange,
                            onToggleWhiteNoise = actions.onToggleWhiteNoise,
                            onWhiteNoiseVolumeChange = actions.onWhiteNoiseVolumeChange,
                            onWhiteNoiseMasterVolumeChange = actions.onWhiteNoiseMasterVolumeChange,
                            onToggleAllWhiteNoise = actions.onToggleAllWhiteNoise,
                            whiteNoisePresets = uiState.preferences.whiteNoisePresets,
                            activeWhiteNoisePresetSlot = uiState.preferences.activeWhiteNoisePresetSlot,
                            lastWhiteNoiseToggleSnapshot = uiState.preferences.lastWhiteNoiseToggleSnapshot,
                            onSelectWhiteNoisePreset = actions.onSelectWhiteNoisePreset,
                            onSaveWhiteNoisePreset = actions.onSaveWhiteNoisePreset,
                            onClearWhiteNoisePreset = actions.onClearWhiteNoisePreset,
                            onOpenNeteaseQrLogin = actions.onOpenNeteaseQrLogin,
                            onSelectNeteasePlaylist = actions.onSelectNeteasePlaylist,
                            onRefreshNeteasePlaylists = actions.onRefreshNeteasePlaylists,
                            onPlayNeteaseTrack = actions.onPlayNeteaseTrack,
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
                musicState = uiState.musicState,
                currentLyrics = uiState.currentLyrics,
                isLoadingLyrics = uiState.isLoadingLyrics,
                lyricsErrorMessage = uiState.lyricsErrorMessage,
                lyricStyle = uiState.preferences.lyricStyle,
                onUpdateLyricStyle = actions.onUpdateLyricStyle,
                onToggleStartPause = actions.onTogglePomodoroStartPause,
                onExitPureFullscreen = actions.onExitPureFullscreen
            )
        }

        // Layer 4.5: 同窗口毛玻璃二级下拉菜单宿主（场景选择 / 白噪音预设等）
        OverlayMenuHost(controller = overlayMenuController)

        // Layer 5: 非侵入式顶部提示胶囊（专注空间自动避让顶部番茄钟横幅，自动淡出 / 点击立即关闭）
        val estimatedCentralWidth = maxWidth - (outerPadding * 2) -
            (if (effectiveNavRailCollapsed) 52.dp else 180.dp) - columnSpacing -
            (if (!useModalMusicDrawer && uiState.isMusicDrawerOpen) sideDrawerWidth + columnSpacing else 0.dp)
        val noticeTopPadding = when {
            uiState.isPureFullscreen -> 22.dp
            uiState.destination == WorkspaceDestination.FOCUS_SPACE -> {
                val topBarBottom = outerPadding + 44.dp + if (isCompactWindow) 8.dp else 12.dp
                val estimatedBannerHeight = when {
                    estimatedCentralWidth >= 700.dp -> 78.dp
                    estimatedCentralWidth >= 600.dp -> 96.dp
                    estimatedCentralWidth >= 360.dp -> 114.dp
                    else -> 142.dp
                }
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
        shadowElevation = 0.dp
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
