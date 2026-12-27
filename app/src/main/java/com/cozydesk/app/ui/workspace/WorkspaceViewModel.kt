package com.cozydesk.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cozydesk.app.data.repository.InMemoryWorkspaceRepository
import com.cozydesk.app.data.repository.WorkspaceRepository
import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.MusicSourceType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 工作台核心 ViewModel：
 * 统一管理昼夜模式切换、4 张卡片的折叠与显隐、极简专注模式、屏幕常亮以及 Phase 1 占位预览交互。
 */
class WorkspaceViewModel(
    private val repository: WorkspaceRepository = InMemoryWorkspaceRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        WorkspaceUiState(
            themeMode = repository.getInitialThemeMode(),
            isKeepScreenOn = true,
            isMinimalFocusMode = false,
            cardStates = repository.getInitialCardStates(),
            pomodoro = repository.getInitialPomodoro(),
            tasks = repository.getInitialTasks(),
            musicPlayer = repository.getInitialMusicPlayer(),
            whiteNoiseChannels = repository.getInitialWhiteNoiseChannels()
        )
    )
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private var previewTimerJob: Job? = null

    fun toggleThemeMode() {
        _uiState.update { it.copy(themeMode = it.themeMode.toggle()) }
    }

    fun toggleKeepScreenOn() {
        _uiState.update { it.copy(isKeepScreenOn = !it.isKeepScreenOn) }
    }

    fun toggleMinimalFocusMode() {
        _uiState.update { it.copy(isMinimalFocusMode = !it.isMinimalFocusMode) }
    }

    fun toggleCardExpanded(cardType: DeskCardType) {
        _uiState.update { state ->
            val current = state.cardState(cardType)
            val updatedMap = state.cardStates.toMutableMap().apply {
                this[cardType] = current.copy(isExpanded = !current.isExpanded)
            }
            state.copy(cardStates = updatedMap)
        }
    }

    fun setCardVisible(cardType: DeskCardType, visible: Boolean) {
        _uiState.update { state ->
            val current = state.cardState(cardType)
            val updatedMap = state.cardStates.toMutableMap().apply {
                this[cardType] = current.copy(isVisible = visible)
            }
            state.copy(cardStates = updatedMap)
        }
    }

    fun restoreAllCards() {
        _uiState.update { state ->
            val allVisibleExpanded = DeskCardType.entries.associateWith {
                CardUiState(isVisible = true, isExpanded = true)
            }
            state.copy(
                isMinimalFocusMode = false,
                cardStates = allVisibleExpanded
            )
        }
    }

    /**
     * Phase 1 轻量倒计时预览（便于直接检验 tnum 等宽数字防抖效果；Phase 2 迁移至前台服务状态机）。
     */
    fun togglePomodoroRunning() {
        val willRun = !_uiState.value.pomodoro.isRunning
        _uiState.update { state ->
            state.copy(
                pomodoro = state.pomodoro.copy(
                    isRunning = willRun,
                    phaseLabel = if (willRun) "深度专注中" else "已暂停"
                )
            )
        }

        previewTimerJob?.cancel()
        if (willRun) {
            previewTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(1_000L)
                    var finished = false
                    _uiState.update { state ->
                        val nextSeconds = (state.pomodoro.remainingSeconds - 1).coerceAtLeast(0)
                        if (nextSeconds == 0) {
                            finished = true
                            state.copy(
                                pomodoro = state.pomodoro.copy(
                                    remainingSeconds = state.pomodoro.totalSeconds,
                                    isRunning = false,
                                    phaseLabel = "本轮专注完成",
                                    completedSessions = state.pomodoro.completedSessions + 1
                                )
                            )
                        } else {
                            state.copy(
                                pomodoro = state.pomodoro.copy(remainingSeconds = nextSeconds)
                            )
                        }
                    }
                    if (finished) break
                }
            }
        }
    }

    fun resetPomodoroPreview() {
        previewTimerJob?.cancel()
        _uiState.update { state ->
            state.copy(
                pomodoro = state.pomodoro.copy(
                    remainingSeconds = state.pomodoro.totalSeconds,
                    isRunning = false,
                    phaseLabel = "专注时段"
                )
            )
        }
    }

    fun toggleTaskCompleted(taskId: String) {
        _uiState.update { state ->
            val updated = state.tasks.map { task ->
                if (task.id == taskId) task.copy(isCompleted = !task.isCompleted) else task
            }
            state.copy(tasks = updated)
        }
    }

    fun selectActiveTask(taskId: String) {
        _uiState.update { state ->
            val updated = state.tasks.map { task ->
                task.copy(isActiveFocus = task.id == taskId)
            }
            state.copy(tasks = updated)
        }
    }

    fun switchMusicSource(source: MusicSourceType) {
        _uiState.update { state ->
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
        _uiState.update { state ->
            state.copy(
                musicPlayer = state.musicPlayer.copy(isPlaying = !state.musicPlayer.isPlaying)
            )
        }
    }

    fun toggleWhiteNoiseChannel(channelId: String) {
        _uiState.update { state ->
            val updated = state.whiteNoiseChannels.map { channel ->
                if (channel.id == channelId) {
                    channel.copy(isActive = !channel.isActive)
                } else {
                    channel
                }
            }
            state.copy(
                whiteNoiseChannels = updated,
                selectedNoiseChannelId = channelId
            )
        }
    }

    fun updateWhiteNoiseVolume(channelId: String, volume: Float) {
        _uiState.update { state ->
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
}
