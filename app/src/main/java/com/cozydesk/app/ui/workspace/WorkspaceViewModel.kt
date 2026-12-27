package com.cozydesk.app.ui.workspace

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cozydesk.app.core.audio.MusicPlayerController
import com.cozydesk.app.core.audio.WhiteNoiseMixerEngine
import com.cozydesk.app.core.di.AppContainer
import com.cozydesk.app.core.timer.PomodoroTimerEngine
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.LocalMusicRepository
import com.cozydesk.app.data.repository.MusicImportResult
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WorkspaceDestination
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 工作台核心 ViewModel（Phase 3：融合 Room/DataStore + 防漂移番茄钟 + Media3 书桌音乐 + 6 路白噪音混音）。
 */
class WorkspaceViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val taskRepository: TaskRepository,
    private val focusSessionRepository: FocusSessionRepository,
    private val pomodoroEngine: PomodoroTimerEngine,
    private val localMusicRepository: LocalMusicRepository,
    private val musicPlayerController: MusicPlayerController,
    private val whiteNoiseMixerEngine: WhiteNoiseMixerEngine
) : ViewModel() {

    private data class TransientUiState(
        val destination: WorkspaceDestination = WorkspaceDestination.FOCUS_SPACE,
        val isPureFullscreen: Boolean = false,
        val isQuickPlannerOverlayOpen: Boolean = false,
        val isScanningMusic: Boolean = false,
        val bannerMessage: String? = null
    )

    private val transientState = MutableStateFlow(TransientUiState())

    private var bannerAutoDismissJob: Job? = null
    private var musicVolumePersistJob: Job? = null
    private var whiteNoiseMasterPersistJob: Job? = null
    private val whiteNoiseTrackPersistJobs = mutableMapOf<WhiteNoiseId, Job>()

    private val deskDataFlow = combine(
        taskRepository.observeAllTasks(),
        focusSessionRepository.observeTodayStats(),
        pomodoroEngine.state
    ) { tasks, stats, timerState ->
        Triple(tasks, stats, timerState)
    }

    private val audioStateFlow = combine(
        musicPlayerController.state,
        whiteNoiseMixerEngine.state
    ) { musicState, whiteNoiseState ->
        musicState to whiteNoiseState
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        preferencesRepository.preferencesFlow,
        deskDataFlow,
        audioStateFlow,
        transientState
    ) { prefs, (tasks, stats, timerState), (musicState, whiteNoiseState), transient ->
        WorkspaceUiState(
            preferences = prefs,
            destination = transient.destination,
            isPureFullscreen = transient.isPureFullscreen,
            isQuickPlannerOverlayOpen = transient.isQuickPlannerOverlayOpen,
            pomodoro = timerState,
            todayStats = stats,
            tasks = tasks,
            musicState = musicState,
            whiteNoiseState = whiteNoiseState,
            bannerMessage = transient.bannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WorkspaceUiState(
            preferences = UserPreferences(),
            pomodoro = pomodoroEngine.state.value,
            todayStats = TodayFocusStats(),
            musicState = musicPlayerController.state.value,
            whiteNoiseState = whiteNoiseMixerEngine.state.value
        )
    )

    init {
        // 启动时从 DataStore 一次性恢复音频音量与白噪音混音偏好
        viewModelScope.launch {
            val initialPrefs = preferencesRepository.preferencesFlow.first()
            musicPlayerController.setVolume(initialPrefs.musicVolume)
            whiteNoiseMixerEngine.restoreState(
                enabledIds = initialPrefs.enabledWhiteNoises,
                volumes = initialPrefs.whiteNoiseVolumes,
                masterVolume = initialPrefs.whiteNoiseMasterVolume
            )
        }

        // 实时同步 Room 本地曲库、已授权 SAF 目录及扫描状态到 Media3 播放控制器
        viewModelScope.launch {
            combine(
                localMusicRepository.observeAllTracks(),
                preferencesRepository.preferencesFlow
                    .map { it.parsedAuthorizedMusicFolders }
                    .distinctUntilChanged(),
                transientState
                    .map { it.isScanningMusic }
                    .distinctUntilChanged()
            ) { tracks, folders, isScanning ->
                Triple(tracks, folders, isScanning)
            }.collect { (tracks, folders, isScanning) ->
                musicPlayerController.syncPlaylist(
                    tracks = tracks,
                    authorizedFolders = folders,
                    isScanning = isScanning
                )
            }
        }

        // 自动清理播放失败的失效曲目记录（如本地文件被移动或 SAF 权限被撤销）
        viewModelScope.launch {
            musicPlayerController.invalidTrackUris.collect { brokenUri ->
                localMusicRepository.removeInvalidTrack(brokenUri)
            }
        }

        // 收集书桌音乐控制器轻提示事件
        viewModelScope.launch {
            musicPlayerController.events.collect { message ->
                showNotice(message)
            }
        }

        // 保持当前专注任务在 Room / DataStore / PomodoroTimerEngine（及通知栏）三端完全同步
        viewModelScope.launch {
            combine(
                preferencesRepository.preferencesFlow
                    .map { it.activeFocusTaskId }
                    .distinctUntilChanged(),
                taskRepository.observeAllTasks()
            ) { activeId, tasks ->
                val activeTask = tasks.firstOrNull { it.id == activeId && !it.isCompleted }
                activeId to activeTask
            }.collect { (persistedId, activeTask) ->
                pomodoroEngine.setActiveTask(activeTask?.id, activeTask?.title)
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

    // === 导航与布局（侧栏折叠与抽屉开关持久化至 DataStore）===

    fun selectDestination(destination: WorkspaceDestination) {
        transientState.update {
            it.copy(
                destination = destination,
                isQuickPlannerOverlayOpen = false
            )
        }
    }

    fun toggleNavRail() {
        val nextCollapsed = !uiState.value.preferences.isNavRailCollapsed
        viewModelScope.launch {
            preferencesRepository.setNavRailCollapsed(nextCollapsed)
        }
    }

    fun toggleMusicDrawer() {
        val nextOpen = !uiState.value.preferences.isMusicDrawerOpen
        viewModelScope.launch {
            preferencesRepository.setMusicDrawerOpen(nextOpen)
        }
    }

    fun toggleQuickPlanner() {
        transientState.update {
            it.copy(isQuickPlannerOverlayOpen = !it.isQuickPlannerOverlayOpen)
        }
    }

    fun enterPureFullscreen() {
        transientState.update {
            it.copy(
                isPureFullscreen = true,
                isQuickPlannerOverlayOpen = false
            )
        }
    }

    fun exitPureFullscreen() {
        transientState.update {
            it.copy(isPureFullscreen = false)
        }
    }

    // === 主题、常亮与提示胶囊 ===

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

    // === 待办计划 CRUD 与专注联动（Room + DataStore）===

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
        viewModelScope.launch {
            preferencesRepository.setActiveFocusTaskId(taskId)
        }
    }

    fun focusTaskAndOpenSpace(taskId: Long) {
        transientState.update {
            it.copy(
                destination = WorkspaceDestination.FOCUS_SPACE,
                isQuickPlannerOverlayOpen = false
            )
        }
        viewModelScope.launch {
            preferencesRepository.setActiveFocusTaskId(taskId)
        }
    }

    // === 设置：时长、提醒与 SAF 目录管理 ===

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

    fun rescanFolders() {
        if (transientState.value.isScanningMusic) return
        val folders = uiState.value.preferences.parsedAuthorizedMusicFolders
        if (folders.isEmpty()) {
            showNotice("暂无已授权的本地音乐文件夹")
            return
        }
        viewModelScope.launch {
            transientState.update { it.copy(isScanningMusic = true) }
            try {
                val result = localMusicRepository.rescanAuthorizedFolders(folders)
                showImportNotice(result, isRescan = true)
            } finally {
                transientState.update { it.copy(isScanningMusic = false) }
            }
        }
    }

    fun removeFolder(folderUri: String) {
        viewModelScope.launch {
            localMusicRepository.removeFolder(folderUri)
            showNotice("已移除本地音乐文件夹")
        }
    }

    // === 专注音乐台（Media3 本地 SAF 播放控制）===

    fun selectMusicSource(source: MusicSourceType) {
        musicPlayerController.setSource(source)
    }

    fun importMusicFolder(treeUri: Uri) {
        if (transientState.value.isScanningMusic) return
        viewModelScope.launch {
            transientState.update { it.copy(isScanningMusic = true) }
            try {
                val result = localMusicRepository.importFolder(treeUri)
                showImportNotice(result, isRescan = false)
            } finally {
                transientState.update { it.copy(isScanningMusic = false) }
            }
        }
    }

    fun importSingleMusicFiles(uris: List<Uri>) {
        if (uris.isEmpty() || transientState.value.isScanningMusic) return
        viewModelScope.launch {
            transientState.update { it.copy(isScanningMusic = true) }
            try {
                val result = localMusicRepository.importSingleFiles(uris)
                showImportNotice(result, isRescan = false)
            } finally {
                transientState.update { it.copy(isScanningMusic = false) }
            }
        }
    }

    fun selectFolderFilter(folderUri: String?) {
        musicPlayerController.selectFolderFilter(folderUri)
    }

    fun playTrack(track: AudioTrack) {
        musicPlayerController.playTrack(track)
    }

    fun toggleMusicPlayPause() {
        musicPlayerController.togglePlayPause()
    }

    fun seekMusic(positionMs: Long) {
        musicPlayerController.seekTo(positionMs)
    }

    fun skipMusicNext() {
        musicPlayerController.skipToNext()
    }

    fun skipMusicPrevious() {
        musicPlayerController.skipToPrevious()
    }

    fun cycleRepeatMode() {
        musicPlayerController.cycleRepeatMode()
    }

    fun setMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        musicPlayerController.setVolume(clamped)
        musicVolumePersistJob?.cancel()
        musicVolumePersistJob = viewModelScope.launch {
            delay(SLIDER_PERSIST_DEBOUNCE_MS)
            preferencesRepository.setMusicVolume(clamped)
        }
    }

    // === 自然白噪音混音器（6 路独立混音 + DataStore 持久化）===

    fun toggleWhiteNoise(id: WhiteNoiseId) {
        whiteNoiseMixerEngine.toggleTrack(id)
        val updated = whiteNoiseMixerEngine.state.value.trackOf(id)
        whiteNoiseTrackPersistJobs.remove(id)?.cancel()
        viewModelScope.launch {
            preferencesRepository.setWhiteNoiseTrackState(
                id = id.id,
                enabled = updated.isEnabled,
                volume = updated.volume
            )
        }
    }

    fun setWhiteNoiseVolume(id: WhiteNoiseId, volume: Float) {
        whiteNoiseMixerEngine.setTrackVolume(id, volume)
        val updated = whiteNoiseMixerEngine.state.value.trackOf(id)
        whiteNoiseTrackPersistJobs[id]?.cancel()
        whiteNoiseTrackPersistJobs[id] = viewModelScope.launch {
            delay(SLIDER_PERSIST_DEBOUNCE_MS)
            preferencesRepository.setWhiteNoiseTrackState(
                id = id.id,
                enabled = updated.isEnabled,
                volume = updated.volume
            )
        }
    }

    fun setWhiteNoiseMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        whiteNoiseMixerEngine.setMasterVolume(clamped)
        whiteNoiseMasterPersistJob?.cancel()
        whiteNoiseMasterPersistJob = viewModelScope.launch {
            delay(SLIDER_PERSIST_DEBOUNCE_MS)
            preferencesRepository.setWhiteNoiseMasterVolume(clamped)
        }
    }

    fun turnOffAllWhiteNoise() {
        whiteNoiseMixerEngine.turnOffAll()
        whiteNoiseTrackPersistJobs.values.forEach { it.cancel() }
        whiteNoiseTrackPersistJobs.clear()
        viewModelScope.launch {
            preferencesRepository.turnOffAllWhiteNoises()
        }
    }

    private fun showImportNotice(result: MusicImportResult, isRescan: Boolean) {
        val folderLabel = result.folderName ?: "所选目录"
        val actionLabel = if (isRescan) "重新扫描完成" else "导入完成"
        val message = when {
            result.errorMessage != null && result.importedCount == 0 -> result.errorMessage
            result.importedCount == 0 -> "未在「$folderLabel」中找到支持的音频文件"
            result.skippedCount > 0 && result.errorMessage != null ->
                "$actionLabel：导入 ${result.importedCount} 首，跳过 ${result.skippedCount} 项（部分目录受限）"
            result.skippedCount > 0 ->
                "$actionLabel：「$folderLabel」共 ${result.importedCount} 首，跳过 ${result.skippedCount} 项"
            else ->
                "$actionLabel：「$folderLabel」共 ${result.importedCount} 首曲目"
        }
        showNotice(message)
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
                    localMusicRepository = container.localMusicRepository,
                    musicPlayerController = container.musicPlayerController,
                    whiteNoiseMixerEngine = container.whiteNoiseMixerEngine
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        private const val SLIDER_PERSIST_DEBOUNCE_MS = 80L
    }
}
