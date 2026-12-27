package com.cozydesk.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cozydesk.app.core.di.AppContainer
import com.cozydesk.app.core.timer.PomodoroTimerEngine
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.data.repository.WorkspaceRepository
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 工作台核心 ViewModel（Phase 2 实装 DataStore + Room + 防漂移番茄钟引擎）。
 */
class WorkspaceViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val taskRepository: TaskRepository,
    private val focusSessionRepository: FocusSessionRepository,
    private val pomodoroEngine: PomodoroTimerEngine,
    previewRepository: WorkspaceRepository
) : ViewModel() {

    private data class TransientUiState(
        val isMinimalFocusMode: Boolean = false,
        val musicPlayer: MusicPlayerPreviewState,
        val whiteNoiseChannels: List<WhiteNoiseChannelPreview>,
        val selectedNoiseChannelId: String = "rain",
        val bannerMessage: String? = null
    )

    private val transientState = MutableStateFlow(
        TransientUiState(
            musicPlayer = previewRepository.getInitialMusicPlayer(),
            whiteNoiseChannels = previewRepository.getInitialWhiteNoiseChannels()
        )
    )

    private var bannerAutoDismissJob: Job? = null

    val uiState: StateFlow<WorkspaceUiState> = combine(
        preferencesRepository.preferencesFlow,
        taskRepository.observeAllTasks(),
        focusSessionRepository.observeTodayStats(),
        pomodoroEngine.state,
        transientState
    ) { prefs, tasks, stats, timerState, transient ->
        WorkspaceUiState(
            preferences = prefs,
            isMinimalFocusMode = transient.isMinimalFocusMode,
            pomodoro = timerState,
            todayStats = stats,
            tasks = tasks,
            musicPlayer = transient.musicPlayer,
            whiteNoiseChannels = transient.whiteNoiseChannels,
            selectedNoiseChannelId = transient.selectedNoiseChannelId,
            bannerMessage = transient.bannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WorkspaceUiState(
            preferences = UserPreferences(),
            pomodoro = pomodoroEngine.state.value,
            todayStats = TodayFocusStats(),
            musicPlayer = previewRepository.getInitialMusicPlayer(),
            whiteNoiseChannels = previewRepository.getInitialWhiteNoiseChannels()
        )
    )

    init {
        // 保持当前专注任务在 Room / DataStore / PomodoroTimerEngine（及通知栏）三端完全同步
        viewModelScope.launch {
            combine(
                preferencesRepository.preferencesFlow,
                taskRepository.observeAllTasks()
            ) { prefs, tasks ->
                val activeId = prefs.activeFocusTaskId
                val activeTask = tasks.firstOrNull { it.id == activeId && !it.isCompleted }
                activeId to activeTask
            }.collect { (persistedId, activeTask) ->
                pomodoroEngine.setActiveTask(activeTask?.id, activeTask?.title)
                // 若先前绑定的任务已被删除或勾选完成，则自动解绑回“自由专注”
                if (persistedId != null && activeTask == null) {
                    preferencesRepository.setActiveFocusTaskId(null)
                }
            }
        }

        // 收集番茄钟引擎事件（完成提醒 / 正计时入账提示）
        viewModelScope.launch {
            pomodoroEngine.events.collect { message ->
                showNotice(message)
            }
        }
    }

    // === 主题、常亮与桌面布局偏好（DataStore 持久化）===

    fun toggleThemeMode() {
        val nextNight = !uiState.value.preferences.isNightMode
        viewModelScope.launch {
            preferencesRepository.setNightMode(nextNight)
        }
    }

    fun toggleKeepScreenOn() {
        val nextKeepOn = !uiState.value.preferences.keepScreenOn
        viewModelScope.launch {
            preferencesRepository.setKeepScreenOn(nextKeepOn)
        }
    }

    fun toggleMinimalFocusMode() {
        transientState.update { it.copy(isMinimalFocusMode = !it.isMinimalFocusMode) }
    }

    fun toggleCardExpanded(cardType: DeskCardType) {
        val nextExpanded = !uiState.value.cardState(cardType).isExpanded
        viewModelScope.launch {
            preferencesRepository.setCardExpanded(cardType, nextExpanded)
        }
    }

    fun setCardVisible(cardType: DeskCardType, visible: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCardVisible(cardType, visible)
        }
    }

    fun restoreAllCards() {
        transientState.update { it.copy(isMinimalFocusMode = false) }
        viewModelScope.launch {
            preferencesRepository.restoreAllCards()
        }
    }

    // === 设置弹窗：时长与提醒偏好（DataStore 持久化）===

    fun updateFocusMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setFocusMinutes(minutes)
        }
    }

    fun updateShortBreakMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setShortBreakMinutes(minutes)
        }
    }

    fun updateLongBreakMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setLongBreakMinutes(minutes)
        }
    }

    fun setEnableSoundAlert(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setEnableSoundAlert(enabled)
        }
    }

    fun setEnableVibration(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setEnableVibration(enabled)
        }
    }

    // === 番茄钟与正计时控制（PomodoroTimerEngine）===

    fun selectPomodoroMode(mode: PomodoroMode) {
        pomodoroEngine.selectMode(mode)
    }

    fun togglePomodoroStartPause() {
        pomodoroEngine.toggleStartPause()
    }

    fun resetPomodoro() {
        pomodoroEngine.reset()
    }

    fun skipPomodoroPhase() {
        pomodoroEngine.skipPhase()
    }

    fun finishStopwatchAndRecord() {
        pomodoroEngine.finishStopwatchAndRecord()
    }

    fun setQuickTimerDuration(minutes: Int, saveAsDefault: Boolean) {
        pomodoroEngine.setCustomDurationMinutes(minutes, saveAsDefault)
    }

    // === 学习任务 CRUD 与专注联动（Room 持久化）===

    fun addTask(title: String, subjectTag: String?, estimatedPomodoros: Int) {
        viewModelScope.launch {
            taskRepository.addTask(title, subjectTag, estimatedPomodoros)
        }
    }

    fun updateTask(task: StudyTask) {
        viewModelScope.launch {
            taskRepository.updateTask(task)
        }
    }

    fun toggleTaskCompleted(task: StudyTask) {
        viewModelScope.launch {
            taskRepository.toggleTaskCompleted(task)
            if (!task.isCompleted && uiState.value.preferences.activeFocusTaskId == task.id) {
                preferencesRepository.setActiveFocusTaskId(null)
            }
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            if (uiState.value.preferences.activeFocusTaskId == taskId) {
                preferencesRepository.setActiveFocusTaskId(null)
            }
            taskRepository.deleteTask(taskId)
        }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch {
            taskRepository.clearCompletedTasks()
            showNotice("已清空全部已完成任务")
        }
    }

    fun setActiveFocusTask(taskId: Long?) {
        val currentId = uiState.value.preferences.activeFocusTaskId
        val nextId = if (taskId != null && taskId == currentId) null else taskId
        viewModelScope.launch {
            preferencesRepository.setActiveFocusTaskId(nextId)
        }
    }

    fun clearActiveFocusTask() {
        viewModelScope.launch {
            preferencesRepository.setActiveFocusTaskId(null)
        }
    }

    // === 轻量提示条 ===

    fun showNotice(message: String) {
        transientState.update { it.copy(bannerMessage = message) }
        bannerAutoDismissJob?.cancel()
        bannerAutoDismissJob = viewModelScope.launch {
            delay(3_600L)
            transientState.update { it.copy(bannerMessage = null) }
        }
    }

    fun dismissNotice() {
        bannerAutoDismissJob?.cancel()
        transientState.update { it.copy(bannerMessage = null) }
    }

    // === Phase 1 保留：书桌音乐与白噪音占位交互（Phase 3/4 接入真实音频引擎）===

    fun switchMusicSource(source: MusicSourceType) {
        transientState.update { state ->
            val previewTrack = when (source) {
                MusicSourceType.LOCAL -> "午后红茶与旧书页 (Lo-Fi)" to "本地书桌文件夹 · 占位预览"
                MusicSourceType.NETEASE -> "雨夜轻钢琴 · 沉浸学习歌单" to "网易云自建 API · Phase 4"
            }
            state.copy(
                musicPlayer = state.musicPlayer.copy(
                    source = source,
                    trackTitle = previewTrack.first,
                    artistName = previewTrack.second
                )
            )
        }
    }

    fun toggleMusicPlaying() {
        transientState.update { state ->
            state.copy(
                musicPlayer = state.musicPlayer.copy(isPlaying = !state.musicPlayer.isPlaying)
            )
        }
    }

    fun toggleWhiteNoiseChannel(channelId: String) {
        transientState.update { state ->
            val updated = state.whiteNoiseChannels.map { channel ->
                if (channel.id == channelId) channel.copy(isActive = !channel.isActive) else channel
            }
            state.copy(
                whiteNoiseChannels = updated,
                selectedNoiseChannelId = channelId
            )
        }
    }

    fun updateWhiteNoiseVolume(channelId: String, volume: Float) {
        transientState.update { state ->
            val clamped = volume.coerceIn(0f, 1f)
            val updated = state.whiteNoiseChannels.map { channel ->
                if (channel.id == channelId) {
                    channel.copy(volume = clamped, isActive = clamped > 0.01f)
                } else {
                    channel
                }
            }
            state.copy(whiteNoiseChannels = updated)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(WorkspaceViewModel::class.java)) {
                return WorkspaceViewModel(
                    preferencesRepository = container.userPreferencesRepository,
                    taskRepository = container.taskRepository,
                    focusSessionRepository = container.focusSessionRepository,
                    pomodoroEngine = container.pomodoroEngine,
                    previewRepository = container.workspacePreviewRepository
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
