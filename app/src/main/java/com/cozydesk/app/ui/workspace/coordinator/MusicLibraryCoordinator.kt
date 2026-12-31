package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 纯 Kotlin 的本地音乐导入/重扫结果（隔离数据层与 Android Context）。
 */
data class MusicScanResult(
    val importedCount: Int,
    val skippedCount: Int,
    val folderName: String? = null,
    val errorMessage: String? = null
)

/**
 * 专注音乐台窄域 UI 动作接口（折叠原 WorkspaceActions 中分散的 15 个本地/播放回调）。
 */
@Immutable
interface MusicActions {
    fun selectMusicSource(source: MusicSourceType)
    fun updateDefaultMusicSource(source: MusicSourceType)
    fun importMusicFolder()
    fun importSingleMusicFiles()
    fun selectFolderFilter(folderUri: String?)
    fun playTrack(track: AudioTrack)
    fun playNext(track: AudioTrack)
    fun playQueueItemAt(index: Int)
    fun removeFromQueueAt(index: Int)
    fun clearQueue()
    fun deleteLocalTrack(track: AudioTrack)
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
    fun cycleRepeatMode()
    fun setVolume(volume: Float)
    fun rescanFolders()
    fun removeFolder(folderUri: String)
}

/**
 * 音乐播放器控制端口（由 WorkspaceViewModel 适配至 Media3 MusicPlayerController）。
 */
interface MusicPlaybackPort {
    val state: StateFlow<MusicPlayerState>
    val invalidTrackUris: Flow<String>
    val events: Flow<String>

    fun setSource(source: MusicSourceType)
    fun setVolume(volume: Float)
    fun syncLocalPlaylist(
        tracks: List<AudioTrack>,
        authorizedFolders: List<AuthorizedMusicFolder>,
        isScanning: Boolean
    )
    fun selectFolderFilter(folderUri: String?)
    fun playTrack(track: AudioTrack)
    fun enqueuePlayNext(track: AudioTrack) {}
    fun playQueueItemAt(index: Int) {}
    fun removeFromQueueAt(index: Int) {}
    fun clearQueue() {}
    fun removeLocalTrack(uri: String)
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipToNext()
    fun skipToPrevious()
    fun cycleRepeatMode()
}

/**
 * 本地曲库与 SAF 目录操作端口（以纯 String 表示 URI，零 Android 依赖）。
 */
interface LocalMusicLibraryPort {
    fun observeAllTracks(): Flow<List<AudioTrack>>
    suspend fun removeInvalidTrack(uri: String)
    suspend fun rescanAuthorizedFolders(folders: List<AuthorizedMusicFolder>): MusicScanResult
    suspend fun importFolder(treeUri: String): MusicScanResult
    suspend fun importSingleFiles(uris: List<String>): MusicScanResult
    suspend fun removeFolder(folderUri: String)
    suspend fun deleteLocalTrack(uri: String): Boolean
}

/**
 * 音乐模块偏好读写端口。
 */
interface MusicPreferencesPort {
    val preferencesFlow: Flow<UserPreferences>
    suspend fun setDefaultMusicSource(source: MusicSourceType)
    suspend fun setMusicVolume(volume: Float)
}

/**
 * 本地曲库与书桌音乐协调器（纯 Kotlin 深模块）：
 * - 启动恢复默认音源与音量，且不覆盖用户启动期已手动切换的音源；
 * - 实时同步本地曲目、已授权目录与扫描状态至播放器；
 * - 监听失效曲目 URI 自动清理与播放器提示事件；
 * - 管理 `isScanningMusic` 防重入状态与 80ms 音量持久化防抖。
 */
class MusicLibraryCoordinator(
    private val scope: CoroutineScope,
    private val playbackPort: MusicPlaybackPort,
    private val libraryPort: LocalMusicLibraryPort,
    private val preferencesPort: MusicPreferencesPort,
    private val onNotice: (String) -> Unit,
    private val volumePersistDebounceMs: Long = SLIDER_PERSIST_DEBOUNCE_MS
) {
    private val _isScanningMusic = MutableStateFlow(false)
    val isScanningMusic: StateFlow<Boolean> = _isScanningMusic.asStateFlow()

    val musicState: StateFlow<MusicPlayerState>
        get() = playbackPort.state

    private var hasUserSelectedMusicSource: Boolean = false
    private var musicVolumePersistJob: Job? = null
    private var started: Boolean = false
    private val managedJobs = mutableListOf<Job>()

    fun start() {
        if (started) return
        started = true

        managedJobs += scope.launch {
            val initialPrefs = preferencesPort.preferencesFlow.first()
            if (!hasUserSelectedMusicSource) {
                playbackPort.setSource(initialPrefs.defaultMusicSource)
            }
            playbackPort.setVolume(initialPrefs.musicVolume)
        }

        managedJobs += scope.launch {
            combine(
                libraryPort.observeAllTracks(),
                preferencesPort.preferencesFlow
                    .map { it.parsedAuthorizedMusicFolders }
                    .distinctUntilChanged(),
                _isScanningMusic
            ) { tracks, folders, isScanning ->
                Triple(tracks, folders, isScanning)
            }.collect { (tracks, folders, isScanning) ->
                playbackPort.syncLocalPlaylist(
                    tracks = tracks,
                    authorizedFolders = folders,
                    isScanning = isScanning
                )
            }
        }

        managedJobs += scope.launch {
            playbackPort.invalidTrackUris.collect { brokenUri ->
                libraryPort.removeInvalidTrack(brokenUri)
            }
        }

        managedJobs += scope.launch {
            playbackPort.events.collect { message ->
                onNotice(message)
            }
        }
    }

    fun createActions(
        onImportMusicFolder: () -> Unit,
        onImportSingleMusicFiles: () -> Unit
    ): MusicActions = object : MusicActions {
        override fun selectMusicSource(source: MusicSourceType) {
            this@MusicLibraryCoordinator.selectMusicSource(source)
        }

        override fun updateDefaultMusicSource(source: MusicSourceType) {
            this@MusicLibraryCoordinator.updateDefaultMusicSource(source)
        }

        override fun importMusicFolder() = onImportMusicFolder()

        override fun importSingleMusicFiles() = onImportSingleMusicFiles()

        override fun selectFolderFilter(folderUri: String?) {
            this@MusicLibraryCoordinator.selectFolderFilter(folderUri)
        }

        override fun playTrack(track: AudioTrack) {
            this@MusicLibraryCoordinator.playTrack(track)
        }

        override fun playNext(track: AudioTrack) {
            this@MusicLibraryCoordinator.playNext(track)
        }

        override fun playQueueItemAt(index: Int) {
            this@MusicLibraryCoordinator.playQueueItemAt(index)
        }

        override fun removeFromQueueAt(index: Int) {
            this@MusicLibraryCoordinator.removeFromQueueAt(index)
        }

        override fun clearQueue() {
            this@MusicLibraryCoordinator.clearQueue()
        }

        override fun deleteLocalTrack(track: AudioTrack) {
            this@MusicLibraryCoordinator.deleteLocalTrack(track)
        }

        override fun togglePlayPause() {
            this@MusicLibraryCoordinator.togglePlayPause()
        }

        override fun seekTo(positionMs: Long) {
            this@MusicLibraryCoordinator.seekTo(positionMs)
        }

        override fun skipNext() {
            this@MusicLibraryCoordinator.skipNext()
        }

        override fun skipPrevious() {
            this@MusicLibraryCoordinator.skipPrevious()
        }

        override fun cycleRepeatMode() {
            this@MusicLibraryCoordinator.cycleRepeatMode()
        }

        override fun setVolume(volume: Float) {
            this@MusicLibraryCoordinator.setVolume(volume)
        }

        override fun rescanFolders() {
            this@MusicLibraryCoordinator.rescanFolders()
        }

        override fun removeFolder(folderUri: String) {
            this@MusicLibraryCoordinator.removeFolder(folderUri)
        }
    }

    fun selectMusicSource(source: MusicSourceType) {
        hasUserSelectedMusicSource = true
        playbackPort.setSource(source)
    }

    fun updateDefaultMusicSource(source: MusicSourceType) {
        scope.launch {
            preferencesPort.setDefaultMusicSource(source)
            onNotice("开屏音乐台默认页已设为「${source.label}」")
        }
    }

    fun rescanFolders() {
        if (!_isScanningMusic.compareAndSet(false, true)) return
        scope.launch {
            try {
                val folders = preferencesPort.preferencesFlow.first().parsedAuthorizedMusicFolders
                if (folders.isEmpty()) {
                    onNotice("暂无已授权的本地音乐文件夹")
                    return@launch
                }
                val result = libraryPort.rescanAuthorizedFolders(folders)
                showImportNotice(result, isRescan = true)
            } finally {
                _isScanningMusic.value = false
            }
        }
    }

    fun removeFolder(folderUri: String) {
        scope.launch {
            libraryPort.removeFolder(folderUri)
            onNotice("已移除本地音乐文件夹")
        }
    }

    fun importMusicFolder(treeUri: String) {
        if (!_isScanningMusic.compareAndSet(false, true)) return
        scope.launch {
            try {
                val result = libraryPort.importFolder(treeUri)
                showImportNotice(result, isRescan = false)
            } finally {
                _isScanningMusic.value = false
            }
        }
    }

    fun importSingleMusicFiles(uris: List<String>) {
        if (uris.isEmpty() || !_isScanningMusic.compareAndSet(false, true)) return
        scope.launch {
            try {
                val result = libraryPort.importSingleFiles(uris)
                showImportNotice(result, isRescan = false)
            } finally {
                _isScanningMusic.value = false
            }
        }
    }

    fun selectFolderFilter(folderUri: String?) {
        playbackPort.selectFolderFilter(folderUri)
    }

    fun playTrack(track: AudioTrack) {
        playbackPort.playTrack(track)
    }

    fun playNext(track: AudioTrack) {
        playbackPort.enqueuePlayNext(track)
    }

    fun playQueueItemAt(index: Int) {
        playbackPort.playQueueItemAt(index)
    }

    fun removeFromQueueAt(index: Int) {
        playbackPort.removeFromQueueAt(index)
    }

    fun clearQueue() {
        playbackPort.clearQueue()
    }

    fun deleteLocalTrack(track: AudioTrack) {
        if (track.source != TrackSource.LOCAL) return
        scope.launch {
            val deleted = libraryPort.deleteLocalTrack(track.uri)
            if (deleted) {
                playbackPort.removeLocalTrack(track.uri)
                onNotice("已移除《${track.title}》")
            } else {
                onNotice("未找到可移除的本地曲目")
            }
        }
    }

    fun togglePlayPause() {
        playbackPort.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        playbackPort.seekTo(positionMs)
    }

    fun skipNext() {
        playbackPort.skipToNext()
    }

    fun skipPrevious() {
        playbackPort.skipToPrevious()
    }

    fun cycleRepeatMode() {
        playbackPort.cycleRepeatMode()
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        playbackPort.setVolume(clamped)
        musicVolumePersistJob?.cancel()
        musicVolumePersistJob = scope.launch {
            delay(volumePersistDebounceMs)
            preferencesPort.setMusicVolume(clamped)
        }
    }

    fun applyRestoredPreferences(prefs: UserPreferences) {
        musicVolumePersistJob?.cancel()
        musicVolumePersistJob = null
        playbackPort.setVolume(prefs.musicVolume)
    }

    fun clear() {
        musicVolumePersistJob?.cancel()
        musicVolumePersistJob = null
        managedJobs.forEach { it.cancel() }
        managedJobs.clear()
        started = false
    }

    private fun showImportNotice(result: MusicScanResult, isRescan: Boolean) {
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
        onNotice(message)
    }

    companion object {
        const val SLIDER_PERSIST_DEBOUNCE_MS: Long = 80L
    }
}
