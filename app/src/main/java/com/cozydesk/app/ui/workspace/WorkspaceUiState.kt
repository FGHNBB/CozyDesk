package com.cozydesk.app.ui.workspace

import com.cozydesk.app.core.audio.SleepTimerState
import com.cozydesk.app.data.repository.PendingNoteConflictMerge
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.DeskCompanionUiState
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.FocusSessionRecord
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.RecentCheckInRecord
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.domain.model.WorkspaceDestination

/**
 * CozyDesk 沉浸式书桌主界面单一可信状态树 (UDF)。
 */
data class WorkspaceUiState(
    val preferences: UserPreferences = UserPreferences(),
    val destination: WorkspaceDestination = WorkspaceDestination.DEFAULT,
    val isPureFullscreen: Boolean = false,
    val isQuickPlannerOverlayOpen: Boolean = false,
    val pomodoro: PomodoroTimerState = PomodoroTimerState(),
    val todayStats: TodayFocusStats = TodayFocusStats(),
    val tasks: List<StudyTask> = emptyList(),
    val musicState: MusicPlayerState = MusicPlayerState(),
    val whiteNoiseState: WhiteNoiseState = WhiteNoiseState(),
    val neteaseState: NeteaseUiState = NeteaseUiState(),
    val currentLyrics: SongLyrics? = null,
    val isLoadingLyrics: Boolean = false,
    val lyricsErrorMessage: String? = null,
    val checkInStats: CheckInStats = CheckInStats(),
    val todayCheckIn: DailyCheckIn? = null,
    val allCheckIns: List<DailyCheckIn> = emptyList(),
    val heatmapCells: List<HeatmapCell> = emptyList(),
    val recentCheckIns: List<RecentCheckInRecord> = emptyList(),
    val weeklyFocusMinutes: Int = 0,
    val focusSessions: List<FocusSessionRecord> = emptyList(),
    val isBackupBusy: Boolean = false,
    val backupStatusMessage: String? = null,
    val pendingNoteConflictMerge: PendingNoteConflictMerge? = null,
    val bannerMessage: String? = null,
    val sleepTimerState: SleepTimerState = SleepTimerState(),
    val todayEpochDay: Long = 0L,
    val companion: DeskCompanionUiState = DeskCompanionUiState()
) {
    val themeMode: ThemeMode
        get() = preferences.themeMode

    val deskScene: DeskScene
        get() = preferences.deskScene

    val isKeepScreenOn: Boolean
        get() = preferences.keepScreenOn

    val isNavRailCollapsed: Boolean
        get() = preferences.isNavRailCollapsed

    val isMusicDrawerOpen: Boolean
        get() = preferences.isMusicDrawerOpen

    val activeTasks: List<StudyTask>
        get() = tasks.filter { !it.isCompleted }

    val completedTasks: List<StudyTask>
        get() = tasks.filter { it.isCompleted }

    val activeFocusTask: StudyTask?
        get() = tasks.firstOrNull { it.id == preferences.activeFocusTaskId && !it.isCompleted }

    val activeWhiteNoiseSummary: String
        get() = whiteNoiseState.summary
}
