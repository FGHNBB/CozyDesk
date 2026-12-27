package com.cozydesk.app.core.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * 应用级书桌音乐播放控制器。
 *
 * 负责以 Media3 [MediaController] 连接 [MusicPlaybackService]，对外提供：
 * - [state]: 实时播放列表、当前曲目、播放进度、循环模式与音量状态流
 * - [events]: 面向用户的轻量提示消息（如跳过失效曲目）
 * - [invalidTrackUris]: 失效曲目 URI 事件流，供仓储层清理 Room 过期记录
 *
 * 所有 MediaController 调用均自动切换至主线程执行，并在 `onPlayerError` 中内置连续错误熔断保护，
 * 确保 SAF 权限撤销或本地文件被删时自动跳过、绝不崩溃且绝不死循环。
 */
class MusicPlayerController(context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _invalidTrackUris = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val invalidTrackUris: SharedFlow<String> = _invalidTrackUris.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null

    private var loadedQueueUris: List<String> = emptyList()
    private var pendingPlayTrackUri: String? = null
    private var pendingTogglePlay: Boolean = false
    private var consecutiveErrorCount: Int = 0
    private val failedUrisInBurst = mutableSetOf<String>()
    private var isReleased: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                resetErrorBurst()
                startPositionTicker()
            } else {
                stopPositionTicker()
            }
            syncStateFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            if (playbackState == Player.STATE_READY && controller.playWhenReady) {
                resetErrorBurst()
            }
            syncStateFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncRepeatModeFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncRepeatModeFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlaybackError()
        }
    }

    init {
        connectToService()
    }

    /**
     * 同步曲库列表、已授权目录与扫描状态。
     * 若当前正在播放的曲目仍存在于新列表中，采用增量增删队列项，绝不打断正在播放的音频流。
     */
    fun syncPlaylist(
        tracks: List<AudioTrack>,
        authorizedFolders: List<AuthorizedMusicFolder>,
        isScanning: Boolean
    ) {
        runOnMain {
            if (isReleased) return@runOnMain

            val currentState = _state.value
            val validSelectedFolder = currentState.selectedFolderUri?.takeIf { selected ->
                authorizedFolders.any { it.uri == selected }
            }

            val currentUri = mediaController?.currentMediaItem?.mediaId
                ?: currentState.currentTrack?.uri
            val matchedIndex = currentUri?.let { uri ->
                tracks.indexOfFirst { it.uri == uri }
            } ?: -1

            val resolvedIndex = when {
                tracks.isEmpty() -> -1
                matchedIndex >= 0 -> matchedIndex
                currentState.currentIndex in tracks.indices -> currentState.currentIndex
                else -> 0
            }
            val resolvedTrack = tracks.getOrNull(resolvedIndex)

            _state.update { state ->
                state.copy(
                    playlist = tracks,
                    authorizedFolders = authorizedFolders,
                    isScanning = isScanning,
                    selectedFolderUri = validSelectedFolder,
                    currentIndex = resolvedIndex,
                    currentTrack = resolvedTrack,
                    durationMs = if (resolvedTrack == null) {
                        0L
                    } else if (state.currentTrack?.uri == resolvedTrack.uri && state.durationMs > 0L) {
                        state.durationMs
                    } else {
                        resolvedTrack.durationMs
                    },
                    positionMs = if (resolvedTrack == null || state.currentTrack?.uri != resolvedTrack.uri) {
                        0L
                    } else {
                        state.positionMs
                    }
                )
            }

            val controller = mediaController ?: return@runOnMain
            syncControllerQueuePreservingCurrent(controller, tracks)
        }
    }

    fun setSource(source: MusicSourceType) {
        _state.update { it.copy(source = source) }
    }

    fun selectFolderFilter(folderUri: String?) {
        _state.update { it.copy(selectedFolderUri = folderUri) }
    }

    fun playTrack(track: AudioTrack) {
        runOnMain {
            if (isReleased) return@runOnMain
            val playlist = _state.value.playlist
            val index = playlist.indexOfFirst { it.uri == track.uri }
                .takeIf { it >= 0 }
                ?: if (track.id != 0L) playlist.indexOfFirst { it.id == track.id } else -1

            if (index >= 0) {
                playTrackAt(index)
            } else {
                // 曲库尚未完成同步时的兜底：直接加入当前队列并播放
                val updatedList = playlist + track
                _state.update {
                    it.copy(
                        playlist = updatedList,
                        currentIndex = updatedList.lastIndex,
                        currentTrack = track,
                        positionMs = 0L,
                        durationMs = track.durationMs
                    )
                }
                playTrackAt(updatedList.lastIndex)
            }
        }
    }

    fun playTrackAt(index: Int) {
        runOnMain {
            if (isReleased) return@runOnMain
            val playlist = _state.value.playlist
            if (index !in playlist.indices) return@runOnMain

            val targetTrack = playlist[index]
            resetErrorBurst()

            _state.update {
                it.copy(
                    currentIndex = index,
                    currentTrack = targetTrack,
                    positionMs = 0L,
                    durationMs = targetTrack.durationMs
                )
            }

            val controller = mediaController
            if (controller == null) {
                pendingPlayTrackUri = targetTrack.uri
                pendingTogglePlay = false
                connectToService()
                return@runOnMain
            }

            runCatching {
                ensureQueueLoaded(controller, playlist, startIndex = index)
                if (controller.currentMediaItemIndex != index || controller.currentPosition > 0L) {
                    controller.seekToDefaultPosition(index)
                }
                controller.prepare()
                controller.play()
            }
            syncStateFromController()
        }
    }

    fun togglePlayPause() {
        runOnMain {
            if (isReleased) return@runOnMain
            val playlist = _state.value.playlist
            val controller = mediaController
            if (controller == null) {
                if (playlist.isNotEmpty()) {
                    pendingTogglePlay = true
                    connectToService()
                }
                return@runOnMain
            }

            runCatching {
                if (controller.isPlaying) {
                    controller.pause()
                } else {
                    if (playlist.isEmpty() && controller.mediaItemCount == 0) {
                        return@runCatching
                    }
                    resetErrorBurst()
                    val targetIndex = _state.value.currentIndex
                        .takeIf { it in playlist.indices }
                        ?: 0

                    if (controller.mediaItemCount == 0 && playlist.isNotEmpty()) {
                        ensureQueueLoaded(controller, playlist, startIndex = targetIndex)
                        controller.seekToDefaultPosition(targetIndex)
                        controller.prepare()
                        controller.play()
                    } else if (controller.playbackState == Player.STATE_ENDED) {
                        controller.seekToDefaultPosition(0)
                        controller.prepare()
                        controller.play()
                    } else if (controller.playbackState == Player.STATE_IDLE) {
                        controller.prepare()
                        controller.play()
                    } else {
                        controller.play()
                    }
                }
            }
            syncStateFromController()
        }
    }

    fun seekTo(positionMs: Long) {
        runOnMain {
            if (isReleased) return@runOnMain
            val currentDuration = _state.value.durationMs
            val clamped = if (currentDuration > 0L) {
                positionMs.coerceIn(0L, currentDuration)
            } else {
                positionMs.coerceAtLeast(0L)
            }

            _state.update { it.copy(positionMs = clamped) }
            runCatching {
                mediaController?.seekTo(clamped)
            }
        }
    }

    fun skipToNext() {
        runOnMain {
            if (isReleased) return@runOnMain
            val playlist = _state.value.playlist
            if (playlist.isEmpty()) return@runOnMain

            resetErrorBurst()
            val controller = mediaController
            if (controller == null) {
                val nextIndex = (_state.value.currentIndex + 1).mod(playlist.size)
                playTrackAt(nextIndex)
                return@runOnMain
            }

            runCatching {
                if (controller.mediaItemCount == 0) {
                    playTrackAt(0)
                    return@runCatching
                }
                if (controller.repeatMode == Player.REPEAT_MODE_ONE) {
                    val nextIndex = (controller.currentMediaItemIndex + 1).mod(controller.mediaItemCount)
                    controller.seekToDefaultPosition(nextIndex)
                } else if (controller.hasNextMediaItem()) {
                    controller.seekToNextMediaItem()
                } else {
                    controller.seekToDefaultPosition(0)
                }
                controller.prepare()
                controller.play()
            }
            syncStateFromController()
        }
    }

    fun skipToPrevious() {
        runOnMain {
            if (isReleased) return@runOnMain
            val playlist = _state.value.playlist
            if (playlist.isEmpty()) return@runOnMain

            resetErrorBurst()
            val controller = mediaController
            if (controller == null) {
                val prevIndex = (_state.value.currentIndex - 1).mod(playlist.size)
                playTrackAt(prevIndex)
                return@runOnMain
            }

            runCatching {
                if (controller.mediaItemCount == 0) {
                    playTrackAt(0)
                    return@runCatching
                }
                if (controller.repeatMode == Player.REPEAT_MODE_ONE) {
                    val prevIndex = (controller.currentMediaItemIndex - 1).mod(controller.mediaItemCount)
                    controller.seekToDefaultPosition(prevIndex)
                } else if (controller.hasPreviousMediaItem()) {
                    controller.seekToPreviousMediaItem()
                } else {
                    controller.seekToDefaultPosition(controller.mediaItemCount - 1)
                }
                controller.prepare()
                controller.play()
            }
            syncStateFromController()
        }
    }

    fun cycleRepeatMode() {
        runOnMain {
            if (isReleased) return@runOnMain
            val nextMode = _state.value.repeatMode.next()
            _state.update { it.copy(repeatMode = nextMode) }
            mediaController?.let { controller ->
                applyRepeatModeToController(controller, nextMode)
            }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        runOnMain {
            if (isReleased) return@runOnMain
            runCatching {
                mediaController?.volume = clamped
            }
        }
    }

    fun release() {
        runOnMain {
            if (isReleased) return@runOnMain
            isReleased = true
            stopPositionTicker()
            mediaController?.removeListener(playerListener)
            mediaController = null
            controllerFuture?.let { future ->
                MediaController.releaseFuture(future)
            }
            controllerFuture = null
            controllerScope.cancel()
        }
    }

    private fun connectToService() {
        if (isReleased || controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, MusicPlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isReleased) {
                    MediaController.releaseFuture(future)
                    return@addListener
                }
                val controller = runCatching { future.get() }.getOrNull()
                if (controller == null) {
                    controllerFuture = null
                    return@addListener
                }
                onControllerConnected(controller)
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun onControllerConnected(controller: MediaController) {
        mediaController = controller
        controller.addListener(playerListener)

        runCatching {
            controller.volume = _state.value.volume.coerceIn(0f, 1f)
            applyRepeatModeToController(controller, _state.value.repeatMode)
        }

        val currentPlaylist = _state.value.playlist
        if (currentPlaylist.isNotEmpty()) {
            syncControllerQueuePreservingCurrent(controller, currentPlaylist)
        } else if (controller.mediaItemCount > 0) {
            loadedQueueUris = List(controller.mediaItemCount) { idx ->
                controller.getMediaItemAt(idx).mediaId
            }
        }

        val playUri = pendingPlayTrackUri
        val shouldToggle = pendingTogglePlay
        pendingPlayTrackUri = null
        pendingTogglePlay = false

        when {
            playUri != null -> {
                val targetIndex = _state.value.playlist.indexOfFirst { it.uri == playUri }
                if (targetIndex >= 0) {
                    playTrackAt(targetIndex)
                }
            }
            shouldToggle -> {
                togglePlayPause()
            }
            else -> {
                syncStateFromController()
                if (controller.isPlaying) {
                    startPositionTicker()
                }
            }
        }
    }

    private fun syncControllerQueuePreservingCurrent(
        controller: MediaController,
        tracks: List<AudioTrack>
    ) {
        val newUris = tracks.map { it.uri }
        if (newUris == loadedQueueUris && controller.mediaItemCount == newUris.size) {
            syncStateFromController()
            return
        }

        runCatching {
            if (tracks.isEmpty()) {
                controller.clearMediaItems()
                loadedQueueUris = emptyList()
                stopPositionTicker()
                syncStateFromController()
                return
            }

            val mediaItems = tracks.map { it.toMediaItem() }
            val currentItemIndex = controller.currentMediaItemIndex
            val currentMediaId = controller.currentMediaItem?.mediaId
            val newIndexOfCurrent = currentMediaId?.let { id ->
                newUris.indexOf(id)
            } ?: -1

            val canPreserveInPlace = controller.mediaItemCount > 0 &&
                currentItemIndex in 0 until controller.mediaItemCount &&
                newIndexOfCurrent >= 0

            if (canPreserveInPlace) {
                // 先删掉当前曲目之后和之前的旧项，再按新顺序补齐前后项，播放流零中断
                if (currentItemIndex + 1 < controller.mediaItemCount) {
                    controller.removeMediaItems(currentItemIndex + 1, controller.mediaItemCount)
                }
                if (currentItemIndex > 0) {
                    controller.removeMediaItems(0, currentItemIndex)
                }
                if (newIndexOfCurrent > 0) {
                    controller.addMediaItems(0, mediaItems.subList(0, newIndexOfCurrent))
                }
                if (newIndexOfCurrent + 1 < mediaItems.size) {
                    controller.addMediaItems(
                        newIndexOfCurrent + 1,
                        mediaItems.subList(newIndexOfCurrent + 1, mediaItems.size)
                    )
                }
                loadedQueueUris = newUris
            } else {
                val wasPlaying = controller.isPlaying
                val fallbackIndex = _state.value.currentIndex.coerceIn(0, tracks.lastIndex)
                controller.setMediaItems(mediaItems, fallbackIndex, 0L)
                controller.prepare()
                if (wasPlaying) {
                    controller.play()
                } else {
                    controller.pause()
                }
                loadedQueueUris = newUris
            }
        }
        syncStateFromController()
    }

    private fun ensureQueueLoaded(
        controller: MediaController,
        tracks: List<AudioTrack>,
        startIndex: Int
    ) {
        val newUris = tracks.map { it.uri }
        if (controller.mediaItemCount == newUris.size && loadedQueueUris == newUris) {
            return
        }
        val mediaItems = tracks.map { it.toMediaItem() }
        controller.setMediaItems(mediaItems, startIndex.coerceIn(0, tracks.lastIndex), 0L)
        loadedQueueUris = newUris
    }

    private fun handlePlaybackError() {
        val controller = mediaController ?: return
        val playlist = _state.value.playlist
        val failedIndex = controller.currentMediaItemIndex
        val failedMediaId = controller.currentMediaItem?.mediaId
        val failedTrack = failedMediaId?.let { uri ->
            playlist.firstOrNull { it.uri == uri }
        } ?: playlist.getOrNull(failedIndex)

        val brokenUri = failedTrack?.uri ?: failedMediaId
        if (!brokenUri.isNullOrBlank()) {
            failedUrisInBurst.add(brokenUri)
            _invalidTrackUris.tryEmit(brokenUri)
        }

        val notice = if (failedTrack != null) {
            "已跳过失效曲目：${failedTrack.title}"
        } else {
            "已跳过失效曲目"
        }
        _events.tryEmit(notice)

        consecutiveErrorCount++

        val itemCount = controller.mediaItemCount
        val nextIndex = if (itemCount > 0) (failedIndex + 1).mod(itemCount) else -1
        val nextMediaId = if (nextIndex in 0 until itemCount) {
            runCatching { controller.getMediaItemAt(nextIndex).mediaId }.getOrNull()
        } else {
            null
        }
        val alreadyTriedNext = nextMediaId != null && nextMediaId in failedUrisInBurst

        if (itemCount <= 1 ||
            alreadyTriedNext ||
            consecutiveErrorCount >= MAX_CONSECUTIVE_ERRORS
        ) {
            // 熔断保护：所有曲目均已尝试失败或达到连续失败上限，停止自动切歌防止死循环
            resetErrorBurst()
            stopPositionTicker()
            runCatching {
                controller.pause()
                controller.stop()
            }
            if (itemCount > 1) {
                _events.tryEmit("播放列表中多首曲目已失效，请重新扫描文件夹")
            }
            syncStateFromController()
            return
        }

        // 自动跳至下一首并继续播放
        runCatching {
            controller.seekToDefaultPosition(nextIndex)
            controller.prepare()
            controller.play()
        }
        syncStateFromController()
    }

    private fun resetErrorBurst() {
        consecutiveErrorCount = 0
        failedUrisInBurst.clear()
    }

    private fun applyRepeatModeToController(
        controller: MediaController,
        mode: PlaybackRepeatMode
    ) {
        runCatching {
            when (mode) {
                PlaybackRepeatMode.LIST_LOOP -> {
                    controller.shuffleModeEnabled = false
                    controller.repeatMode = Player.REPEAT_MODE_ALL
                }
                PlaybackRepeatMode.SINGLE_LOOP -> {
                    controller.shuffleModeEnabled = false
                    controller.repeatMode = Player.REPEAT_MODE_ONE
                }
                PlaybackRepeatMode.SHUFFLE -> {
                    controller.repeatMode = Player.REPEAT_MODE_ALL
                    controller.shuffleModeEnabled = true
                }
            }
        }
    }

    private fun syncRepeatModeFromController() {
        val controller = mediaController ?: return
        val mappedMode = when {
            controller.repeatMode == Player.REPEAT_MODE_ONE -> PlaybackRepeatMode.SINGLE_LOOP
            controller.shuffleModeEnabled -> PlaybackRepeatMode.SHUFFLE
            else -> PlaybackRepeatMode.LIST_LOOP
        }
        _state.update { current ->
            if (current.repeatMode == mappedMode) current else current.copy(repeatMode = mappedMode)
        }
    }

    private fun syncStateFromController() {
        val controller = mediaController ?: return
        val playlist = _state.value.playlist

        val currentMediaId = controller.currentMediaItem?.mediaId
        val matchedIndex = when {
            currentMediaId != null -> playlist.indexOfFirst { it.uri == currentMediaId }
            controller.currentMediaItemIndex in playlist.indices -> controller.currentMediaItemIndex
            else -> -1
        }
        val resolvedIndex = when {
            matchedIndex >= 0 -> matchedIndex
            playlist.isEmpty() -> -1
            _state.value.currentIndex in playlist.indices -> _state.value.currentIndex
            else -> 0
        }
        val resolvedTrack = playlist.getOrNull(resolvedIndex)
        val rawPosition = controller.currentPosition.coerceAtLeast(0L)
        val resolvedDuration = resolveDurationMs(controller, resolvedTrack)
        val clampedPosition = if (resolvedDuration > 0L) {
            rawPosition.coerceAtMost(resolvedDuration)
        } else {
            rawPosition
        }

        _state.update { current ->
            current.copy(
                currentIndex = resolvedIndex,
                currentTrack = resolvedTrack,
                isPlaying = controller.isPlaying,
                positionMs = clampedPosition,
                durationMs = resolvedDuration
            )
        }
    }

    private fun resolveDurationMs(controller: MediaController, track: AudioTrack?): Long {
        val controllerDuration = controller.duration
        return if (controllerDuration != C.TIME_UNSET && controllerDuration > 0L) {
            controllerDuration
        } else {
            track?.durationMs?.coerceAtLeast(0L) ?: 0L
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = controllerScope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller == null || !controller.isPlaying) {
                    break
                }
                val currentTrack = _state.value.currentTrack
                val dur = resolveDurationMs(controller, currentTrack)
                val pos = controller.currentPosition.coerceAtLeast(0L).let {
                    if (dur > 0L) it.coerceAtMost(dur) else it
                }
                _state.update { state ->
                    if (state.positionMs == pos && state.durationMs == dur) {
                        state
                    } else {
                        state.copy(positionMs = pos, durationMs = dur)
                    }
                }
                delay(POSITION_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun AudioTrack.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(folderName)

        artworkPath?.takeIf { it.isNotBlank() }?.let { path ->
            val artworkUri = if (
                path.startsWith("content://") ||
                path.startsWith("file://") ||
                path.startsWith("http://") ||
                path.startsWith("https://")
            ) {
                Uri.parse(path)
            } else {
                Uri.fromFile(File(path))
            }
            metadataBuilder.setArtworkUri(artworkUri)
        }

        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }

    companion object {
        private const val POSITION_POLL_INTERVAL_MS = 500L
        private const val MAX_CONSECUTIVE_ERRORS = 12
    }
}
