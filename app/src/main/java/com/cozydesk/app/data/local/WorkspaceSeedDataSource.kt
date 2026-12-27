package com.cozydesk.app.data.local

import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.PomodoroPreviewState
import com.cozydesk.app.domain.model.StudyTaskPreview
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview

/**
 * Phase 1 本地占位数据源。
 * Phase 2 将在同一 `data/local` 包下接入 Room Database 与 DataStore Preferences 持久化。
 */
class WorkspaceSeedDataSource {

    fun defaultThemeMode(): ThemeMode = ThemeMode.DAY

    fun defaultCardStates(): Map<DeskCardType, CardUiState> = mapOf(
        DeskCardType.POMODORO to CardUiState(isVisible = true, isExpanded = true),
        DeskCardType.PLANNER to CardUiState(isVisible = true, isExpanded = true),
        DeskCardType.MUSIC to CardUiState(isVisible = true, isExpanded = true),
        DeskCardType.WHITE_NOISE to CardUiState(isVisible = true, isExpanded = true)
    )

    fun seedPomodoro(): PomodoroPreviewState = PomodoroPreviewState(
        phaseLabel = "专注时段",
        remainingSeconds = 25 * 60,
        totalSeconds = 25 * 60,
        isRunning = false,
        completedSessions = 2,
        dailyGoalSessions = 6
    )

    fun seedTasks(): List<StudyTaskPreview> = listOf(
        StudyTaskPreview(
            id = "task-1",
            title = "整理算法笔记：动态规划状态转移",
            tag = "专业课",
            completedPomodoros = 1,
            estimatedPomodoros = 3,
            isCompleted = false,
            isActiveFocus = true
        ),
        StudyTaskPreview(
            id = "task-2",
            title = "精读英语阅读真题 Passage 2 并复盘生词",
            tag = "英语",
            completedPomodoros = 0,
            estimatedPomodoros = 2,
            isCompleted = false,
            isActiveFocus = false
        )
    )

    fun seedMusicPlayer(): MusicPlayerPreviewState = MusicPlayerPreviewState()

    fun seedWhiteNoiseChannels(): List<WhiteNoiseChannelPreview> = listOf(
        WhiteNoiseChannelPreview(
            id = "rain",
            name = "窗外细雨",
            rawResName = "noise_rain",
            isActive = true,
            volume = 0.68f
        ),
        WhiteNoiseChannelPreview(
            id = "fireplace",
            name = "壁炉木柴",
            rawResName = "noise_fireplace",
            isActive = true,
            volume = 0.45f
        ),
        WhiteNoiseChannelPreview(
            id = "cafe",
            name = "咖啡馆",
            rawResName = "noise_cafe",
            isActive = false,
            volume = 0.50f
        ),
        WhiteNoiseChannelPreview(
            id = "library",
            name = "翻书微响",
            rawResName = "noise_library",
            isActive = false,
            volume = 0.40f
        ),
        WhiteNoiseChannelPreview(
            id = "wind",
            name = "松林晚风",
            rawResName = "noise_wind",
            isActive = false,
            volume = 0.55f
        ),
        WhiteNoiseChannelPreview(
            id = "clock",
            name = "老座钟",
            rawResName = "noise_clock",
            isActive = false,
            volume = 0.35f
        )
    )
}
