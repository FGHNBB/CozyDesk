package com.cozydesk.app.ui.workspace

import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.PomodoroPreviewState
import com.cozydesk.app.domain.model.StudyTaskPreview
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview

/**
 * 沉浸式书桌主界面单一可信状态树 (UDF)。
 */
data class WorkspaceUiState(
    val themeMode: ThemeMode = ThemeMode.DAY,
    val isKeepScreenOn: Boolean = true,
    val isMinimalFocusMode: Boolean = false,
    val cardStates: Map<DeskCardType, CardUiState> = emptyMap(),
    val pomodoro: PomodoroPreviewState = PomodoroPreviewState(),
    val tasks: List<StudyTaskPreview> = emptyList(),
    val musicPlayer: MusicPlayerPreviewState = MusicPlayerPreviewState(),
    val whiteNoiseChannels: List<WhiteNoiseChannelPreview> = emptyList(),
    val selectedNoiseChannelId: String = "rain"
) {
    fun cardState(type: DeskCardType): CardUiState =
        cardStates[type] ?: CardUiState(isVisible = true, isExpanded = true)

    val activeFocusTaskTitle: String
        get() = tasks.firstOrNull { it.isActiveFocus && !it.isCompleted }?.title
            ?: tasks.firstOrNull { !it.isCompleted }?.title
            ?: "今日任务已全部完成"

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
