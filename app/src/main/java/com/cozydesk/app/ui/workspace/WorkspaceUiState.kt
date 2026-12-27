package com.cozydesk.app.ui.workspace

import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview

/**
 * 沉浸式书桌主界面单一可信状态树 (UDF)。
 */
data class WorkspaceUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isMinimalFocusMode: Boolean = false,
    val pomodoro: PomodoroTimerState = PomodoroTimerState(),
    val todayStats: TodayFocusStats = TodayFocusStats(),
    val tasks: List<StudyTask> = emptyList(),
    val musicPlayer: MusicPlayerPreviewState = MusicPlayerPreviewState(),
    val whiteNoiseChannels: List<WhiteNoiseChannelPreview> = emptyList(),
    val selectedNoiseChannelId: String = "rain",
    val bannerMessage: String? = null
) {
    val themeMode: ThemeMode
        get() = preferences.themeMode

    val isKeepScreenOn: Boolean
        get() = preferences.keepScreenOn

    val cardStates: Map<DeskCardType, CardUiState>
        get() = preferences.toCardStates()

    fun cardState(type: DeskCardType): CardUiState =
        cardStates[type] ?: CardUiState(isVisible = true, isExpanded = true)

    val activeTasks: List<StudyTask>
        get() = tasks.filter { !it.isCompleted }

    val completedTasks: List<StudyTask>
        get() = tasks.filter { it.isCompleted }

    val activeFocusTask: StudyTask?
        get() = tasks.firstOrNull { it.id == preferences.activeFocusTaskId && !it.isCompleted }

    val activeWhiteNoiseSummary: String
        get() {
            val active = whiteNoiseChannels.filter { it.isActive }
            return when {
                active.isEmpty() -> "已静音"
                active.size <= 2 -> active.joinToString(" · ") { it.name }
                else -> "${active[0].name} 等 ${active.size} 路"
            }
        }
}
