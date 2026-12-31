package com.cozydesk.app.ui.workspace

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cozydesk.app.core.audio.AudioSleepTimerEngine
import com.cozydesk.app.core.audio.MusicPlayerController
import com.cozydesk.app.core.audio.PomodoroAudioLinkageController
import com.cozydesk.app.core.audio.SleepTimerScope
import com.cozydesk.app.core.audio.SleepTimerState
import com.cozydesk.app.core.audio.WhiteNoiseMixerEngine
import com.cozydesk.app.core.di.AppContainer
import com.cozydesk.app.core.diagnostics.DiagnosticsHelper
import com.cozydesk.app.core.timer.PomodoroTimerEngine
import com.cozydesk.app.data.repository.AutoBackupManager
import com.cozydesk.app.data.repository.AutoBackupOutcome
import com.cozydesk.app.data.repository.AutoBackupTrigger
import com.cozydesk.app.data.repository.BackupRepository
import com.cozydesk.app.data.repository.QuickNoteConflict
import com.cozydesk.app.data.repository.QuickNoteConflictResolution
import com.cozydesk.app.data.repository.CheckInRepository
import com.cozydesk.app.data.repository.CountdownEventRepository
import com.cozydesk.app.data.repository.CustomWallpaperManager
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.LocalCalendarClock
import com.cozydesk.app.data.repository.LocalLyricsReader
import com.cozydesk.app.data.repository.LocalMusicRepository
import com.cozydesk.app.data.repository.MusicImportResult
import com.cozydesk.app.data.repository.NeteaseRepository
import com.cozydesk.app.data.repository.QuickNoteRepository
import com.cozydesk.app.data.repository.ScratchpadStore
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupRestoreResult
import com.cozydesk.app.domain.model.BreakAudioBehavior
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.CountdownEvent
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.DeskCompanionUiState
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.DiagnosticsReport
import com.cozydesk.app.domain.model.FocusSessionRecord
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.QuickNote
import com.cozydesk.app.domain.model.RecentCheckInRecord
import com.cozydesk.app.domain.model.ScratchpadDocument
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TaskRepeatRule
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.ui.workspace.coordinator.AudioLinkageActions
import com.cozydesk.app.ui.workspace.coordinator.AutoBackupPort
import com.cozydesk.app.ui.workspace.coordinator.BackupPort
import com.cozydesk.app.ui.workspace.coordinator.CheckInStorePort
import com.cozydesk.app.ui.workspace.coordinator.CompanionPreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.CompanionTaskPort
import com.cozydesk.app.ui.workspace.coordinator.CountdownStorePort
import com.cozydesk.app.ui.workspace.coordinator.DeskCompanionActions
import com.cozydesk.app.ui.workspace.coordinator.DeskCompanionCoordinator
import com.cozydesk.app.ui.workspace.coordinator.FocusPreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.FocusTaskCoordinator
import com.cozydesk.app.ui.workspace.coordinator.InsightsBackupCoordinator
import com.cozydesk.app.ui.workspace.coordinator.LocalMusicLibraryPort
import com.cozydesk.app.ui.workspace.coordinator.MusicActions
import com.cozydesk.app.ui.workspace.coordinator.MusicLibraryCoordinator
import com.cozydesk.app.ui.workspace.coordinator.MusicPlaybackPort
import com.cozydesk.app.ui.workspace.coordinator.MusicPreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.MusicScanResult
import com.cozydesk.app.ui.workspace.coordinator.NeteaseActions
import com.cozydesk.app.ui.workspace.coordinator.NeteasePlaybackPort
import com.cozydesk.app.ui.workspace.coordinator.NeteasePreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.NeteaseSessionCoordinator
import com.cozydesk.app.ui.workspace.coordinator.NeteaseSessionPort
import com.cozydesk.app.ui.workspace.coordinator.PomodoroPort
import com.cozydesk.app.ui.workspace.coordinator.QuickNoteStorePort
import com.cozydesk.app.ui.workspace.coordinator.ScratchpadStorePort
import com.cozydesk.app.ui.workspace.coordinator.ShellPreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.SleepTimerActions
import com.cozydesk.app.ui.workspace.coordinator.TaskStorePort
import com.cozydesk.app.ui.workspace.coordinator.WallpaperImportPort
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoiseActions
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoiseCoordinator
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoiseMixerPort
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoisePreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.WorkspaceShellCoordinator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 真正需要 Activity / SAF / 权限 / 剪贴板 / Intent 宿主的 8 个平台钩子。
 */
@Immutable
data class PlatformActionHooks(
    val onPickCustomWallpaper: () -> Unit,
    val onTogglePomodoroStartPause: () -> Unit,
    val onImportMusicFolder: () -> Unit,
    val onImportSingleMusicFiles: () -> Unit,
    val onExportBackupJson: () -> Unit,
    val onImportBackupJson: (BackupRestoreMode) -> Unit,
    val onCopyDiagnostics: () -> Unit,
    val onOpenGitHubBugIssue: () -> Unit,
    val onPickAutoBackupFolder: () -> Unit = {}
)

/**
 * 薄协调器 ViewModel：将 6 个纯 Kotlin 深模块协调器通过适配器连接到 `AppContainer` 仓库与引擎，
 * 并把它们的状态流聚合为单一可信的 [WorkspaceUiState] (UDF)。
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
    private val customWallpaperManager: CustomWallpaperManager? = null,
    private val pomodoroAudioLinkageController: PomodoroAudioLinkageController? = null,
    private val audioSleepTimerEngine: AudioSleepTimerEngine? = null,
    private val localLyricsReader: LocalLyricsReader? = null,
    private val calendarClock: LocalCalendarClock = LocalCalendarClock(),
    private val quickNoteRepository: QuickNoteRepository? = null,
    private val countdownEventRepository: CountdownEventRepository? = null,
    private val scratchpadStore: ScratchpadStore? = null,
    private val autoBackupManager: AutoBackupManager? = null
) : ViewModel() {

    private val shellCoordinator = WorkspaceShellCoordinator(
        scope = viewModelScope,
        preferencesPort = object : ShellPreferencesPort {
            override val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow
            override suspend fun setNavRailCollapsed(collapsed: Boolean) =
                preferencesRepository.setNavRailCollapsed(collapsed)
            override suspend fun setMusicDrawerOpen(open: Boolean) =
                preferencesRepository.setMusicDrawerOpen(open)
            override suspend fun setNightMode(isNight: Boolean) =
                preferencesRepository.setNightMode(isNight)
            override suspend fun setSelectedScene(scene: DeskScene) =
                preferencesRepository.setSelectedScene(scene)
            override suspend fun setCustomWallpaper(path: String?, selectImmediately: Boolean) =
                preferencesRepository.setCustomWallpaper(path, selectImmediately)
            override suspend fun setCustomWallpaperScrimAlpha(alpha: Float) =
                preferencesRepository.setCustomWallpaperScrimAlpha(alpha)
            override suspend fun setCustomWallpaperUseDarkTheme(useDark: Boolean) =
                preferencesRepository.setCustomWallpaperUseDarkTheme(useDark)
            override suspend fun setStaticBackgroundPowerSave(enabled: Boolean) =
                preferencesRepository.setStaticBackgroundPowerSave(enabled)
            override suspend fun setKeepScreenOn(keepOn: Boolean) =
                preferencesRepository.setKeepScreenOn(keepOn)
        },
        wallpaperImportPort = customWallpaperManager?.let { manager ->
            object : WallpaperImportPort {
                override suspend fun importWallpaperFromUri(uriString: String): Result<String> =
                    manager.importWallpaperFromUri(Uri.parse(uriString))
                override suspend fun clearCustomWallpapers() {
                    manager.clearCustomWallpapers()
                }
            }
        }
    )

    private val focusTaskCoordinator = FocusTaskCoordinator(
        scope = viewModelScope,
        pomodoroPort = object : PomodoroPort {
            override val state: StateFlow<PomodoroTimerState> = pomodoroEngine.state
            override val events: Flow<String> = pomodoroEngine.events
            override fun setActiveTask(taskId: Long?, taskTitle: String?) =
                pomodoroEngine.setActiveTask(taskId, taskTitle)
            override fun selectMode(mode: PomodoroMode) = pomodoroEngine.selectMode(mode)
            override fun toggleStartPause() = pomodoroEngine.toggleStartPause()
            override fun reset() = pomodoroEngine.reset()
            override fun skipPhase() = pomodoroEngine.skipPhase()
            override fun finishStopwatchAndRecord() = pomodoroEngine.finishStopwatchAndRecord()
            override fun setCustomDurationMinutes(minutes: Int, saveAsDefault: Boolean) =
                pomodoroEngine.setCustomDurationMinutes(minutes, saveAsDefault)
        },
        taskStorePort = object : TaskStorePort {
            override fun observeAllTasks(): Flow<List<StudyTask>> = taskRepository.observeAllTasks()
            override fun observeTodayStats(): Flow<TodayFocusStats> =
                focusSessionRepository.observeTodayStats()
            override suspend fun addTask(
                title: String,
                subjectTag: String?,
                estimatedPomodoros: Int
            ): Long = taskRepository.addTask(title, subjectTag, estimatedPomodoros)
            override suspend fun addRecurringTask(
                title: String,
                subjectTag: String?,
                estimatedPomodoros: Int,
                repeatRule: TaskRepeatRule,
                repeatDaysMask: Int,
                isPinned: Boolean
            ): Long = taskRepository.addTask(
                title = title,
                subjectTag = subjectTag,
                estimatedPomodoros = estimatedPomodoros,
                repeatRule = repeatRule,
                repeatDaysMask = repeatDaysMask,
                isPinned = isPinned
            )
            override suspend fun updateTask(task: StudyTask) = taskRepository.updateTask(task)
            override suspend fun toggleTaskCompleted(task: StudyTask) =
                taskRepository.toggleTaskCompleted(task)
            override suspend fun toggleTaskPinned(task: StudyTask) =
                taskRepository.toggleTaskPinned(task)
            override suspend fun updateTasksSortOrder(tasks: List<StudyTask>) =
                taskRepository.updateTasksSortOrder(tasks)
            override suspend fun resetDueRecurringTasks(todayEpochDay: Long): Int =
                taskRepository.resetDueRecurringTasks(todayEpochDay = todayEpochDay)
            override suspend fun deleteTask(taskId: Long) = taskRepository.deleteTask(taskId)
            override suspend fun clearCompletedTasks() = taskRepository.clearCompletedTasks()
        },
        preferencesPort = object : FocusPreferencesPort {
            override val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow
            override suspend fun setActiveFocusTaskId(taskId: Long?) =
                preferencesRepository.setActiveFocusTaskId(taskId)
            override suspend fun setFocusMinutes(minutes: Int) =
                preferencesRepository.setFocusMinutes(minutes)
            override suspend fun setShortBreakMinutes(minutes: Int) =
                preferencesRepository.setShortBreakMinutes(minutes)
            override suspend fun setLongBreakMinutes(minutes: Int) =
                preferencesRepository.setLongBreakMinutes(minutes)
            override suspend fun setEnableSoundAlert(enabled: Boolean) =
                preferencesRepository.setEnableSoundAlert(enabled)
            override suspend fun setEnableVibration(enabled: Boolean) =
                preferencesRepository.setEnableVibration(enabled)
            override suspend fun setDailyFocusGoalMinutes(minutes: Int) =
                preferencesRepository.setDailyFocusGoalMinutes(minutes)
            override suspend fun setWeeklyFocusGoalMinutes(minutes: Int) =
                preferencesRepository.setWeeklyFocusGoalMinutes(minutes)
        },
        onNotice = shellCoordinator::showNotice,
        onOpenFocusSpace = shellCoordinator::openFocusSpace,
        calendarClock = calendarClock
    )

    private val musicCoordinator = MusicLibraryCoordinator(
        scope = viewModelScope,
        playbackPort = object : MusicPlaybackPort {
            override val state: StateFlow<MusicPlayerState> = musicPlayerController.state
            override val invalidTrackUris: Flow<String> = musicPlayerController.invalidTrackUris
            override val events: Flow<String> = musicPlayerController.events
            override fun setSource(source: MusicSourceType) = musicPlayerController.setSource(source)
            override fun setVolume(volume: Float) = musicPlayerController.setVolume(volume)
            override fun syncLocalPlaylist(
                tracks: List<AudioTrack>,
                authorizedFolders: List<AuthorizedMusicFolder>,
                isScanning: Boolean
            ) = musicPlayerController.syncLocalPlaylist(tracks, authorizedFolders, isScanning)
            override fun selectFolderFilter(folderUri: String?) =
                musicPlayerController.selectFolderFilter(folderUri)
            override fun playTrack(track: AudioTrack) = musicPlayerController.playTrack(track)
            override fun enqueuePlayNext(track: AudioTrack) =
                musicPlayerController.enqueuePlayNext(track)
            override fun playQueueItemAt(index: Int) =
                musicPlayerController.playQueueItemAt(index)
            override fun removeFromQueueAt(index: Int) =
                musicPlayerController.removeFromQueueAt(index)
            override fun clearQueue() = musicPlayerController.clearQueue()
            override fun removeLocalTrack(uri: String) = musicPlayerController.removeLocalTrack(uri)
            override fun togglePlayPause() = musicPlayerController.togglePlayPause()
            override fun seekTo(positionMs: Long) = musicPlayerController.seekTo(positionMs)
            override fun skipToNext() = musicPlayerController.skipToNext()
            override fun skipToPrevious() = musicPlayerController.skipToPrevious()
            override fun cycleRepeatMode() = musicPlayerController.cycleRepeatMode()
        },
        libraryPort = object : LocalMusicLibraryPort {
            override fun observeAllTracks(): Flow<List<AudioTrack>> =
                localMusicRepository.observeAllTracks()
            override suspend fun removeInvalidTrack(uri: String) =
                localMusicRepository.removeInvalidTrack(uri)
            override suspend fun rescanAuthorizedFolders(
                folders: List<AuthorizedMusicFolder>
            ): MusicScanResult = localMusicRepository.rescanAuthorizedFolders(folders).toScanResult()
            override suspend fun importFolder(treeUri: String): MusicScanResult =
                localMusicRepository.importFolder(Uri.parse(treeUri)).toScanResult()
            override suspend fun importSingleFiles(uris: List<String>): MusicScanResult =
                localMusicRepository.importSingleFiles(uris.map(Uri::parse)).toScanResult()
            override suspend fun removeFolder(folderUri: String) =
                localMusicRepository.removeFolder(folderUri)
            override suspend fun deleteLocalTrack(uri: String): Boolean =
                localMusicRepository.deleteLocalTrack(uri)
        },
        preferencesPort = object : MusicPreferencesPort {
            override val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow
            override suspend fun setDefaultMusicSource(source: MusicSourceType) =
                preferencesRepository.setDefaultMusicSource(source)
            override suspend fun setMusicVolume(volume: Float) =
                preferencesRepository.setMusicVolume(volume)
        },
        onNotice = shellCoordinator::showNotice
    )

    private val whiteNoiseCoordinator = WhiteNoiseCoordinator(
        scope = viewModelScope,
        mixerPort = object : WhiteNoiseMixerPort {
            override val state: StateFlow<WhiteNoiseState> = whiteNoiseMixerEngine.state
            override fun restoreState(
                enabledIds: Set<String>,
                volumes: Map<String, Float>,
                masterVolume: Float
            ) = whiteNoiseMixerEngine.restoreState(enabledIds, volumes, masterVolume)
            override fun toggleTrack(id: WhiteNoiseId) = whiteNoiseMixerEngine.toggleTrack(id)
            override fun setTrackVolume(id: WhiteNoiseId, volume: Float) =
                whiteNoiseMixerEngine.setTrackVolume(id, volume)
            override fun setMasterVolume(volume: Float) =
                whiteNoiseMixerEngine.setMasterVolume(volume)
            override fun turnOffAll() = whiteNoiseMixerEngine.turnOffAll()
        },
        preferencesPort = object : WhiteNoisePreferencesPort {
            override val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow
            override suspend fun applyWhiteNoiseSnapshot(snapshot: WhiteNoiseSnapshot) =
                preferencesRepository.applyWhiteNoiseSnapshot(snapshot)
            override suspend fun setWhiteNoiseTrackState(
                id: String,
                enabled: Boolean,
                volume: Float
            ) = preferencesRepository.setWhiteNoiseTrackState(id, enabled, volume)
            override suspend fun setWhiteNoiseMasterVolume(volume: Float) =
                preferencesRepository.setWhiteNoiseMasterVolume(volume)
            override suspend fun setLastWhiteNoiseToggleSnapshot(snapshot: WhiteNoiseSnapshot?) =
                preferencesRepository.setLastWhiteNoiseToggleSnapshot(snapshot)
            override suspend fun turnOffAllWhiteNoises() =
                preferencesRepository.turnOffAllWhiteNoises()
            override suspend fun setActiveWhiteNoisePresetSlot(slotIndex: Int?) =
                preferencesRepository.setActiveWhiteNoisePresetSlot(slotIndex)
            override suspend fun saveWhiteNoisePreset(
                slotIndex: Int,
                snapshot: WhiteNoiseSnapshot
            ) = preferencesRepository.saveWhiteNoisePreset(slotIndex, snapshot)
            override suspend fun clearWhiteNoisePreset(slotIndex: Int) =
                preferencesRepository.clearWhiteNoisePreset(slotIndex)
        },
        onNotice = shellCoordinator::showNotice
    )

    private val neteaseCoordinator = NeteaseSessionCoordinator(
        scope = viewModelScope,
        sessionPort = object : NeteaseSessionPort {
            override suspend fun createQrKey(): NeteaseResult<String> =
                neteaseRepository.createQrKey()
            override fun buildQrContentUrl(unikey: String): String =
                neteaseRepository.buildQrContentUrl(unikey)
            override suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult> =
                neteaseRepository.pollQrStatus(unikey)
            override suspend fun refreshAccountInfo(): NeteaseResult<NeteaseAccountState> =
                neteaseRepository.refreshAccountInfo()
            override suspend fun applyManualCookie(rawCookie: String): NeteaseResult<NeteaseAccountState> =
                neteaseRepository.applyManualCookie(rawCookie)
            override suspend fun applyPublicUid(uid: Long) = neteaseRepository.applyPublicUid(uid)
            override suspend fun logout() = neteaseRepository.logout()
            override suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>> =
                neteaseRepository.getUserPlaylists(uid)
            override suspend fun getPlaylistTracksInBatches(
                playlistId: Long,
                onBatchLoaded: suspend (tracks: List<AudioTrack>, totalCount: Int, isComplete: Boolean) -> Unit
            ): NeteaseResult<List<AudioTrack>> = neteaseRepository.getPlaylistTracksInBatches(
                playlistId = playlistId,
                onBatchLoaded = onBatchLoaded
            )
            override suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics> =
                neteaseRepository.getSongLyrics(songId)
            override fun clearStreamCache() = neteaseRepository.clearStreamCache()
        },
        playbackPort = object : NeteasePlaybackPort {
            override val currentTrackFlow: Flow<AudioTrack?> =
                musicPlayerController.state.map { it.currentTrack }
            override fun setNeteaseTracks(tracks: List<AudioTrack>) =
                musicPlayerController.setNeteaseTracks(tracks)
            override fun playTrack(track: AudioTrack) = musicPlayerController.playTrack(track)
        },
        preferencesPort = object : NeteasePreferencesPort {
            override val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow
            override suspend fun setNeteaseQualityLevel(level: NeteaseQualityLevel) =
                preferencesRepository.setNeteaseQualityLevel(level)
            override suspend fun setSkipVipPreview(skip: Boolean) =
                preferencesRepository.setSkipVipPreview(skip)
            override suspend fun setLyricStyle(config: LyricStyleConfig) =
                preferencesRepository.setLyricStyle(config)
        },
        onNotice = shellCoordinator::showNotice,
        localLyricsLoader = localLyricsReader?.let { reader ->
            { track -> reader.loadLyricsForTrack(track) }
        }
    )

    private val insightsBackupCoordinator = InsightsBackupCoordinator(
        checkInStore = object : CheckInStorePort {
            override fun observeStats(): Flow<CheckInStats> = checkInRepository.observeStats()
            override fun observeTodayCheckIn(): Flow<DailyCheckIn?> =
                checkInRepository.observeTodayCheckIn()
            override fun observeAllCheckIns(): Flow<List<DailyCheckIn>> =
                checkInRepository.observeAllCheckIns()
            override fun observeHeatmap365(): Flow<List<HeatmapCell>> =
                checkInRepository.observeHeatmap365()
            override fun observeRecentRecords(): Flow<List<RecentCheckInRecord>> =
                checkInRepository.observeRecentRecords()
            override suspend fun saveCheckIn(mood: CheckInMood, note: String) =
                checkInRepository.saveCheckIn(mood = mood, note = note)
        },
        backupPort = object : BackupPort {
            override suspend fun exportBackupJson(appVersionName: String): String =
                backupRepository.exportBackupJson(appVersionName = appVersionName)
            override suspend fun inspectMergeNoteConflicts(rawJson: String): Result<List<QuickNoteConflict>> =
                backupRepository.inspectMergeNoteConflicts(rawJson = rawJson)
            override suspend fun importBackupJson(
                rawJson: String,
                mode: BackupRestoreMode,
                noteConflictResolutions: Map<String, QuickNoteConflictResolution>
            ): Result<BackupRestoreResult> =
                backupRepository.importBackupJson(
                    rawJson = rawJson,
                    mode = mode,
                    noteConflictResolutions = noteConflictResolutions
                )
        },
        weeklyFocusMinutesFlow = focusSessionRepository.observeWeeklyFocusMinutes(),
        focusSessionsFlow = focusSessionRepository.observeAllSessions().map { list ->
            list.map {
                FocusSessionRecord(
                    taskId = it.taskId,
                    mode = it.mode,
                    durationSeconds = it.durationSeconds,
                    completedAt = it.completedAt
                )
            }
        },
        scope = viewModelScope,
        onNotice = shellCoordinator::showNotice,
        onPreferencesRestored = {
            val updatedPrefs = preferencesRepository.preferencesFlow.first()
            musicCoordinator.applyRestoredPreferences(updatedPrefs)
            whiteNoiseCoordinator.applyRestoredPreferences(updatedPrefs)
        },
        autoBackupPort = autoBackupManager?.let { manager ->
            object : AutoBackupPort {
                override suspend fun setEnabled(enabled: Boolean) =
                    preferencesRepository.setAutoBackupEnabled(enabled)
                override suspend fun setRetentionCount(count: Int) =
                    preferencesRepository.setAutoBackupRetentionCount(count)
                override suspend fun selectFolder(treeUriString: String): Result<String> =
                    manager.selectBackupFolder(treeUriString)
                override suspend fun trigger(trigger: AutoBackupTrigger): AutoBackupOutcome =
                    manager.triggerAutoBackup(trigger)
            }
        }
    )

    private val companionCoordinator: DeskCompanionCoordinator? =
        if (quickNoteRepository != null && countdownEventRepository != null && scratchpadStore != null) {
            DeskCompanionCoordinator(
                scope = viewModelScope,
                quickNotePort = object : QuickNoteStorePort {
                    override fun observeAllNotes(): Flow<List<QuickNote>> =
                        quickNoteRepository.observeAllNotes()
                    override suspend fun addNote(content: String): Long =
                        quickNoteRepository.addNote(content)
                    override suspend fun markConvertedToTask(noteId: Long) =
                        quickNoteRepository.markConvertedToTask(noteId)
                    override suspend fun deleteNote(noteId: Long) =
                        quickNoteRepository.deleteNote(noteId)
                },
                countdownPort = object : CountdownStorePort {
                    override fun observeAllEvents(): Flow<List<CountdownEvent>> =
                        countdownEventRepository.observeAllEvents()
                    override fun observeTodayEpochDay(): Flow<Long> =
                        countdownEventRepository.observeTodayEpochDay()
                    override fun currentEpochDay(): Long =
                        countdownEventRepository.currentEpochDay()
                    override suspend fun addEvent(
                        title: String,
                        targetEpochDay: Long,
                        tag: String?,
                        isFocus: Boolean
                    ): Long = countdownEventRepository.addEvent(title, targetEpochDay, tag, isFocus)
                    override suspend fun updateEvent(event: CountdownEvent) =
                        countdownEventRepository.updateEvent(event)
                    override suspend fun setFocusEvent(eventId: Long) =
                        countdownEventRepository.setFocusEvent(eventId)
                    override suspend fun clearFocusEvent() =
                        countdownEventRepository.clearFocusEvent()
                    override suspend fun deleteEvent(eventId: Long) =
                        countdownEventRepository.deleteEvent(eventId)
                },
                scratchpadPort = object : ScratchpadStorePort {
                    override fun load(): ScratchpadDocument = scratchpadStore.load()
                    override fun save(document: ScratchpadDocument) = scratchpadStore.save(document)
                },
                taskPort = object : CompanionTaskPort {
                    override suspend fun addTask(
                        title: String,
                        subjectTag: String?,
                        estimatedPomodoros: Int
                    ): Long = taskRepository.addTask(title, subjectTag, estimatedPomodoros)
                },
                preferencesPort = object : CompanionPreferencesPort {
                    override suspend fun setShowFocusCountdownPill(show: Boolean) =
                        preferencesRepository.setShowFocusCountdownPill(show)
                },
                onNotice = shellCoordinator::showNotice
            )
        } else {
            null
        }

    private val companionStateFlow: StateFlow<DeskCompanionUiState> =
        companionCoordinator?.state ?: MutableStateFlow(DeskCompanionUiState())

    private val sleepTimerStateFlow: StateFlow<SleepTimerState> =
        audioSleepTimerEngine?.state ?: MutableStateFlow(SleepTimerState())

    private val audioStateFlow = combine(
        musicCoordinator.musicState,
        whiteNoiseCoordinator.whiteNoiseState,
        sleepTimerStateFlow
    ) { musicState, whiteNoiseState, sleepTimerState ->
        Triple(musicState, whiteNoiseState, sleepTimerState)
    }

    private val shellAndBackupFlow = combine(
        shellCoordinator.state,
        insightsBackupCoordinator.backupState
    ) { shellState, backupState ->
        shellState to backupState
    }

    private val neteaseAndLyricsFlow = combine(
        neteaseCoordinator.neteaseState,
        neteaseCoordinator.lyricsState
    ) { neteaseState, lyricsState ->
        neteaseState to lyricsState
    }

    private val overlayFlow = combine(
        shellAndBackupFlow,
        neteaseAndLyricsFlow,
        companionStateFlow
    ) { shellAndBackup, neteaseAndLyrics, companionState ->
        Triple(shellAndBackup, neteaseAndLyrics, companionState)
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        preferencesRepository.preferencesFlow,
        focusTaskCoordinator.slice,
        insightsBackupCoordinator.insightsFlow,
        audioStateFlow,
        overlayFlow
    ) { prefs, focusTask, insights, (musicState, whiteNoiseState, sleepTimerState), (shellAndBackup, neteaseAndLyrics, companionState) ->
        val (shell, backup) = shellAndBackup
        val (netease, lyrics) = neteaseAndLyrics
        WorkspaceUiState(
            preferences = prefs,
            destination = shell.destination,
            isPureFullscreen = shell.isPureFullscreen,
            isQuickPlannerOverlayOpen = shell.isQuickPlannerOverlayOpen,
            pomodoro = focusTask.pomodoro,
            todayStats = focusTask.todayStats,
            tasks = focusTask.tasks,
            musicState = musicState,
            whiteNoiseState = whiteNoiseState,
            neteaseState = netease,
            currentLyrics = lyrics.lyrics,
            isLoadingLyrics = lyrics.isLoading,
            lyricsErrorMessage = lyrics.errorMessage,
            checkInStats = insights.checkInStats,
            todayCheckIn = insights.todayCheckIn,
            allCheckIns = insights.allCheckIns,
            heatmapCells = insights.heatmapCells,
            recentCheckIns = insights.recentCheckIns,
            weeklyFocusMinutes = insights.weeklyFocusMinutes,
            focusSessions = insights.focusSessions,
            isBackupBusy = backup.isBackupBusy,
            backupStatusMessage = backup.backupStatusMessage,
            pendingNoteConflictMerge = backup.pendingNoteConflictMerge,
            bannerMessage = shell.bannerMessage,
            sleepTimerState = sleepTimerState,
            todayEpochDay = focusTask.todayEpochDay,
            companion = companionState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WorkspaceUiState(
            preferences = UserPreferences(),
            pomodoro = focusTaskCoordinator.initialSlice.pomodoro,
            todayStats = TodayFocusStats(),
            musicState = musicCoordinator.musicState.value,
            whiteNoiseState = whiteNoiseCoordinator.whiteNoiseState.value,
            neteaseState = NeteaseUiState(),
            todayEpochDay = focusTaskCoordinator.initialSlice.todayEpochDay,
            companion = companionStateFlow.value
        )
    )

    init {
        musicCoordinator.start()
        whiteNoiseCoordinator.start()
        neteaseCoordinator.start()
        companionCoordinator?.start()
        pomodoroAudioLinkageController?.let { linkage ->
            viewModelScope.launch {
                linkage.events.collect(shellCoordinator::showNotice)
            }
        }
        audioSleepTimerEngine?.let { sleepTimer ->
            viewModelScope.launch {
                sleepTimer.events.collect(shellCoordinator::showNotice)
            }
        }
        autoBackupManager?.let { manager ->
            viewModelScope.launch {
                manager.triggerStartupBackupOnce()
            }
        }
    }

    fun createActions(hooks: PlatformActionHooks): WorkspaceActions {
        val rawMusicActions = musicCoordinator.createActions(
            onImportMusicFolder = hooks.onImportMusicFolder,
            onImportSingleMusicFiles = hooks.onImportSingleMusicFiles
        )
        val linkageAwareMusicActions: MusicActions = object : MusicActions by rawMusicActions {
            override fun playTrack(track: AudioTrack) {
                pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                rawMusicActions.playTrack(track)
            }

            override fun playQueueItemAt(index: Int) {
                pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                rawMusicActions.playQueueItemAt(index)
            }

            override fun clearQueue() {
                pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                rawMusicActions.clearQueue()
            }

            override fun togglePlayPause() {
                pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                rawMusicActions.togglePlayPause()
            }

            override fun skipNext() {
                pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                rawMusicActions.skipNext()
            }

            override fun skipPrevious() {
                pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                rawMusicActions.skipPrevious()
            }

            override fun setVolume(volume: Float) {
                pomodoroAudioLinkageController?.onUserManualMusicVolumeChanged()
                rawMusicActions.setVolume(volume)
            }
        }
        val linkageAwareWhiteNoiseActions: WhiteNoiseActions =
            object : WhiteNoiseActions by whiteNoiseCoordinator {
                override fun toggleTrack(id: WhiteNoiseId) {
                    pomodoroAudioLinkageController?.onUserManualWhiteNoiseAction()
                    whiteNoiseCoordinator.toggleTrack(id)
                }

                override fun setTrackVolume(id: WhiteNoiseId, volume: Float) {
                    pomodoroAudioLinkageController?.onUserManualWhiteNoiseAction()
                    whiteNoiseCoordinator.setTrackVolume(id, volume)
                }

                override fun setMasterVolume(volume: Float) {
                    pomodoroAudioLinkageController?.onUserManualWhiteNoiseAction()
                    whiteNoiseCoordinator.setMasterVolume(volume)
                }

                override fun toggleAll() {
                    pomodoroAudioLinkageController?.onUserManualWhiteNoiseAction()
                    whiteNoiseCoordinator.toggleAll()
                }

                override fun selectPreset(slotIndex: Int) {
                    pomodoroAudioLinkageController?.onUserManualWhiteNoiseAction()
                    whiteNoiseCoordinator.selectPreset(slotIndex)
                }
            }
        val linkageAwareNeteaseActions: NeteaseActions =
            object : NeteaseActions by neteaseCoordinator {
                override fun playTrack(track: AudioTrack) {
                    pomodoroAudioLinkageController?.onUserManualMusicPlaybackAction()
                    neteaseCoordinator.playTrack(track)
                }
            }
        val audioLinkageActions = AudioLinkageActions(
            onSetAutoStartWhiteNoiseOnFocus = { enabled ->
                viewModelScope.launch {
                    preferencesRepository.setAutoStartWhiteNoiseOnFocus(enabled)
                }
            },
            onSetAutoResumeMusicOnFocus = { enabled ->
                viewModelScope.launch {
                    preferencesRepository.setAutoResumeMusicOnFocus(enabled)
                }
            },
            onSetBreakAudioBehavior = { behavior ->
                viewModelScope.launch {
                    preferencesRepository.setBreakAudioBehavior(behavior)
                }
            },
            onSetBreakDuckVolumeRatio = { ratio ->
                viewModelScope.launch {
                    preferencesRepository.setBreakDuckVolumeRatio(ratio)
                }
            },
            onSetAutoStartBreakAfterFocus = { enabled ->
                viewModelScope.launch {
                    preferencesRepository.setAutoStartBreakAfterFocus(enabled)
                }
            },
            onSetAutoStartNextFocusAfterBreak = { enabled ->
                viewModelScope.launch {
                    preferencesRepository.setAutoStartNextFocusAfterBreak(enabled)
                }
            }
        )
        val sleepTimerActions = audioSleepTimerEngine?.let { engine ->
            SleepTimerActions(
                onStart = { minutes, scope -> engine.start(minutes, scope) },
                onSelectScope = { scope -> engine.updateScope(scope) },
                onExtend15Minutes = { engine.extendByMinutes(AudioSleepTimerEngine.EXTEND_MINUTES) },
                onCancel = { engine.cancel() }
            )
        } ?: SleepTimerActions.NoOp

        return WorkspaceActions(
            shell = shellCoordinator.createActions(
                onPickCustomWallpaper = hooks.onPickCustomWallpaper
            ),
            pomodoro = focusTaskCoordinator.createPomodoroActions(
                onTogglePomodoroStartPause = hooks.onTogglePomodoroStartPause
            ),
            tasks = focusTaskCoordinator.createTaskActions(),
            music = linkageAwareMusicActions,
            whiteNoise = linkageAwareWhiteNoiseActions,
            netease = linkageAwareNeteaseActions,
            insightsBackup = insightsBackupCoordinator.createActions(
                onExportBackupJson = hooks.onExportBackupJson,
                onImportBackupJson = hooks.onImportBackupJson,
                onCopyDiagnostics = hooks.onCopyDiagnostics,
                onOpenGitHubBugIssue = hooks.onOpenGitHubBugIssue,
                onPickAutoBackupFolder = hooks.onPickAutoBackupFolder
            ),
            audioLinkage = audioLinkageActions,
            sleepTimer = sleepTimerActions,
            companion = companionCoordinator?.createActions() ?: DeskCompanionActions.NoOp
        )
    }

    // === 供 MainActivity 权限/SAF/导出导入回调直接调用的薄入口 ===

    fun togglePomodoroStartPause() {
        focusTaskCoordinator.togglePomodoroStartPause()
    }

    fun importCustomWallpaper(uri: Uri) {
        shellCoordinator.importCustomWallpaper(uri.toString())
    }

    fun importMusicFolder(treeUri: Uri) {
        musicCoordinator.importMusicFolder(treeUri.toString())
    }

    fun importSingleMusicFiles(uris: List<Uri>) {
        musicCoordinator.importSingleMusicFiles(uris.map(Uri::toString))
    }

    fun showNotice(message: String) {
        shellCoordinator.showNotice(message)
    }

    fun showBannerMessage(message: String) {
        shellCoordinator.showNotice(message)
    }

    fun updateBackupStatusMessage(message: String?) {
        insightsBackupCoordinator.updateBackupStatusMessage(message)
    }

    suspend fun exportBackupJson(appVersionName: String): Result<String> =
        insightsBackupCoordinator.exportBackupJson(appVersionName = appVersionName)

    fun importBackupJson(rawJson: String, mode: BackupRestoreMode) {
        insightsBackupCoordinator.importBackupJson(rawJson = rawJson, mode = mode)
    }

    fun selectAutoBackupFolder(treeUri: Uri) {
        insightsBackupCoordinator.selectAutoBackupFolder(treeUri.toString())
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
        shellCoordinator.cancel()
        focusTaskCoordinator.cancel()
        musicCoordinator.clear()
        whiteNoiseCoordinator.clear()
        neteaseCoordinator.clear()
    }

    private fun MusicImportResult.toScanResult(): MusicScanResult = MusicScanResult(
        importedCount = importedCount,
        skippedCount = skippedCount,
        folderName = folderName,
        errorMessage = errorMessage
    )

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
                    customWallpaperManager = container.customWallpaperManager,
                    pomodoroAudioLinkageController = container.pomodoroAudioLinkageController,
                    audioSleepTimerEngine = container.audioSleepTimerEngine,
                    localLyricsReader = container.localLyricsReader,
                    calendarClock = container.localCalendarClock,
                    quickNoteRepository = container.quickNoteRepository,
                    countdownEventRepository = container.countdownEventRepository,
                    scratchpadStore = container.scratchpadStore,
                    autoBackupManager = container.autoBackupManager
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
