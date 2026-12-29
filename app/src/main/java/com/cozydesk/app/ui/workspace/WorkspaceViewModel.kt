package com.cozydesk.app.ui.workspace

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cozydesk.app.core.audio.MusicPlayerController
import com.cozydesk.app.core.audio.WhiteNoiseMixerEngine
import com.cozydesk.app.core.di.AppContainer
import com.cozydesk.app.core.diagnostics.DiagnosticsHelper
import com.cozydesk.app.core.timer.PomodoroTimerEngine
import com.cozydesk.app.data.repository.BackupRepository
import com.cozydesk.app.data.repository.CheckInRepository
import com.cozydesk.app.data.repository.CustomWallpaperManager
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.LocalMusicRepository
import com.cozydesk.app.data.repository.MusicImportResult
import com.cozydesk.app.data.repository.NeteaseRepository
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.DiagnosticsReport
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.QrLoginState
import com.cozydesk.app.domain.model.RecentCheckInRecord
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WorkspaceDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 工作台核心 ViewModel（融合 Room/DataStore + 防漂移番茄钟 + Media3 双源书桌音乐 + 网易云直连 + 6 路白噪音 + 签到热力图与本地脱敏备份）。
 */
class WorkspaceViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val taskRepository: TaskRepository,
    private val focusSessionRepository: FocusSessionRepository,
    private val checkInRepository: CheckInRepository,
    private val backupRepository: BackupRepository,
    private val pomodoroEngine: PomodoroTimerEngine,
    private val localMusicRepository: LocalMusicRepository,
    private val neteaseRepository: NeteaseRepository,
    private val musicPlayerController: MusicPlayerController,
    private val whiteNoiseMixerEngine: WhiteNoiseMixerEngine,
    private val customWallpaperManager: CustomWallpaperManager? = null
) : ViewModel() {

    private data class TransientUiState(
        val destination: WorkspaceDestination = WorkspaceDestination.DASHBOARD,
        val isPureFullscreen: Boolean = false,
        val isQuickPlannerOverlayOpen: Boolean = false,
        val isScanningMusic: Boolean = false,
        val isBackupBusy: Boolean = false,
        val backupStatusMessage: String? = null,
        val bannerMessage: String? = null
    )

    private data class InsightsUiSlice(
        val checkInStats: CheckInStats = CheckInStats(),
        val todayCheckIn: DailyCheckIn? = null,
        val allCheckIns: List<DailyCheckIn> = emptyList(),
        val heatmapCells: List<HeatmapCell> = emptyList(),
        val recentCheckIns: List<RecentCheckInRecord> = emptyList(),
        val weeklyFocusMinutes: Int = 0
    )

    private data class LyricsUiSlice(
        val lyrics: SongLyrics? = null,
        val isLoading: Boolean = false,
        val errorMessage: String? = null
    )

    private val transientState = MutableStateFlow(TransientUiState())
    private val neteaseUiState = MutableStateFlow(NeteaseUiState())
    private val lyricsState = MutableStateFlow(LyricsUiSlice())

    private var bannerAutoDismissJob: Job? = null
    private var musicVolumePersistJob: Job? = null
    private var whiteNoiseMasterPersistJob: Job? = null
    private val whiteNoiseTrackPersistJobs = mutableMapOf<WhiteNoiseId, Job>()
    private var qrPollingJob: Job? = null
    private var playlistLoadJob: Job? = null
    private var playlistTracksLoadJob: Job? = null
    private var lyricsLoadJob: Job? = null
    private var hasUserSelectedMusicSource: Boolean = false

    private val deskDataFlow = combine(
        taskRepository.observeAllTasks(),
        focusSessionRepository.observeTodayStats(),
        pomodoroEngine.state
    ) { tasks, stats, timerState ->
        Triple(tasks, stats, timerState)
    }

    private val checkInCoreFlow = combine(
        checkInRepository.observeStats(),
        checkInRepository.observeTodayCheckIn(),
        checkInRepository.observeAllCheckIns()
    ) { stats, todayCheckIn, allCheckIns ->
        Triple(stats, todayCheckIn, allCheckIns)
    }

    private val insightsDataFlow = combine(
        checkInCoreFlow,
        checkInRepository.observeHeatmap365(),
        checkInRepository.observeRecentRecords(),
        focusSessionRepository.observeWeeklyFocusMinutes()
    ) { (stats, todayCheckIn, allCheckIns), heatmapCells, recentCheckIns, weeklyFocusMinutes ->
        InsightsUiSlice(
            checkInStats = stats,
            todayCheckIn = todayCheckIn,
            allCheckIns = allCheckIns,
            heatmapCells = heatmapCells,
            recentCheckIns = recentCheckIns,
            weeklyFocusMinutes = weeklyFocusMinutes
        )
    }

    private val audioStateFlow = combine(
        musicPlayerController.state,
        whiteNoiseMixerEngine.state
    ) { musicState, whiteNoiseState ->
        musicState to whiteNoiseState
    }

    private val overlayAndNeteaseFlow = combine(
        neteaseUiState,
        transientState,
        lyricsState
    ) { neteaseState, transient, lyrics ->
        Triple(neteaseState, transient, lyrics)
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        preferencesRepository.preferencesFlow,
        deskDataFlow,
        insightsDataFlow,
        audioStateFlow,
        overlayAndNeteaseFlow
    ) { prefs, (tasks, stats, timerState), insights, (musicState, whiteNoiseState), (neteaseState, transient, lyrics) ->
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
            neteaseState = neteaseState,
            currentLyrics = lyrics.lyrics,
            isLoadingLyrics = lyrics.isLoading,
            lyricsErrorMessage = lyrics.errorMessage,
            checkInStats = insights.checkInStats,
            todayCheckIn = insights.todayCheckIn,
            allCheckIns = insights.allCheckIns,
            heatmapCells = insights.heatmapCells,
            recentCheckIns = insights.recentCheckIns,
            weeklyFocusMinutes = insights.weeklyFocusMinutes,
            isBackupBusy = transient.isBackupBusy,
            backupStatusMessage = transient.backupStatusMessage,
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
            whiteNoiseState = whiteNoiseMixerEngine.state.value,
            neteaseState = NeteaseUiState()
        )
    )

    init {
        // 启动时从 DataStore 一次性恢复音频音量、白噪音混音偏好以及网易云登录态/公开 UID
        viewModelScope.launch {
            val initialPrefs = preferencesRepository.preferencesFlow.first()
            if (!hasUserSelectedMusicSource) {
                musicPlayerController.setSource(initialPrefs.defaultMusicSource)
            }
            musicPlayerController.setVolume(initialPrefs.musicVolume)
            val activePresetSnapshot = initialPrefs.activeWhiteNoisePresetSlot
                ?.let { idx -> initialPrefs.whiteNoisePresets.getOrNull(idx) }
                ?.toSnapshot()
            if (activePresetSnapshot != null) {
                whiteNoiseMixerEngine.restoreState(
                    enabledIds = activePresetSnapshot.enabledIds,
                    volumes = activePresetSnapshot.volumes,
                    masterVolume = activePresetSnapshot.masterVolume
                )
                preferencesRepository.applyWhiteNoiseSnapshot(activePresetSnapshot)
            } else {
                whiteNoiseMixerEngine.restoreState(
                    enabledIds = initialPrefs.enabledWhiteNoises,
                    volumes = initialPrefs.whiteNoiseVolumes,
                    masterVolume = initialPrefs.whiteNoiseMasterVolume
                )
            }
            restoreNeteaseSession(initialPrefs)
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
                musicPlayerController.syncLocalPlaylist(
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

        // 监听当前播放曲目：网易云曲目自动异步拉取歌词，切换本地或无曲目时安全清空
        viewModelScope.launch {
            musicPlayerController.state
                .map { state ->
                    val track = state.currentTrack
                    if (track?.source == TrackSource.NETEASE) {
                        track.neteaseId ?: track.id.takeIf { it > 0L }
                    } else {
                        null
                    }
                }
                .distinctUntilChanged()
                .collect { songId ->
                    lyricsLoadJob?.cancel()
                    if (songId == null) {
                        lyricsState.value = LyricsUiSlice()
                        return@collect
                    }
                    lyricsState.value = LyricsUiSlice(
                        lyrics = null,
                        isLoading = true,
                        errorMessage = null
                    )
                    lyricsLoadJob = viewModelScope.launch {
                        when (val result = neteaseRepository.getSongLyrics(songId)) {
                            is NeteaseResult.Success -> {
                                lyricsState.value = LyricsUiSlice(
                                    lyrics = result.data,
                                    isLoading = false,
                                    errorMessage = null
                                )
                            }
                            is NeteaseResult.Error -> {
                                lyricsState.value = LyricsUiSlice(
                                    lyrics = null,
                                    isLoading = false,
                                    errorMessage = result.message
                                )
                            }
                        }
                    }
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

    // === 主题、多场景、自定义壁纸、常亮与提示胶囊 ===

    fun toggleThemeMode() {
        val nextNight = !uiState.value.preferences.isNightMode
        viewModelScope.launch {
            preferencesRepository.setNightMode(nextNight)
        }
    }

    fun selectScene(scene: DeskScene) {
        viewModelScope.launch {
            if (scene == DeskScene.CUSTOM_WALLPAPER &&
                uiState.value.preferences.customWallpaperPath.isNullOrBlank()
            ) {
                showNotice("请先选择一张自定义壁纸图片")
                return@launch
            }
            preferencesRepository.setSelectedScene(scene)
        }
    }

    fun importCustomWallpaper(uri: Uri) {
        val manager = customWallpaperManager ?: return
        viewModelScope.launch {
            manager.importWallpaperFromUri(uri)
                .onSuccess { savedPath ->
                    preferencesRepository.setCustomWallpaper(savedPath, selectImmediately = true)
                    showNotice("自定义壁纸已导入并持久化保存")
                }
                .onFailure { error ->
                    showNotice(error.message?.takeIf { it.isNotBlank() } ?: "导入自定义壁纸失败")
                }
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            customWallpaperManager?.clearCustomWallpapers()
            preferencesRepository.setCustomWallpaper(null, selectImmediately = false)
            showNotice("已清除自定义壁纸")
        }
    }

    fun setCustomWallpaperScrimAlpha(alpha: Float) {
        viewModelScope.launch {
            preferencesRepository.setCustomWallpaperScrimAlpha(alpha)
        }
    }

    fun setCustomWallpaperUseDarkTheme(useDark: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCustomWallpaperUseDarkTheme(useDark)
        }
    }

    fun setStaticBackgroundPowerSave(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setStaticBackgroundPowerSave(enabled)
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
        hasUserSelectedMusicSource = true
        musicPlayerController.setSource(source)
    }

    fun updateDefaultMusicSource(source: MusicSourceType) {
        viewModelScope.launch {
            preferencesRepository.setDefaultMusicSource(source)
            showNotice("开屏音乐台默认页已设为「${source.label}」")
        }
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

    fun deleteLocalTrack(track: AudioTrack) {
        if (track.source != TrackSource.LOCAL) return
        viewModelScope.launch {
            val deleted = localMusicRepository.deleteLocalTrack(track.uri)
            if (deleted) {
                musicPlayerController.removeLocalTrack(track.uri)
                showNotice("已移除《${track.title}》")
            } else {
                showNotice("未找到可移除的本地曲目")
            }
        }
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

    fun toggleAllWhiteNoise() {
        val currentState = whiteNoiseMixerEngine.state.value
        whiteNoiseTrackPersistJobs.values.forEach { it.cancel() }
        whiteNoiseTrackPersistJobs.clear()
        whiteNoiseMasterPersistJob?.cancel()
        whiteNoiseMasterPersistJob = null

        if (currentState.hasActiveTrack) {
            val snapshot = currentState.toSnapshot().sanitized()
            whiteNoiseMixerEngine.turnOffAll()
            viewModelScope.launch {
                preferencesRepository.setLastWhiteNoiseToggleSnapshot(snapshot)
                preferencesRepository.turnOffAllWhiteNoises()
            }
        } else {
            viewModelScope.launch {
                val prefs = preferencesRepository.preferencesFlow.first()
                val restoreSnapshot = prefs.lastWhiteNoiseToggleSnapshot?.sanitized()
                    ?: prefs.activeWhiteNoisePresetSlot
                        ?.let { idx -> prefs.whiteNoisePresets.getOrNull(idx) }
                        ?.toSnapshot()
                if (restoreSnapshot == null) {
                    showNotice("暂无可恢复的白噪音状态")
                    return@launch
                }
                whiteNoiseMixerEngine.restoreState(
                    enabledIds = restoreSnapshot.enabledIds,
                    volumes = restoreSnapshot.volumes,
                    masterVolume = restoreSnapshot.masterVolume
                )
                preferencesRepository.applyWhiteNoiseSnapshot(restoreSnapshot)
            }
        }
    }

    fun selectWhiteNoisePreset(slotIndex: Int) {
        if (slotIndex !in 0 until com.cozydesk.app.domain.model.WhiteNoisePresetSlot.SLOT_COUNT) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val slot = prefs.whiteNoisePresets.getOrNull(slotIndex) ?: return@launch
            preferencesRepository.setActiveWhiteNoisePresetSlot(slotIndex)
            val snapshot = slot.toSnapshot()
            if (snapshot == null) {
                showNotice("已选中${slot.label}（空槽位，点击「保存」写入当前混音）")
                return@launch
            }
            whiteNoiseTrackPersistJobs.values.forEach { it.cancel() }
            whiteNoiseTrackPersistJobs.clear()
            whiteNoiseMasterPersistJob?.cancel()
            whiteNoiseMasterPersistJob = null
            whiteNoiseMixerEngine.restoreState(
                enabledIds = snapshot.enabledIds,
                volumes = snapshot.volumes,
                masterVolume = snapshot.masterVolume
            )
            preferencesRepository.applyWhiteNoiseSnapshot(snapshot)
            showNotice("已切换到${slot.label}")
        }
    }

    fun saveWhiteNoisePreset(slotIndex: Int) {
        if (slotIndex !in 0 until com.cozydesk.app.domain.model.WhiteNoisePresetSlot.SLOT_COUNT) return
        val snapshot = whiteNoiseMixerEngine.state.value.toSnapshot().sanitized()
        if (snapshot == null) {
            showNotice("当前没有开启的白噪音，无法保存")
            return
        }
        viewModelScope.launch {
            preferencesRepository.saveWhiteNoisePreset(slotIndex, snapshot)
            showNotice("已保存到预设 ${slotIndex + 1}")
        }
    }

    fun clearWhiteNoisePreset(slotIndex: Int) {
        if (slotIndex !in 0 until com.cozydesk.app.domain.model.WhiteNoisePresetSlot.SLOT_COUNT) return
        viewModelScope.launch {
            preferencesRepository.clearWhiteNoisePreset(slotIndex)
            showNotice("已清空预设 ${slotIndex + 1}")
        }
    }

    // === 网易云音乐直连（扫码登录、公开 UID / 手动 Cookie 回退、歌单与惰性播放）===

    private fun restoreNeteaseSession(prefs: UserPreferences) {
        val restoredAccount = NeteaseAccountState(
            isLoggedIn = prefs.hasNeteaseCookie,
            uid = prefs.neteaseUid,
            nickname = prefs.neteaseNickname,
            avatarUrl = prefs.neteaseAvatarUrl,
            isPublicUidOnly = !prefs.hasNeteaseCookie && prefs.neteaseUid != null
        )
        neteaseUiState.update { it.copy(account = restoredAccount) }

        if (prefs.hasNeteaseCookie) {
            viewModelScope.launch {
                when (val result = neteaseRepository.refreshAccountInfo()) {
                    is NeteaseResult.Success -> {
                        val account = result.data
                        if (account.isLoggedIn && account.uid != null) {
                            neteaseUiState.update {
                                it.copy(
                                    account = account,
                                    errorMessage = null,
                                    isRiskControlError = false
                                )
                            }
                            loadNeteasePlaylists(account.uid)
                        } else {
                            neteaseUiState.update {
                                it.copy(
                                    account = NeteaseAccountState(),
                                    errorMessage = "网易云登录态已过期，请重新扫码登录",
                                    isRiskControlError = false
                                )
                            }
                        }
                    }

                    is NeteaseResult.Error -> {
                        neteaseUiState.update {
                            it.copy(
                                errorMessage = result.message,
                                isRiskControlError = result.isRiskControl
                            )
                        }
                    }
                }
            }
        } else if (prefs.neteaseUid != null) {
            loadNeteasePlaylists(prefs.neteaseUid)
        }
    }

    fun openNeteaseQrLogin() {
        neteaseUiState.update { it.copy(isQrDialogOpen = true) }
        refreshNeteaseQrLogin()
    }

    fun stopNeteaseQrPolling() {
        qrPollingJob?.cancel()
        qrPollingJob = null
    }

    fun dismissNeteaseQrLogin() {
        stopNeteaseQrPolling()
        neteaseUiState.update {
            it.copy(
                isQrDialogOpen = false,
                qrLoginState = QrLoginState.Idle
            )
        }
    }

    fun refreshNeteaseQrLogin() {
        stopNeteaseQrPolling()
        neteaseUiState.update { it.copy(qrLoginState = QrLoginState.Loading) }
        qrPollingJob = viewModelScope.launch {
            val unikey = when (val keyResult = neteaseRepository.createQrKey()) {
                is NeteaseResult.Error -> {
                    neteaseUiState.update {
                        it.copy(qrLoginState = QrLoginState.Error(keyResult.message))
                    }
                    return@launch
                }

                is NeteaseResult.Success -> keyResult.data
            }

            val qrContent = neteaseRepository.buildQrContentUrl(unikey)
            neteaseUiState.update {
                it.copy(qrLoginState = QrLoginState.Ready(unikey = unikey, qrContent = qrContent))
            }

            while (isActive) {
                delay(QR_POLL_INTERVAL_MS)
                when (val pollResult = neteaseRepository.pollQrStatus(unikey)) {
                    is NeteaseResult.Error -> {
                        neteaseUiState.update {
                            it.copy(qrLoginState = QrLoginState.Error(pollResult.message))
                        }
                        break
                    }

                    is NeteaseResult.Success -> {
                        val poll = pollResult.data
                        when (poll.code) {
                            QR_CODE_EXPIRED -> {
                                neteaseUiState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.Expired(
                                            poll.message.ifBlank { "二维码已过期，请点击刷新" }
                                        )
                                    )
                                }
                                break
                            }

                            QR_CODE_WAITING_SCAN -> {
                                neteaseUiState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.Ready(
                                            unikey = unikey,
                                            qrContent = qrContent
                                        )
                                    )
                                }
                            }

                            QR_CODE_WAITING_CONFIRM -> {
                                neteaseUiState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.WaitingConfirm(
                                            unikey = unikey,
                                            qrContent = qrContent,
                                            nickname = poll.nickname,
                                            avatarUrl = poll.avatarUrl
                                        )
                                    )
                                }
                            }

                            QR_CODE_AUTHORIZED -> {
                                val account = when (val info = neteaseRepository.refreshAccountInfo()) {
                                    is NeteaseResult.Success -> info.data
                                    is NeteaseResult.Error -> {
                                        val latestPrefs = preferencesRepository.preferencesFlow.first()
                                        NeteaseAccountState(
                                            isLoggedIn = true,
                                            uid = latestPrefs.neteaseUid,
                                            nickname = latestPrefs.neteaseNickname ?: poll.nickname,
                                            avatarUrl = latestPrefs.neteaseAvatarUrl ?: poll.avatarUrl,
                                            isPublicUidOnly = false
                                        )
                                    }
                                }
                                neteaseUiState.update {
                                    it.copy(
                                        account = account,
                                        qrLoginState = QrLoginState.Success(account),
                                        errorMessage = null,
                                        isRiskControlError = false
                                    )
                                }
                                showNotice("网易云登录成功")
                                account.uid?.let { loadNeteasePlaylists(it) }
                                delay(QR_SUCCESS_DISMISS_DELAY_MS)
                                neteaseUiState.update {
                                    it.copy(
                                        isQrDialogOpen = false,
                                        qrLoginState = QrLoginState.Idle
                                    )
                                }
                                break
                            }

                            else -> {
                                neteaseUiState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.Error(
                                            poll.message.ifBlank { "扫码登录异常（状态码 ${poll.code}）" }
                                        )
                                    )
                                }
                                break
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshNeteasePlaylists() {
        val currentUid = neteaseUiState.value.account.uid ?: uiState.value.preferences.neteaseUid
        if (currentUid != null) {
            loadNeteasePlaylists(currentUid)
            return
        }
        if (uiState.value.preferences.hasNeteaseCookie) {
            viewModelScope.launch {
                neteaseUiState.update {
                    it.copy(isLoadingPlaylists = true, errorMessage = null, isRiskControlError = false)
                }
                when (val accountResult = neteaseRepository.refreshAccountInfo()) {
                    is NeteaseResult.Success -> {
                        val account = accountResult.data
                        neteaseUiState.update {
                            it.copy(
                                account = account,
                                isLoadingPlaylists = false
                            )
                        }
                        val uid = account.uid
                        if (uid != null) {
                            loadNeteasePlaylists(uid)
                        } else {
                            showNotice("未能获取网易云账号信息，请重新登录")
                        }
                    }

                    is NeteaseResult.Error -> {
                        neteaseUiState.update {
                            it.copy(
                                isLoadingPlaylists = false,
                                errorMessage = accountResult.message,
                                isRiskControlError = accountResult.isRiskControl
                            )
                        }
                        showNotice(accountResult.message)
                    }
                }
            }
        } else {
            showNotice("请先扫码登录网易云或设置公开 UID")
        }
    }

    private fun loadNeteasePlaylists(uid: Long) {
        playlistLoadJob?.cancel()
        playlistLoadJob = viewModelScope.launch {
            neteaseUiState.update {
                it.copy(
                    isLoadingPlaylists = true,
                    errorMessage = null,
                    isRiskControlError = false
                )
            }
            when (val result = neteaseRepository.getUserPlaylists(uid)) {
                is NeteaseResult.Error -> {
                    neteaseUiState.update {
                        it.copy(
                            isLoadingPlaylists = false,
                            errorMessage = result.message,
                            isRiskControlError = result.isRiskControl
                        )
                    }
                    showNotice(result.message)
                }

                is NeteaseResult.Success -> {
                    val playlists = result.data
                    val existingSelected = neteaseUiState.value.selectedPlaylistId
                    val targetPlaylistId = existingSelected?.takeIf { id ->
                        playlists.any { it.id == id }
                    } ?: playlists.firstOrNull()?.id

                    neteaseUiState.update {
                        it.copy(
                            playlists = playlists,
                            selectedPlaylistId = targetPlaylistId,
                            tracks = if (targetPlaylistId == null) emptyList() else it.tracks,
                            isLoadingMoreTracks = false,
                            totalPlaylistTrackCount = if (targetPlaylistId == null) 0 else it.totalPlaylistTrackCount,
                            isLoadingPlaylists = false,
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }

                    if (targetPlaylistId != null) {
                        selectNeteasePlaylist(targetPlaylistId)
                    } else {
                        musicPlayerController.setNeteaseTracks(emptyList())
                    }
                }
            }
        }
    }

    fun selectNeteasePlaylist(playlistId: Long) {
        playlistTracksLoadJob?.cancel()
        neteaseUiState.update {
            it.copy(
                selectedPlaylistId = playlistId,
                isLoadingTracks = true,
                isLoadingMoreTracks = false,
                totalPlaylistTrackCount = 0,
                errorMessage = null,
                isRiskControlError = false
            )
        }
        playlistTracksLoadJob = viewModelScope.launch {
            var hasRenderedFirstBatch = false
            var loadedCount = 0
            val result = neteaseRepository.getPlaylistTracksInBatches(
                playlistId = playlistId,
                onBatchLoaded = { tracks, totalCount, isComplete ->
                    if (neteaseUiState.value.selectedPlaylistId != playlistId) return@getPlaylistTracksInBatches
                    hasRenderedFirstBatch = true
                    loadedCount = tracks.size
                    neteaseUiState.update {
                        it.copy(
                            tracks = tracks,
                            isLoadingTracks = false,
                            isLoadingMoreTracks = !isComplete,
                            totalPlaylistTrackCount = totalCount,
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }
                    musicPlayerController.setNeteaseTracks(tracks)
                }
            )
            if (neteaseUiState.value.selectedPlaylistId != playlistId) return@launch
            when (result) {
                is NeteaseResult.Error -> {
                    if (hasRenderedFirstBatch) {
                        // 首批已渲染，后台补齐失败时保留现有曲目与可播队列，避免打断当前列表
                        neteaseUiState.update {
                            it.copy(
                                isLoadingTracks = false,
                                isLoadingMoreTracks = false
                            )
                        }
                        showNotice("已加载前 $loadedCount 首，剩余曲目加载失败：${result.message}")
                    } else {
                        neteaseUiState.update {
                            it.copy(
                                isLoadingTracks = false,
                                isLoadingMoreTracks = false,
                                totalPlaylistTrackCount = 0,
                                errorMessage = result.message,
                                isRiskControlError = result.isRiskControl
                            )
                        }
                        showNotice(result.message)
                    }
                }

                is NeteaseResult.Success -> {
                    val tracks = result.data
                    neteaseUiState.update {
                        it.copy(
                            tracks = tracks,
                            isLoadingTracks = false,
                            isLoadingMoreTracks = false,
                            totalPlaylistTrackCount = maxOf(it.totalPlaylistTrackCount, tracks.size),
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }
                    musicPlayerController.setNeteaseTracks(tracks)
                }
            }
        }
    }

    fun playNeteaseTrack(track: AudioTrack) {
        musicPlayerController.setNeteaseTracks(neteaseUiState.value.tracks)
        musicPlayerController.playTrack(track)
    }

    fun applyNeteasePublicUid(rawUid: String) {
        val uid = rawUid.trim().toLongOrNull()?.takeIf { it > 0L }
        if (uid == null) {
            showNotice("请输入有效的数字 UID")
            return
        }
        viewModelScope.launch {
            playlistLoadJob?.cancel()
            playlistTracksLoadJob?.cancel()
            neteaseRepository.applyPublicUid(uid)
            neteaseUiState.update {
                it.copy(
                    account = NeteaseAccountState(
                        isLoggedIn = false,
                        uid = uid,
                        isPublicUidOnly = true
                    ),
                    playlists = emptyList(),
                    selectedPlaylistId = null,
                    tracks = emptyList(),
                    isLoadingMoreTracks = false,
                    totalPlaylistTrackCount = 0,
                    errorMessage = null,
                    isRiskControlError = false
                )
            }
            musicPlayerController.setNeteaseTracks(emptyList())
            showNotice("已绑定公开 UID：$uid")
            loadNeteasePlaylists(uid)
        }
    }

    fun applyNeteaseManualCookie(rawCookie: String) {
        if (rawCookie.isBlank()) {
            showNotice("请输入有效的网易云 Cookie")
            return
        }
        viewModelScope.launch {
            neteaseUiState.update {
                it.copy(
                    isLoadingPlaylists = true,
                    errorMessage = null,
                    isRiskControlError = false
                )
            }
            when (val result = neteaseRepository.applyManualCookie(rawCookie)) {
                is NeteaseResult.Error -> {
                    neteaseUiState.update {
                        it.copy(
                            isLoadingPlaylists = false,
                            errorMessage = result.message,
                            isRiskControlError = result.isRiskControl
                        )
                    }
                    showNotice(result.message)
                }

                is NeteaseResult.Success -> {
                    val account = result.data
                    neteaseUiState.update {
                        it.copy(
                            account = account,
                            isLoadingPlaylists = false,
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }
                    showNotice("网易云 Cookie 校验成功")
                    account.uid?.let { loadNeteasePlaylists(it) }
                }
            }
        }
    }

    fun logoutNetease() {
        stopNeteaseQrPolling()
        playlistLoadJob?.cancel()
        playlistTracksLoadJob?.cancel()
        viewModelScope.launch {
            neteaseRepository.logout()
            neteaseUiState.value = NeteaseUiState()
            musicPlayerController.setNeteaseTracks(emptyList())
            showNotice("已退出网易云账号")
        }
    }

    fun updateNeteaseQuality(level: NeteaseQualityLevel) {
        viewModelScope.launch {
            preferencesRepository.setNeteaseQualityLevel(level)
            neteaseRepository.clearStreamCache()
            showNotice("网易云播放音质已切换为「${level.label}」")
        }
    }

    fun setSkipVipPreview(skip: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSkipVipPreview(skip)
        }
    }

    fun updateLyricStyle(config: LyricStyleConfig) {
        val safe = config.sanitized()
        viewModelScope.launch {
            preferencesRepository.setLyricStyle(safe)
        }
    }

    // === 签到打卡、本地 JSON 备份与脱敏诊断（Phase 6）===

    fun showBannerMessage(message: String) {
        showNotice(message)
    }

    fun updateBackupStatusMessage(message: String?) {
        transientState.update { it.copy(backupStatusMessage = message) }
    }

    fun saveDailyCheckIn(mood: CheckInMood, note: String) {
        val wasCheckedInToday = uiState.value.todayCheckIn != null
        viewModelScope.launch {
            runCatching {
                checkInRepository.saveCheckIn(mood = mood, note = note)
            }.onSuccess {
                val message = if (wasCheckedInToday) {
                    "今日签到已更新（${mood.emoji} ${mood.label}）"
                } else {
                    "今日签到完成（${mood.emoji} ${mood.label}）"
                }
                showBannerMessage(message)
            }.onFailure { error ->
                showBannerMessage(
                    error.message?.takeIf { it.isNotBlank() } ?: "保存签到记录失败，请重试"
                )
            }
        }
    }

    suspend fun exportBackupJson(appVersionName: String): Result<String> {
        if (transientState.value.isBackupBusy) {
            return Result.failure(IllegalStateException("备份任务正在进行中，请稍候"))
        }
        transientState.update { it.copy(isBackupBusy = true) }
        return try {
            val rawJson = withContext(Dispatchers.IO) {
                backupRepository.exportBackupJson(appVersionName = appVersionName)
            }
            val msg = "已导出脱敏 JSON 备份（不含网易云 Cookie 与壁纸路径）"
            transientState.update { it.copy(backupStatusMessage = msg) }
            showBannerMessage(msg)
            Result.success(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = "导出备份失败：${e.message?.takeIf { it.isNotBlank() } ?: "未知错误"}"
            transientState.update { it.copy(backupStatusMessage = msg) }
            showBannerMessage(msg)
            Result.failure(e)
        } finally {
            transientState.update { it.copy(isBackupBusy = false) }
        }
    }

    fun importBackupJson(rawJson: String, mode: BackupRestoreMode) {
        if (transientState.value.isBackupBusy) {
            showBannerMessage("备份任务正在进行中，请稍候")
            return
        }
        viewModelScope.launch {
            transientState.update { it.copy(isBackupBusy = true) }
            try {
                val result = withContext(Dispatchers.IO) {
                    backupRepository.importBackupJson(rawJson = rawJson, mode = mode)
                }
                result.onSuccess { restoreResult ->
                    val updatedPrefs = preferencesRepository.preferencesFlow.first()
                    musicPlayerController.setVolume(updatedPrefs.musicVolume)
                    whiteNoiseMixerEngine.restoreState(
                        enabledIds = updatedPrefs.enabledWhiteNoises,
                        volumes = updatedPrefs.whiteNoiseVolumes,
                        masterVolume = updatedPrefs.whiteNoiseMasterVolume
                    )
                    val msg = restoreResult.summaryMessage.ifBlank {
                        "已通过${mode.label}恢复 ${restoreResult.totalImportedCount} 条数据"
                    }
                    transientState.update { it.copy(backupStatusMessage = msg) }
                    showBannerMessage(msg)
                }.onFailure { error ->
                    val msg = error.message?.takeIf { it.isNotBlank() } ?: "导入备份失败"
                    transientState.update { it.copy(backupStatusMessage = msg) }
                    showBannerMessage(msg)
                }
            } finally {
                transientState.update { it.copy(isBackupBusy = false) }
            }
        }
    }

    fun buildDiagnosticsReport(
        context: Context,
        windowWidthDp: Int,
        windowHeightDp: Int
    ): DiagnosticsReport {
        val current = uiState.value
        val snapshot = DiagnosticsHelper.collectSnapshot(
            context = context,
            preferences = current.preferences,
            windowWidthDp = windowWidthDp,
            windowHeightDp = windowHeightDp,
            musicPlayerState = current.musicState
        )
        return DiagnosticsHelper.buildDiagnosticsReport(snapshot)
    }

    override fun onCleared() {
        super.onCleared()
        stopNeteaseQrPolling()
        playlistLoadJob?.cancel()
        playlistTracksLoadJob?.cancel()
        lyricsLoadJob?.cancel()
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
                    checkInRepository = container.checkInRepository,
                    backupRepository = container.backupRepository,
                    pomodoroEngine = container.pomodoroEngine,
                    localMusicRepository = container.localMusicRepository,
                    neteaseRepository = container.neteaseRepository,
                    musicPlayerController = container.musicPlayerController,
                    whiteNoiseMixerEngine = container.whiteNoiseMixerEngine,
                    customWallpaperManager = container.customWallpaperManager
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        private const val SLIDER_PERSIST_DEBOUNCE_MS = 80L
        private const val QR_POLL_INTERVAL_MS = 2_000L
        private const val QR_SUCCESS_DISMISS_DELAY_MS = 650L
        private const val QR_CODE_EXPIRED = 800
        private const val QR_CODE_WAITING_SCAN = 801
        private const val QR_CODE_WAITING_CONFIRM = 802
        private const val QR_CODE_AUTHORIZED = 803
    }
}
