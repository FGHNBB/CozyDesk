package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.WorkspaceSeedDataSource
import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.PomodoroPreviewState
import com.cozydesk.app.domain.model.StudyTaskPreview
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview

/**
 * 工作台数据仓库抽象。
 * 遵循 UI -> ViewModel(StateFlow) -> Repository -> DataSource 精简 Clean Architecture 分层。
 */
interface WorkspaceRepository {
    fun getInitialThemeMode(): ThemeMode
    fun getInitialCardStates(): Map<DeskCardType, CardUiState>
    fun getInitialPomodoro(): PomodoroPreviewState
    fun getInitialTasks(): List<StudyTaskPreview>
    fun getInitialMusicPlayer(): MusicPlayerPreviewState
    fun getInitialWhiteNoiseChannels(): List<WhiteNoiseChannelPreview>
}

/**
 * Phase 1 内存实现（由 WorkspaceSeedDataSource 提供占位数据）。
 * Phase 2 起将注入 Room DAO 与 DataStore Preferences 实现离线持久化。
 */
class InMemoryWorkspaceRepository(
    private val localDataSource: WorkspaceSeedDataSource = WorkspaceSeedDataSource()
) : WorkspaceRepository {

    override fun getInitialThemeMode(): ThemeMode = localDataSource.defaultThemeMode()

    override fun getInitialCardStates(): Map<DeskCardType, CardUiState> =
        localDataSource.defaultCardStates()

    override fun getInitialPomodoro(): PomodoroPreviewState = localDataSource.seedPomodoro()

    override fun getInitialTasks(): List<StudyTaskPreview> = localDataSource.seedTasks()

    override fun getInitialMusicPlayer(): MusicPlayerPreviewState = localDataSource.seedMusicPlayer()

    override fun getInitialWhiteNoiseChannels(): List<WhiteNoiseChannelPreview> =
        localDataSource.seedWhiteNoiseChannels()
}
