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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.workspace.WorkspaceScreen
import com.cozydesk.app.ui.workspace.WorkspaceViewModel

/**
 * 零干扰主入口：横屏沉浸式全屏 + 屏幕常亮实时控制 + Android 13+ 通知权限优雅降级。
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

            fun handlePomodoroToggleStartPause() {
                val isStarting = !uiState.pomodoro.isRunning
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

            CozyDeskTheme(themeMode = uiState.themeMode) {
                WorkspaceScreen(
                    uiState = uiState,
                    onToggleTheme = viewModel::toggleThemeMode,
                    onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                    onToggleMinimalFocus = viewModel::toggleMinimalFocusMode,
                    onToggleCardExpanded = viewModel::toggleCardExpanded,
                    onSetCardVisible = viewModel::setCardVisible,
                    onRestoreAllCards = viewModel::restoreAllCards,
                    onUpdateFocusMinutes = viewModel::updateFocusMinutes,
                    onUpdateShortBreakMinutes = viewModel::updateShortBreakMinutes,
                    onUpdateLongBreakMinutes = viewModel::updateLongBreakMinutes,
                    onSetEnableSoundAlert = viewModel::setEnableSoundAlert,
                    onSetEnableVibration = viewModel::setEnableVibration,
                    onSelectPomodoroMode = viewModel::selectPomodoroMode,
                    onTogglePomodoroStartPause = ::handlePomodoroToggleStartPause,
                    onResetPomodoro = viewModel::resetPomodoro,
                    onSkipPomodoroPhase = viewModel::skipPomodoroPhase,
                    onFinishStopwatchAndRecord = viewModel::finishStopwatchAndRecord,
                    onSetQuickTimerDuration = viewModel::setQuickTimerDuration,
                    onAddTask = viewModel::addTask,
                    onUpdateTask = viewModel::updateTask,
                    onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                    onDeleteTask = viewModel::deleteTask,
                    onClearCompletedTasks = viewModel::clearCompletedTasks,
                    onSelectActiveTask = viewModel::setActiveFocusTask,
                    onClearActiveTask = viewModel::clearActiveFocusTask,
                    onDismissNotice = viewModel::dismissNotice,
                    onSwitchMusicSource = viewModel::switchMusicSource,
                    onToggleMusicPlaying = viewModel::toggleMusicPlaying,
                    onToggleWhiteNoise = viewModel::toggleWhiteNoiseChannel,
                    onWhiteNoiseVolumeChange = viewModel::updateWhiteNoiseVolume
                )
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
