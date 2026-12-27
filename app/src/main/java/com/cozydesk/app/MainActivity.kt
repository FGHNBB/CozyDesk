package com.cozydesk.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.components.rememberDeskMotionConfig
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.workspace.WorkspaceActions
import com.cozydesk.app.ui.workspace.WorkspaceScreen
import com.cozydesk.app.ui.workspace.WorkspaceViewModel

/**
 * 零干扰主入口：横屏沉浸式全屏 + 屏幕常亮实时控制 + Android 13+ 通知权限优雅降级 + SAF 本地音乐目录/单曲导入。
 */
class MainActivity : ComponentActivity() {

    private val viewModel: WorkspaceViewModel by viewModels {
        WorkspaceViewModel.Factory((application as CozyDeskApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyEdgeToEdge(isNight = false)
        enterImmersiveMode()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var hasRequestedNotifPermission by rememberSaveable { mutableStateOf(false) }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                // 无论用户同意或拒绝，都不阻断计时，且绝不崩溃
                viewModel.togglePomodoroStartPause()
                if (!granted) {
                    viewModel.showNotice("未授予通知权限，应用内仍可精准计时")
                }
            }

            val folderPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    viewModel.importMusicFolder(uri)
                }
            }

            val singleAudioPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.importSingleMusicFiles(uris)
                }
            }

            val wallpaperPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importCustomWallpaper(uri)
                }
            }

            fun handlePomodoroToggleStartPause() {
                val isStarting = !viewModel.uiState.value.pomodoro.isRunning
                val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED

                if (isStarting && needsRuntimePermission && !hasRequestedNotifPermission) {
                    hasRequestedNotifPermission = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.togglePomodoroStartPause()
                }
            }

            fun launchFolderPicker() {
                runCatching {
                    folderPickerLauncher.launch(null)
                }.onFailure {
                    viewModel.showNotice("无法打开系统文件夹选择器")
                }
            }

            fun launchSingleAudioPicker() {
                runCatching {
                    singleAudioPickerLauncher.launch(arrayOf("audio/*"))
                }.onFailure {
                    viewModel.showNotice("无法打开系统音频文件选择器")
                }
            }

            fun launchWallpaperPicker() {
                runCatching {
                    wallpaperPickerLauncher.launch(arrayOf("image/*"))
                }.onFailure {
                    viewModel.showNotice("无法打开系统图片选择器")
                }
            }

            val actions = remember(
                viewModel,
                notificationPermissionLauncher,
                folderPickerLauncher,
                singleAudioPickerLauncher,
                wallpaperPickerLauncher
            ) {
                WorkspaceActions(
                    // 导航与布局
                    onSelectDestination = viewModel::selectDestination,
                    onToggleNavRail = viewModel::toggleNavRail,
                    onToggleMusicDrawer = viewModel::toggleMusicDrawer,
                    onToggleQuickPlanner = viewModel::toggleQuickPlanner,
                    onEnterPureFullscreen = viewModel::enterPureFullscreen,
                    onExitPureFullscreen = viewModel::exitPureFullscreen,
                    // 主题、场景、自定义壁纸、屏幕与提示
                    onToggleTheme = viewModel::toggleThemeMode,
                    onSelectScene = viewModel::selectScene,
                    onPickCustomWallpaper = ::launchWallpaperPicker,
                    onClearCustomWallpaper = viewModel::clearCustomWallpaper,
                    onCustomWallpaperScrimChange = viewModel::setCustomWallpaperScrimAlpha,
                    onCustomWallpaperDarkThemeChange = viewModel::setCustomWallpaperUseDarkTheme,
                    onSetStaticBackgroundPowerSave = viewModel::setStaticBackgroundPowerSave,
                    onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                    onDismissNotice = viewModel::dismissNotice,
                    // 番茄钟与正计时
                    onSelectPomodoroMode = viewModel::selectPomodoroMode,
                    onTogglePomodoroStartPause = ::handlePomodoroToggleStartPause,
                    onResetPomodoro = viewModel::resetPomodoro,
                    onSkipPomodoroPhase = viewModel::skipPomodoroPhase,
                    onFinishStopwatchAndRecord = viewModel::finishStopwatchAndRecord,
                    onSetQuickTimerDuration = viewModel::setQuickTimerDuration,
                    // 待办计划
                    onAddTask = viewModel::addTask,
                    onUpdateTask = viewModel::updateTask,
                    onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                    onDeleteTask = viewModel::deleteTask,
                    onClearCompletedTasks = viewModel::clearCompletedTasks,
                    onSelectActiveTask = viewModel::setActiveFocusTask,
                    onFocusTaskAndOpenSpace = viewModel::focusTaskAndOpenSpace,
                    // 工作台设置
                    onUpdateFocusMinutes = viewModel::updateFocusMinutes,
                    onUpdateShortBreakMinutes = viewModel::updateShortBreakMinutes,
                    onUpdateLongBreakMinutes = viewModel::updateLongBreakMinutes,
                    onSetEnableSoundAlert = viewModel::setEnableSoundAlert,
                    onSetEnableVibration = viewModel::setEnableVibration,
                    onRescanFolders = viewModel::rescanFolders,
                    onRemoveFolder = viewModel::removeFolder,
                    // 专注音乐台
                    onSelectMusicSource = viewModel::selectMusicSource,
                    onImportMusicFolder = ::launchFolderPicker,
                    onImportSingleMusicFiles = ::launchSingleAudioPicker,
                    onSelectFolderFilter = viewModel::selectFolderFilter,
                    onPlayTrack = viewModel::playTrack,
                    onToggleMusicPlayPause = viewModel::toggleMusicPlayPause,
                    onSeekMusic = viewModel::seekMusic,
                    onSkipMusicNext = viewModel::skipMusicNext,
                    onSkipMusicPrevious = viewModel::skipMusicPrevious,
                    onCycleRepeatMode = viewModel::cycleRepeatMode,
                    onMusicVolumeChange = viewModel::setMusicVolume,
                    // 自然白噪音混音器
                    onToggleWhiteNoise = viewModel::toggleWhiteNoise,
                    onWhiteNoiseVolumeChange = viewModel::setWhiteNoiseVolume,
                    onWhiteNoiseMasterVolumeChange = viewModel::setWhiteNoiseMasterVolume,
                    onTurnOffAllWhiteNoise = viewModel::turnOffAllWhiteNoise,
                    // 网易云音乐直连
                    onOpenNeteaseQrLogin = viewModel::openNeteaseQrLogin,
                    onDismissNeteaseQrLogin = viewModel::dismissNeteaseQrLogin,
                    onStopNeteaseQrPolling = viewModel::stopNeteaseQrPolling,
                    onRefreshNeteaseQrLogin = viewModel::refreshNeteaseQrLogin,
                    onSelectNeteasePlaylist = viewModel::selectNeteasePlaylist,
                    onRefreshNeteasePlaylists = viewModel::refreshNeteasePlaylists,
                    onPlayNeteaseTrack = viewModel::playNeteaseTrack,
                    onApplyNeteasePublicUid = viewModel::applyNeteasePublicUid,
                    onApplyNeteaseManualCookie = viewModel::applyNeteaseManualCookie,
                    onLogoutNetease = viewModel::logoutNetease,
                    onUpdateNeteaseQuality = viewModel::updateNeteaseQuality,
                    onSetSkipVipPreview = viewModel::setSkipVipPreview
                )
            }

            LaunchedEffect(uiState.themeMode) {
                applyEdgeToEdge(isNight = uiState.themeMode == ThemeMode.NIGHT)
                enterImmersiveMode()
            }

            DisposableEffect(uiState.isKeepScreenOn) {
                if (uiState.isKeepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val motionConfig = rememberDeskMotionConfig(
                staticBackgroundPowerSave = uiState.preferences.staticBackgroundPowerSave
            )

            CompositionLocalProvider(LocalDeskMotionConfig provides motionConfig) {
                CozyDeskTheme(themeMode = uiState.themeMode) {
                    WorkspaceScreen(
                        uiState = uiState,
                        actions = actions
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enterImmersiveMode()
        }
    }

    private fun applyEdgeToEdge(isNight: Boolean) {
        val barStyle = if (isNight) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
    }

    /**
     * 隐藏系统状态栏与导航栏，支持边缘滑动临时呼出后自动回落。
     */
    private fun enterImmersiveMode() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
