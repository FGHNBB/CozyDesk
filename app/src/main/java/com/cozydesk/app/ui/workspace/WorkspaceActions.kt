package com.cozydesk.app.ui.workspace

import androidx.compose.runtime.Immutable
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WorkspaceDestination

/**
 * 工作台 UI 回调聚合体，避免 WorkspaceScreen 与 MainActivity 传递数十个散落 lambda。
 */
@Immutable
data class WorkspaceActions(
    // === 导航与布局 ===
    val onSelectDestination: (WorkspaceDestination) -> Unit,
    val onToggleNavRail: () -> Unit,
    val onToggleMusicDrawer: () -> Unit,
    val onToggleQuickPlanner: () -> Unit,
    val onEnterPureFullscreen: () -> Unit,
    val onExitPureFullscreen: () -> Unit,

    // === 主题、场景、自定义壁纸、屏幕与提示 ===
    val onToggleTheme: () -> Unit,
    val onSelectScene: (DeskScene) -> Unit,
    val onPickCustomWallpaper: () -> Unit,
    val onClearCustomWallpaper: () -> Unit,
    val onCustomWallpaperScrimChange: (Float) -> Unit,
    val onCustomWallpaperDarkThemeChange: (Boolean) -> Unit,
    val onSetStaticBackgroundPowerSave: (Boolean) -> Unit,
    val onToggleKeepScreenOn: () -> Unit,
    val onDismissNotice: () -> Unit,

    // === 番茄钟与正计时（Phase 2 完整保留）===
    val onSelectPomodoroMode: (PomodoroMode) -> Unit,
    val onTogglePomodoroStartPause: () -> Unit,
    val onResetPomodoro: () -> Unit,
    val onSkipPomodoroPhase: () -> Unit,
    val onFinishStopwatchAndRecord: () -> Unit,
    val onSetQuickTimerDuration: (minutes: Int, saveAsDefault: Boolean) -> Unit,

    // === 待办计划（Phase 2 完整保留）===
    val onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    val onUpdateTask: (StudyTask) -> Unit,
    val onToggleTaskCompleted: (StudyTask) -> Unit,
    val onDeleteTask: (Long) -> Unit,
    val onClearCompletedTasks: () -> Unit,
    val onSelectActiveTask: (Long?) -> Unit,
    val onFocusTaskAndOpenSpace: (Long) -> Unit,

    // === 工作台设置（Phase 2 保留 + Phase 3 本地音乐目录）===
    val onUpdateFocusMinutes: (Int) -> Unit,
    val onUpdateShortBreakMinutes: (Int) -> Unit,
    val onUpdateLongBreakMinutes: (Int) -> Unit,
    val onSetEnableSoundAlert: (Boolean) -> Unit,
    val onSetEnableVibration: (Boolean) -> Unit,
    val onRescanFolders: () -> Unit,
    val onRemoveFolder: (String) -> Unit,

    // === 专注音乐台（Phase 3 本地 SAF 播放控制）===
    val onSelectMusicSource: (MusicSourceType) -> Unit,
    val onUpdateDefaultMusicSource: (MusicSourceType) -> Unit,
    val onImportMusicFolder: () -> Unit,
    val onImportSingleMusicFiles: () -> Unit,
    val onSelectFolderFilter: (String?) -> Unit,
    val onPlayTrack: (AudioTrack) -> Unit,
    val onDeleteLocalTrack: (AudioTrack) -> Unit,
    val onToggleMusicPlayPause: () -> Unit,
    val onSeekMusic: (Long) -> Unit,
    val onSkipMusicNext: () -> Unit,
    val onSkipMusicPrevious: () -> Unit,
    val onCycleRepeatMode: () -> Unit,
    val onMusicVolumeChange: (Float) -> Unit,

    // === 自然白噪音混音器（Phase 3 6 路独立混音 + 一键切换 + 5 预设槽位）===
    val onToggleWhiteNoise: (WhiteNoiseId) -> Unit,
    val onWhiteNoiseVolumeChange: (WhiteNoiseId, Float) -> Unit,
    val onWhiteNoiseMasterVolumeChange: (Float) -> Unit,
    val onToggleAllWhiteNoise: () -> Unit,
    val onSelectWhiteNoisePreset: (Int) -> Unit,
    val onSaveWhiteNoisePreset: (Int) -> Unit,
    val onClearWhiteNoisePreset: (Int) -> Unit,

    // === 网易云音乐直连（Phase 4）===
    val onOpenNeteaseQrLogin: () -> Unit,
    val onDismissNeteaseQrLogin: () -> Unit,
    val onStopNeteaseQrPolling: () -> Unit,
    val onRefreshNeteaseQrLogin: () -> Unit,
    val onSelectNeteasePlaylist: (Long) -> Unit,
    val onRefreshNeteasePlaylists: () -> Unit,
    val onPlayNeteaseTrack: (AudioTrack) -> Unit,
    val onApplyNeteasePublicUid: (String) -> Unit,
    val onApplyNeteaseManualCookie: (String) -> Unit,
    val onLogoutNetease: () -> Unit,
    val onUpdateNeteaseQuality: (NeteaseQualityLevel) -> Unit,
    val onSetSkipVipPreview: (Boolean) -> Unit,
    val onUpdateLyricStyle: (LyricStyleConfig) -> Unit,

    // === 签到打卡、本地备份与脱敏诊断（Phase 6）===
    val onSaveCheckIn: (CheckInMood, String) -> Unit,
    val onExportBackupJson: () -> Unit,
    val onImportBackupJson: (BackupRestoreMode) -> Unit,
    val onCopyDiagnostics: () -> Unit,
    val onOpenGitHubBugIssue: () -> Unit
)
