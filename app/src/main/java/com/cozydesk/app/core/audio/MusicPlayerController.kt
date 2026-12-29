package com.cozydesk.app.core.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cozydesk.app.domain.contract.StreamResolutionResult
import com.cozydesk.app.domain.contract.TrackStreamResolver
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.cozydesk.app.domain.model.TrackSource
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
 * 应用级书桌音乐双源播放控制器（Phase 3 本地 SAF + Phase 4 网易云直连）。
 *
 * 负责以 Media3 [MediaController] 连接 [MusicPlaybackService]，对外提供：
 * - [state]: 实时播放列表、当前曲目、播放进度、循环模式与音量状态流
 * - [events]: 面向用户的轻量提示消息（如跳过失效曲目、无版权/VIP 自动跳过与熔断提示）
 * - [invalidTrackUris]: 本地失效曲目 URI 事件流，供仓储层清理 Room 过期记录
 *
 * 核心设计约束：
 * - 浏览歌单（[setNeteaseTracks]、[setSource]、后台 [syncLocalPlaylist]）绝不打断正在播放的音频流，
 *   也绝不批量解析网易云音频 URL。
 * - 仅在真正播放/切歌至 [TrackSource.NETEASE] 曲目时按需懒解析真实音频流；开播后异步预取下一首 URL。
 * - 全程通过 [PlaybackSkipGuard] 提供连续跳过熔断保护，避免全 VIP 或全失效歌单死循环。
 */
class MusicPlayerController(
    context: Context,
    private val streamResolver: TrackStreamResolver
) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _invalidTrackUris = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val invalidTrackUris: SharedFlow<String> = _invalidTrackUris.asSharedFlow()

    private val skipGuard = PlaybackSkipGuard(hardMaxSkips = DEFAULT_MAX_CONSECUTIVE_SKIPS)
    private val retryPolicy = NeteaseStreamRetryPolicy(maxRetriesPerTrack = 1)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null

    private var localTracks: List<AudioTrack> = emptyList()
    private var neteaseTracks: List<AudioTrack> = emptyList()

    private var activePlaybackSource: TrackSource = TrackSource.LOCAL
    private var activePlaybackQueue: List<AudioTrack> = emptyList()
    private var activePlaybackIndex: Int = -1
    private var activeNeteaseTrack: AudioTrack? = null

    private var loadedQueueKeys: List<String> = emptyList()
    private var pendingPlayTrack: AudioTrack? = null
    private var pendingTogglePlay: Boolean = false

    private var neteaseRequestSequence: Long = 0L
    private var prefetchedForRequestId: Long = -1L
    private var handledEndedRequestId: Long = -1L

    private var isReleased: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                skipGuard.reset()
                retryPolicy.reset()
                startPositionTicker()
                if (activePlaybackSource == TrackSource.NETEASE) {
                    maybePrefetchNextNeteaseTrack()
                }
            } else {
                stopPositionTicker()
            }
            syncStateFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            when (playbackState) {
                Player.STATE_READY -> {
                    if (controller.isPlaying || controller.playWhenReady) {
                        skipGuard.reset()
                        retryPolicy.reset()
                        if (activePlaybackSource == TrackSource.NETEASE) {
                            maybePrefetchNextNeteaseTrack()
                        }
                    }
                    syncStateFromController()
                }
                Player.STATE_ENDED -> {
                    stopPositionTicker()
                    handlePlaybackEnded()
                }
                else -> {
                    syncStateFromController()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (activePlaybackSource == TrackSource.LOCAL) {
                syncRepeatModeFromController()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (activePlaybackSource == TrackSource.LOCAL) {
                syncRepeatModeFromController()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlaybackError(error)
        }
    }

    init {
        connectToService()
    }

    /**
     * 同步本地曲库列表、已授权 SAF 目录与扫描状态。
     * - 若当前正在播放网易云直连曲目，仅更新本地曲库与目录元信息，绝不打断正在播放的网易云音频流。
     * - 若当前处于本地播放模式且正在播放的曲目仍存在于新列表中，增量增删队列项，播放流零中断。
     */
    fun syncLocalPlaylist(
        tracks: List<AudioTrack>,
        authorizedFolders: List<AuthorizedMusicFolder>,
        isScanning: Boolean
    ) {
        runOnMain {
            if (isReleased) return@runOnMain
            localTracks = tracks

            val currentState = _state.value
            val validSelectedFolder = currentState.selectedFolderUri?.takeIf { selected ->
                authorizedFolders.any { it.uri == selected }
            }

            val isNeteaseActive = activePlaybackSource == TrackSource.NETEASE &&
                (activeNeteaseTrack != null || resolveJob?.isActive == true)

            if (isNeteaseActive) {
                _state.update { state ->
                    val updatedPlaylist = if (state.source == MusicSourceType.LOCAL) {
                        tracks
                    } else {
                        state.playlist
                    }
                    state.copy(
                        playlist = updatedPlaylist,
                        authorizedFolders = authorizedFolders,
                        isScanning = isScanning,
                        selectedFolderUri = validSelectedFolder,
                        currentIndex = resolveDisplayedIndex(updatedPlaylist, state.currentTrack),
                        localTrackCount = tracks.size,
                        activeQueueSize = activePlaybackQueue.size
                    )
                }
                return@runOnMain
            }

            activePlaybackSource = TrackSource.LOCAL
            activePlaybackQueue = tracks

            val currentUri = mediaController?.currentMediaItem?.mediaId
                ?: currentState.currentTrack?.takeIf { it.source == TrackSource.LOCAL }?.uri
            val matchedIndex = currentUri?.let { uri ->
                tracks.indexOfFirst { it.uri == uri }
            } ?: -1

            val resolvedIndex = when {
                tracks.isEmpty() -> -1
                matchedIndex >= 0 -> matchedIndex
                currentState.source == MusicSourceType.LOCAL && currentState.currentIndex in tracks.indices ->
                    currentState.currentIndex
                else -> 0
            }
            val resolvedLocalTrack = tracks.getOrNull(resolvedIndex)
            activePlaybackIndex = resolvedIndex

            _state.update { state ->
                val displayedPlaylist = if (state.source == MusicSourceType.LOCAL) tracks else state.playlist
                val keepNeteasePreview = state.source == MusicSourceType.NETEASE &&
                    state.currentTrack?.source == TrackSource.NETEASE
                val resolvedTrack = if (keepNeteasePreview) state.currentTrack else resolvedLocalTrack
                val displayIndex = resolveDisplayedIndex(displayedPlaylist, resolvedTrack)
                val sameTrack = resolvedTrack != null &&
                    state.currentTrack?.trackKey() == resolvedTrack.trackKey()

                state.copy(
                    playlist = displayedPlaylist,
                    authorizedFolders = authorizedFolders,
                    isScanning = isScanning,
                    selectedFolderUri = validSelectedFolder,
                    currentIndex = displayIndex,
                    currentTrack = resolvedTrack,
                    durationMs = when {
                        resolvedTrack == null -> 0L
                        sameTrack && state.durationMs > 0L -> state.durationMs
                        else -> resolvedTrack.durationMs
                    },
                    positionMs = if (sameTrack) state.positionMs else 0L,
                    localTrackCount = tracks.size,
                    activeQueueSize = activePlaybackQueue.size
                )
            }

            val controller = mediaController ?: return@runOnMain
            syncControllerQueuePreservingCurrent(controller, tracks)
        }
    }

    /**
     * Phase 3 兼容入口，直接委托至 [syncLocalPlaylist]。
     */
    fun syncPlaylist(
        tracks: List<AudioTrack>,
        authorizedFolders: List<AuthorizedMusicFolder>,
        isScanning: Boolean
    ) {
        syncLocalPlaylist(
            tracks = tracks,
            authorizedFolders = authorizedFolders,
            isScanning = isScanning
        )
    }

    /**
     * 立即从本地曲库缓存与活跃本地队列中移除指定曲目，避免删除后继续播放僵尸条目。
     */
    fun removeLocalTrack(trackUri: String) {
        runOnMain {
            if (isReleased || trackUri.isBlank()) return@runOnMain
            if (pendingPlayTrack?.uri == trackUri) {
                pendingPlayTrack = null
            }
            val updatedTracks = localTracks.filterNot { it.uri == trackUri }
            if (updatedTracks.size == localTracks.size) return@runOnMain
            syncLocalPlaylist(
                tracks = updatedTracks,
                authorizedFolders = _state.value.authorizedFolders,
                isScanning = _state.value.isScanning
            )
        }
    }

    /**
     * 更新当前展示的网易云歌单曲目列表。
     * 绝不打断正在播放的本地或网易云音频流，也绝不批量解析音频直链。
     */
    fun setNeteaseTracks(tracks: List<AudioTrack>) {
        runOnMain {
            if (isReleased) return@runOnMain
            neteaseTracks = tracks

            // 若后台分批加载为当前正在播放的同一张网易云歌单补齐了后续曲目，
            // 无缝扩展活跃播放队列（不打断当前播放流），确保随机/切歌覆盖完整歌单。
            val matchedActiveIndex = resolveExpandedNeteaseQueueIndex(
                activePlaybackSource = activePlaybackSource,
                activeTrack = activeNeteaseTrack,
                updatedTracks = tracks
            )
            if (matchedActiveIndex >= 0) {
                activePlaybackQueue = tracks
                activePlaybackIndex = matchedActiveIndex
            }

            _state.update { state ->
                if (state.source != MusicSourceType.NETEASE) {
                    state.copy(
                        localTrackCount = localTracks.size,
                        activeQueueSize = activePlaybackQueue.size
                    )
                } else {
                    val existingTrack = state.currentTrack
                    val resolvedTrack = existingTrack ?: tracks.firstOrNull()
                    val resolvedIndex = resolveDisplayedIndex(tracks, resolvedTrack)
                    state.copy(
                        playlist = tracks,
                        currentTrack = resolvedTrack,
                        currentIndex = resolvedIndex,
                        durationMs = if (existingTrack != null) {
                            state.durationMs
                        } else {
                            resolvedTrack?.durationMs ?: 0L
                        },
                        positionMs = if (existingTrack != null) state.positionMs else 0L,
                        localTrackCount = localTracks.size,
                        activeQueueSize = activePlaybackQueue.size
                    )
                }
            }
        }
    }

    fun setSource(source: MusicSourceType) {
        runOnMain {
            if (isReleased) return@runOnMain
            val displayed = tracksForSource(source)
            _state.update { state ->
                val resolvedTrack = state.currentTrack ?: displayed.firstOrNull()
                val resolvedIndex = resolveDisplayedIndex(displayed, resolvedTrack)
                state.copy(
                    source = source,
                    playlist = displayed,
                    currentTrack = resolvedTrack,
                    currentIndex = resolvedIndex,
                    durationMs = if (state.currentTrack != null) {
                        state.durationMs
                    } else {
                        resolvedTrack?.durationMs ?: 0L
                    },
                    positionMs = if (state.currentTrack != null) state.positionMs else 0L,
                    localTrackCount = localTracks.size,
                    activeQueueSize = activePlaybackQueue.size
                )
            }
        }
    }

    fun selectFolderFilter(folderUri: String?) {
        _state.update { it.copy(selectedFolderUri = folderUri) }
    }

    fun playTrack(track: AudioTrack) {
        runOnMain {
            if (isReleased) return@runOnMain
            when (track.source) {
                TrackSource.NETEASE -> {
                    val existingIndex = findTrackIndex(neteaseTracks, track)
                    val targetQueue = if (existingIndex >= 0) {
                        neteaseTracks.toList()
                    } else {
                        (neteaseTracks + track).also { neteaseTracks = it }
                    }
                    val targetIndex = if (existingIndex >= 0) existingIndex else targetQueue.lastIndex

                    activePlaybackSource = TrackSource.NETEASE
                    activePlaybackQueue = targetQueue
                    playNeteaseTrackAt(index = targetIndex, resetGuard = true)
                }
                TrackSource.LOCAL -> {
                    val existingIndex = findTrackIndex(localTracks, track)
                    val targetQueue = if (existingIndex >= 0) {
                        localTracks
                    } else {
                        (localTracks + track).also { localTracks = it }
                    }
                    val targetIndex = if (existingIndex >= 0) existingIndex else targetQueue.lastIndex

                    playLocalTrackAt(index = targetIndex, queue = targetQueue, resetGuard = true)
                }
            }
        }
    }

    fun playTrackAt(index: Int) {
        runOnMain {
            if (isReleased) return@runOnMain
            val displayed = tracksForSource(_state.value.source)
            if (index !in displayed.indices) return@runOnMain

            val targetTrack = displayed[index]
            when (targetTrack.source) {
                TrackSource.NETEASE -> {
                    activePlaybackSource = TrackSource.NETEASE
                    activePlaybackQueue = displayed.toList()
                    playNeteaseTrackAt(index = index, resetGuard = true)
                }
                TrackSource.LOCAL -> {
                    playLocalTrackAt(index = index, queue = localTracks, resetGuard = true)
                }
            }
        }
    }

    fun togglePlayPause() {
        runOnMain {
            if (isReleased) return@runOnMain
            val controller = mediaController
            if (controller == null) {
                val hasAnyTracks = activePlaybackQueue.isNotEmpty() ||
                    tracksForSource(_state.value.source).isNotEmpty()
                if (hasAnyTracks) {
                    pendingTogglePlay = true
                    connectToService()
                }
                return@runOnMain
            }

            if (controller.isPlaying) {
                runCatching { controller.pause() }
                syncStateFromController()
                return@runOnMain
            }

            if (resolveJob?.isActive == true) {
                return@runOnMain
            }

            if (activePlaybackSource == TrackSource.NETEASE && activePlaybackQueue.isNotEmpty()) {
                val canResumeDirectly = controller.mediaItemCount > 0 &&
                    activeNeteaseTrack != null &&
                    controller.currentMediaItem?.mediaId == activeNeteaseTrack?.trackKey() &&
                    (controller.playbackState == Player.STATE_READY ||
                        controller.playbackState == Player.STATE_BUFFERING)

                if (canResumeDirectly) {
                    skipGuard.reset()
                    runCatching { controller.play() }
                    syncStateFromController()
                } else {
                    val targetIndex = activePlaybackIndex.takeIf { it in activePlaybackQueue.indices } ?: 0
                    playNeteaseTrackAt(index = targetIndex, resetGuard = true)
                }
                return@runOnMain
            }

            if (activePlaybackSource == TrackSource.LOCAL && localTracks.isNotEmpty() &&
                (_state.value.currentTrack == null || _state.value.currentTrack?.source == TrackSource.LOCAL)
            ) {
                runCatching {
                    skipGuard.reset()
                    val targetIndex = activePlaybackIndex.takeIf { it in localTracks.indices } ?: 0
                    if (controller.mediaItemCount == 0 || loadedQueueKeys != localTracks.map { it.trackKey() }) {
                        ensureLocalQueueLoaded(controller, localTracks, startIndex = targetIndex)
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
                syncStateFromController()
                return@runOnMain
            }

            // 尚未有活跃队列时，播放当前展示音源的首曲（或已预览的当前曲目）
            val currentTrack = _state.value.currentTrack
            if (currentTrack != null) {
                playTrack(currentTrack)
            } else {
                val displayed = tracksForSource(_state.value.source)
                if (displayed.isNotEmpty()) {
                    playTrackAt(0)
                }
            }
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
            skipGuard.reset()

            if (activePlaybackSource == TrackSource.NETEASE && activePlaybackQueue.isNotEmpty()) {
                val nextIndex = skipGuard.nextIndex(
                    currentIndex = activePlaybackIndex,
                    playlistSize = activePlaybackQueue.size,
                    repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
                )
                if (nextIndex in activePlaybackQueue.indices) {
                    playNeteaseTrackAt(index = nextIndex, resetGuard = true)
                }
                return@runOnMain
            }

            if (activePlaybackSource == TrackSource.LOCAL && localTracks.isNotEmpty()) {
                val controller = mediaController
                if (controller == null) {
                    val nextIndex = skipGuard.nextIndex(
                        currentIndex = activePlaybackIndex,
                        playlistSize = localTracks.size,
                        repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
                    )
                    if (nextIndex in localTracks.indices) {
                        playLocalTrackAt(index = nextIndex, queue = localTracks, resetGuard = true)
                    }
                    return@runOnMain
                }

                runCatching {
                    if (controller.mediaItemCount == 0 || loadedQueueKeys != localTracks.map { it.trackKey() }) {
                        val nextIndex = skipGuard.nextIndex(
                            currentIndex = activePlaybackIndex,
                            playlistSize = localTracks.size,
                            repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
                        ).coerceIn(0, localTracks.lastIndex)
                        playLocalTrackAt(index = nextIndex, queue = localTracks, resetGuard = true)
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
                return@runOnMain
            }

            val displayed = tracksForSource(_state.value.source)
            if (displayed.isNotEmpty()) {
                playTrackAt(0)
            }
        }
    }

    fun skipToPrevious() {
        runOnMain {
            if (isReleased) return@runOnMain
            skipGuard.reset()

            if (activePlaybackSource == TrackSource.NETEASE && activePlaybackQueue.isNotEmpty()) {
                val prevIndex = skipGuard.previousIndex(
                    currentIndex = activePlaybackIndex,
                    playlistSize = activePlaybackQueue.size,
                    repeatMode = _state.value.repeatMode
                )
                if (prevIndex in activePlaybackQueue.indices) {
                    playNeteaseTrackAt(index = prevIndex, resetGuard = true)
                }
                return@runOnMain
            }

            if (activePlaybackSource == TrackSource.LOCAL && localTracks.isNotEmpty()) {
                val controller = mediaController
                if (controller == null) {
                    val prevIndex = skipGuard.previousIndex(
                        currentIndex = activePlaybackIndex,
                        playlistSize = localTracks.size,
                        repeatMode = _state.value.repeatMode
                    )
                    if (prevIndex in localTracks.indices) {
                        playLocalTrackAt(index = prevIndex, queue = localTracks, resetGuard = true)
                    }
                    return@runOnMain
                }

                runCatching {
                    if (controller.mediaItemCount == 0 || loadedQueueKeys != localTracks.map { it.trackKey() }) {
                        val prevIndex = skipGuard.previousIndex(
                            currentIndex = activePlaybackIndex,
                            playlistSize = localTracks.size,
                            repeatMode = _state.value.repeatMode
                        ).coerceIn(0, localTracks.lastIndex)
                        playLocalTrackAt(index = prevIndex, queue = localTracks, resetGuard = true)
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
                return@runOnMain
            }

            val displayed = tracksForSource(_state.value.source)
            if (displayed.isNotEmpty()) {
                playTrackAt(0)
            }
        }
    }

    fun cycleRepeatMode() {
        runOnMain {
            if (isReleased) return@runOnMain
            val nextMode = _state.value.repeatMode.next()
            _state.update { it.copy(repeatMode = nextMode) }
            mediaController?.let { controller ->
                if (activePlaybackSource == TrackSource.LOCAL) {
                    applyRepeatModeToController(controller, nextMode)
                } else {
                    applyNeteaseSingleItemRepeatMode(controller)
                }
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
            cancelNeteaseJobs()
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

    private fun playLocalTrackAt(
        index: Int,
        queue: List<AudioTrack>,
        resetGuard: Boolean
    ) {
        if (index !in queue.indices) return
        val targetTrack = queue[index]

        cancelNeteaseJobs()
        if (resetGuard) {
            skipGuard.reset()
        }

        activePlaybackSource = TrackSource.LOCAL
        activePlaybackQueue = queue
        activePlaybackIndex = index
        activeNeteaseTrack = null

        val displayed = tracksForSource(_state.value.source)
        _state.update { state ->
            state.copy(
                playlist = displayed,
                currentIndex = resolveDisplayedIndex(displayed, targetTrack),
                currentTrack = targetTrack,
                positionMs = 0L,
                durationMs = targetTrack.durationMs,
                localTrackCount = localTracks.size,
                activeQueueSize = activePlaybackQueue.size
            )
        }

        val controller = mediaController
        if (controller == null) {
            pendingPlayTrack = targetTrack
            pendingTogglePlay = false
            connectToService()
            return
        }

        runCatching {
            applyRepeatModeToController(controller, _state.value.repeatMode)
            ensureLocalQueueLoaded(controller, queue, startIndex = index)
            if (controller.currentMediaItemIndex != index || controller.currentPosition > 0L) {
                controller.seekToDefaultPosition(index)
            }
            controller.prepare()
            controller.play()
        }
        syncStateFromController()
    }

    private fun playNeteaseTrackAt(
        index: Int,
        resetGuard: Boolean
    ) {
        val queue = activePlaybackQueue
        if (index !in queue.indices) return
        val targetTrack = queue[index]

        resolveJob?.cancel()
        resolveJob = null
        prefetchJob?.cancel()
        prefetchJob = null
        stopPositionTicker()
        if (resetGuard) {
            skipGuard.reset()
            retryPolicy.reset()
        }

        val requestId = ++neteaseRequestSequence
        activePlaybackSource = TrackSource.NETEASE
        activePlaybackIndex = index
        activeNeteaseTrack = targetTrack

        val displayed = tracksForSource(_state.value.source)
        _state.update { state ->
            state.copy(
                playlist = displayed,
                currentIndex = resolveDisplayedIndex(displayed, targetTrack),
                currentTrack = targetTrack,
                isPlaying = false,
                positionMs = 0L,
                durationMs = targetTrack.durationMs,
                localTrackCount = localTracks.size,
                activeQueueSize = activePlaybackQueue.size
            )
        }

        val controller = mediaController
        if (controller == null) {
            pendingPlayTrack = targetTrack
            pendingTogglePlay = false
            connectToService()
            return
        }

        runCatching {
            if (controller.isPlaying) {
                controller.pause()
            }
        }

        resolveJob = controllerScope.launch {
            val resolution = runCatching {
                streamResolver.resolvePlayableStream(targetTrack)
            }.getOrElse { error ->
                StreamResolutionResult.Skip(
                    reason = error.message?.takeIf { it.isNotBlank() } ?: "音频流解析失败",
                    isVipOrNoCopyright = false
                )
            }

            if (!isActive || isReleased || requestId != neteaseRequestSequence) {
                return@launch
            }

            when (resolution) {
                is StreamResolutionResult.Playable -> {
                    val resolvedUri = resolution.uri.trim()
                    if (resolvedUri.isEmpty()) {
                        handleNeteaseResolutionSkip(
                            track = targetTrack,
                            index = index,
                            queue = queue,
                            skip = StreamResolutionResult.Skip(
                                reason = "音频地址为空",
                                isVipOrNoCopyright = true
                            )
                        )
                        return@launch
                    }

                    val activeController = mediaController ?: return@launch
                    val mediaItem = targetTrack.toMediaItem(resolvedUri = resolvedUri)
                    runCatching {
                        applyNeteaseSingleItemRepeatMode(activeController)
                        activeController.setMediaItem(mediaItem, 0L)
                        loadedQueueKeys = listOf(targetTrack.trackKey())
                        activeController.prepare()
                        activeController.play()
                    }
                    syncStateFromController()
                }
                is StreamResolutionResult.Skip -> {
                    handleNeteaseResolutionSkip(
                        track = targetTrack,
                        index = index,
                        queue = queue,
                        skip = resolution
                    )
                }
            }
        }
    }

    private fun handleNeteaseResolutionSkip(
        track: AudioTrack,
        index: Int,
        queue: List<AudioTrack>,
        skip: StreamResolutionResult.Skip
    ) {
        val reasonSuffix = skip.reason.trim().takeIf { it.isNotEmpty() }?.let { "（$it）" }.orEmpty()
        val notice = if (skip.isVipOrNoCopyright) {
            "已自动跳过无版权/VIP曲目：${track.title}$reasonSuffix"
        } else {
            "已自动跳过不可播曲目：${track.title}$reasonSuffix"
        }
        _events.tryEmit(notice)

        val canContinue = skipGuard.recordFailureAndCanContinue(
            trackKey = track.trackKey(),
            playlistSize = queue.size
        )
        if (!canContinue) {
            stopPlaybackForCircuitBreaker(
                notice = if (queue.size > 1) CIRCUIT_BREAKER_NOTICE else null
            )
            return
        }

        val nextIndex = resolveNextUnfailedIndex(
            currentIndex = index,
            queue = queue,
            repeatMode = _state.value.repeatMode
        )
        if (nextIndex !in queue.indices) {
            stopPlaybackForCircuitBreaker(
                notice = if (queue.size > 1) CIRCUIT_BREAKER_NOTICE else null
            )
            return
        }

        playNeteaseTrackAt(index = nextIndex, resetGuard = false)
    }

    private fun maybePrefetchNextNeteaseTrack() {
        val requestId = neteaseRequestSequence
        if (requestId == prefetchedForRequestId) return
        if (activePlaybackSource != TrackSource.NETEASE) return

        val queue = activePlaybackQueue
        if (queue.size <= 1 || activePlaybackIndex !in queue.indices) return

        val nextIndex = skipGuard.nextIndex(
            currentIndex = activePlaybackIndex,
            playlistSize = queue.size,
            repeatMode = _state.value.repeatMode
        )
        if (nextIndex !in queue.indices || nextIndex == activePlaybackIndex) return

        val nextTrack = queue[nextIndex]
        if (nextTrack.source != TrackSource.NETEASE) return

        prefetchedForRequestId = requestId
        prefetchJob?.cancel()
        prefetchJob = controllerScope.launch(Dispatchers.IO) {
            runCatching {
                streamResolver.resolvePlayableStream(nextTrack)
            }
        }
    }

    private fun handlePlaybackEnded() {
        if (activePlaybackSource != TrackSource.NETEASE) {
            syncStateFromController()
            return
        }
        if (resolveJob?.isActive == true) {
            return
        }
        val currentRequestId = neteaseRequestSequence
        if (handledEndedRequestId == currentRequestId) {
            return
        }
        handledEndedRequestId = currentRequestId

        val queue = activePlaybackQueue
        if (queue.isEmpty()) {
            syncStateFromController()
            return
        }

        val nextIndex = skipGuard.nextIndex(
            currentIndex = activePlaybackIndex,
            playlistSize = queue.size,
            repeatMode = _state.value.repeatMode
        )
        if (nextIndex in queue.indices) {
            playNeteaseTrackAt(index = nextIndex, resetGuard = true)
        } else {
            syncStateFromController()
        }
    }

    private fun handlePlaybackError(error: PlaybackException) {
        val controller = mediaController ?: return
        if (activePlaybackSource == TrackSource.NETEASE) {
            handleNeteasePlaybackError(controller, error)
        } else {
            handleLocalPlaybackError(controller)
        }
    }

    private fun handleNeteasePlaybackError(
        controller: MediaController,
        error: PlaybackException
    ) {
        prefetchJob?.cancel()
        prefetchJob = null

        val queue = activePlaybackQueue
        val failedTrack = activeNeteaseTrack
            ?: queue.getOrNull(activePlaybackIndex)
            ?: _state.value.currentTrack?.takeIf { it.source == TrackSource.NETEASE }

        // Phase 5: 网易云直链首次遇 403/失效错误时，先静默失效缓存并重新解析重试同一首歌一次
        val trackKey = failedTrack?.trackKey().orEmpty()
        val isRecoverable = isRecoverableNeteaseStreamError(error)
        if (failedTrack != null &&
            activePlaybackIndex in queue.indices &&
            retryPolicy.tryConsumeRetry(trackKey, isRecoverable)
        ) {
            runCatching { streamResolver.invalidateCachedStream(failedTrack) }
            runCatching { controller.stop() }
            playNeteaseTrackAt(index = activePlaybackIndex, resetGuard = false)
            return
        }

        if (failedTrack != null) {
            runCatching {
                streamResolver.invalidateCachedStream(failedTrack)
            }
            _events.tryEmit("已自动跳过无版权/无法播放曲目：${failedTrack.title}")
        } else {
            _events.tryEmit("已自动跳过无版权/无法播放曲目")
        }

        val canContinue = skipGuard.recordFailureAndCanContinue(
            trackKey = trackKey,
            playlistSize = queue.size
        )
        if (!canContinue) {
            stopPlaybackForCircuitBreaker(
                notice = if (queue.size > 1) CIRCUIT_BREAKER_NOTICE else null
            )
            return
        }

        val nextIndex = resolveNextUnfailedIndex(
            currentIndex = activePlaybackIndex,
            queue = queue,
            repeatMode = _state.value.repeatMode
        )
        if (nextIndex !in queue.indices) {
            stopPlaybackForCircuitBreaker(
                notice = if (queue.size > 1) CIRCUIT_BREAKER_NOTICE else null
            )
            return
        }

        runCatching { controller.stop() }
        playNeteaseTrackAt(index = nextIndex, resetGuard = false)
    }

    private fun isRecoverableNeteaseStreamError(error: PlaybackException): Boolean {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return NeteaseStreamRetryPolicy.isRecoverableHttpStatus(cause.responseCode)
            }
            cause = cause.cause
            depth++
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
            else -> false
        }
    }

    private fun handleLocalPlaybackError(controller: MediaController) {
        val playlist = localTracks
        val failedIndex = controller.currentMediaItemIndex
        val failedMediaId = controller.currentMediaItem?.mediaId
        val failedTrack = failedMediaId?.let { uri ->
            playlist.firstOrNull { it.uri == uri }
        } ?: playlist.getOrNull(failedIndex)

        val brokenUri = failedTrack?.uri ?: failedMediaId
        if (!brokenUri.isNullOrBlank()) {
            _invalidTrackUris.tryEmit(brokenUri)
        }

        val notice = if (failedTrack != null) {
            "已跳过失效曲目：${failedTrack.title}"
        } else {
            "已跳过失效曲目"
        }
        _events.tryEmit(notice)

        val itemCount = controller.mediaItemCount
        val canContinue = skipGuard.recordFailureAndCanContinue(
            trackKey = brokenUri.orEmpty(),
            playlistSize = itemCount
        )
        val nextIndex = skipGuard.nextIndex(
            currentIndex = failedIndex,
            playlistSize = itemCount,
            repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
        )
        val nextMediaId = if (nextIndex in 0 until itemCount) {
            runCatching { controller.getMediaItemAt(nextIndex).mediaId }.getOrNull()
        } else {
            null
        }
        val alreadyTriedNext = nextMediaId != null && skipGuard.hasFailedInCurrentBurst(nextMediaId)

        if (!canContinue ||
            itemCount <= 1 ||
            nextIndex !in 0 until itemCount ||
            alreadyTriedNext
        ) {
            stopPlaybackForCircuitBreaker(
                notice = if (itemCount > 1) "播放列表中多首曲目已失效，请重新扫描文件夹" else null
            )
            return
        }

        runCatching {
            controller.seekToDefaultPosition(nextIndex)
            controller.prepare()
            controller.play()
        }
        syncStateFromController()
    }

    private fun stopPlaybackForCircuitBreaker(notice: String?) {
        skipGuard.reset()
        retryPolicy.reset()
        cancelNeteaseJobs()
        stopPositionTicker()
        runCatching {
            mediaController?.pause()
            mediaController?.stop()
        }
        if (!notice.isNullOrBlank()) {
            _events.tryEmit(notice)
        }
        syncStateFromController()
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
            if (activePlaybackSource == TrackSource.LOCAL) {
                applyRepeatModeToController(controller, _state.value.repeatMode)
            } else {
                applyNeteaseSingleItemRepeatMode(controller)
            }
        }

        if (activePlaybackSource == TrackSource.LOCAL && localTracks.isNotEmpty()) {
            syncControllerQueuePreservingCurrent(controller, localTracks)
        } else if (controller.mediaItemCount > 0) {
            loadedQueueKeys = List(controller.mediaItemCount) { idx ->
                controller.getMediaItemAt(idx).mediaId
            }
        }

        val queuedTrack = pendingPlayTrack
        val shouldToggle = pendingTogglePlay
        pendingPlayTrack = null
        pendingTogglePlay = false

        when {
            queuedTrack != null -> {
                playTrack(queuedTrack)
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
        val newKeys = tracks.map { it.trackKey() }
        if (newKeys == loadedQueueKeys && controller.mediaItemCount == newKeys.size) {
            syncStateFromController()
            return
        }

        runCatching {
            if (tracks.isEmpty()) {
                controller.clearMediaItems()
                loadedQueueKeys = emptyList()
                stopPositionTicker()
                syncStateFromController()
                return
            }

            val mediaItems = tracks.map { it.toMediaItem() }
            val currentItemIndex = controller.currentMediaItemIndex
            val currentMediaId = controller.currentMediaItem?.mediaId
            val newIndexOfCurrent = currentMediaId?.let { id ->
                newKeys.indexOf(id)
            } ?: -1

            val canPreserveInPlace = controller.mediaItemCount > 0 &&
                currentItemIndex in 0 until controller.mediaItemCount &&
                newIndexOfCurrent >= 0

            if (canPreserveInPlace) {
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
                loadedQueueKeys = newKeys
            } else {
                val wasPlaying = controller.isPlaying
                val fallbackIndex = activePlaybackIndex.coerceIn(0, tracks.lastIndex)
                controller.setMediaItems(mediaItems, fallbackIndex, 0L)
                controller.prepare()
                if (wasPlaying) {
                    controller.play()
                } else {
                    controller.pause()
                }
                loadedQueueKeys = newKeys
            }
        }
        syncStateFromController()
    }

    private fun ensureLocalQueueLoaded(
        controller: MediaController,
        tracks: List<AudioTrack>,
        startIndex: Int
    ) {
        val newKeys = tracks.map { it.trackKey() }
        if (controller.mediaItemCount == newKeys.size && loadedQueueKeys == newKeys) {
            return
        }
        val mediaItems = tracks.map { it.toMediaItem() }
        controller.setMediaItems(mediaItems, startIndex.coerceIn(0, tracks.lastIndex), 0L)
        loadedQueueKeys = newKeys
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

    private fun applyNeteaseSingleItemRepeatMode(controller: MediaController) {
        runCatching {
            controller.shuffleModeEnabled = false
            controller.repeatMode = Player.REPEAT_MODE_OFF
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
        val currentState = _state.value
        val displayed = tracksForSource(currentState.source)

        if (activePlaybackSource == TrackSource.NETEASE) {
            val resolvedTrack = activeNeteaseTrack
                ?: activePlaybackQueue.getOrNull(activePlaybackIndex)
                ?: currentState.currentTrack
            val displayIndex = resolveDisplayedIndex(displayed, resolvedTrack)
            val hasLoadedActiveItem = controller.mediaItemCount > 0 &&
                resolvedTrack != null &&
                controller.currentMediaItem?.mediaId == resolvedTrack.trackKey()
            val rawPosition = if (hasLoadedActiveItem) {
                controller.currentPosition.coerceAtLeast(0L)
            } else {
                0L
            }
            val resolvedDuration = if (hasLoadedActiveItem) {
                resolveDurationMs(controller, resolvedTrack)
            } else {
                resolvedTrack?.durationMs?.coerceAtLeast(0L) ?: 0L
            }
            val clampedPosition = if (resolvedDuration > 0L) {
                rawPosition.coerceAtMost(resolvedDuration)
            } else {
                rawPosition
            }

            _state.update { state ->
                state.copy(
                    currentIndex = displayIndex,
                    currentTrack = resolvedTrack,
                    isPlaying = controller.isPlaying,
                    positionMs = clampedPosition,
                    durationMs = resolvedDuration,
                    localTrackCount = localTracks.size,
                    activeQueueSize = activePlaybackQueue.size
                )
            }
            return
        }

        val currentMediaId = controller.currentMediaItem?.mediaId
        val matchedLocalIndex = when {
            currentMediaId != null -> localTracks.indexOfFirst { it.uri == currentMediaId }
            controller.mediaItemCount > 0 && controller.currentMediaItemIndex in localTracks.indices ->
                controller.currentMediaItemIndex
            else -> -1
        }
        if (matchedLocalIndex >= 0) {
            activePlaybackIndex = matchedLocalIndex
        }

        val resolvedTrack = when {
            matchedLocalIndex >= 0 -> localTracks[matchedLocalIndex]
            currentState.currentTrack != null && controller.mediaItemCount == 0 -> currentState.currentTrack
            localTracks.isNotEmpty() -> localTracks.getOrNull(
                activePlaybackIndex.coerceIn(0, localTracks.lastIndex)
            )
            else -> null
        }
        val displayIndex = resolveDisplayedIndex(displayed, resolvedTrack)
        val rawPosition = if (controller.mediaItemCount > 0) {
            controller.currentPosition.coerceAtLeast(0L)
        } else {
            0L
        }
        val resolvedDuration = resolveDurationMs(controller, resolvedTrack)
        val clampedPosition = if (resolvedDuration > 0L) {
            rawPosition.coerceAtMost(resolvedDuration)
        } else {
            rawPosition
        }

        _state.update { state ->
            state.copy(
                currentIndex = displayIndex,
                currentTrack = resolvedTrack,
                isPlaying = controller.isPlaying,
                positionMs = clampedPosition,
                durationMs = resolvedDuration,
                localTrackCount = localTracks.size,
                activeQueueSize = activePlaybackQueue.size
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

    private fun cancelNeteaseJobs() {
        neteaseRequestSequence++
        resolveJob?.cancel()
        resolveJob = null
        prefetchJob?.cancel()
        prefetchJob = null
    }

    private fun resolveNextUnfailedIndex(
        currentIndex: Int,
        queue: List<AudioTrack>,
        repeatMode: PlaybackRepeatMode
    ): Int {
        if (queue.isEmpty()) return -1
        val firstCandidate = skipGuard.nextIndex(
            currentIndex = currentIndex,
            playlistSize = queue.size,
            repeatMode = effectiveSkipRepeatMode(repeatMode)
        )
        if (firstCandidate !in queue.indices) return -1
        if (!skipGuard.hasFailedInCurrentBurst(queue[firstCandidate].trackKey())) {
            return firstCandidate
        }
        for (offset in 1 until queue.size) {
            val probe = (firstCandidate + offset).mod(queue.size)
            if (!skipGuard.hasFailedInCurrentBurst(queue[probe].trackKey())) {
                return probe
            }
        }
        return -1
    }

    private fun tracksForSource(source: MusicSourceType): List<AudioTrack> = when (source) {
        MusicSourceType.LOCAL -> localTracks
        MusicSourceType.NETEASE -> neteaseTracks
    }

    private fun findTrackIndex(list: List<AudioTrack>, track: AudioTrack): Int {
        val targetKey = track.trackKey()
        val byKey = list.indexOfFirst { it.trackKey() == targetKey }
        if (byKey >= 0) return byKey
        if (track.source == TrackSource.LOCAL && track.id != 0L) {
            return list.indexOfFirst { it.id == track.id }
        }
        return -1
    }

    private fun resolveDisplayedIndex(displayed: List<AudioTrack>, track: AudioTrack?): Int {
        if (track == null || displayed.isEmpty()) return -1
        return findTrackIndex(displayed, track)
    }

    private fun effectiveSkipRepeatMode(repeatMode: PlaybackRepeatMode): PlaybackRepeatMode =
        if (repeatMode == PlaybackRepeatMode.SINGLE_LOOP) {
            PlaybackRepeatMode.LIST_LOOP
        } else {
            repeatMode
        }

    private fun AudioTrack.trackKey(): String = when (source) {
        TrackSource.NETEASE -> neteaseId?.let { "netease:$it" } ?: uri
        TrackSource.LOCAL -> uri
    }

    private fun AudioTrack.toMediaItem(resolvedUri: String = uri): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(folderName)

        val artworkSource = coverUrl?.takeIf { it.isNotBlank() }
            ?: artworkPath?.takeIf { it.isNotBlank() }
        artworkSource?.let { path ->
            val artworkUri = if (
                path.startsWith("content://") ||
                path.startsWith("file://") ||
                path.startsWith("http://") ||
                path.startsWith("https://")
            ) {
                path.toUri()
            } else {
                Uri.fromFile(File(path))
            }
            metadataBuilder.setArtworkUri(artworkUri)
        }

        return MediaItem.Builder()
            .setMediaId(trackKey())
            .setUri(resolvedUri.toUri())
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
        private const val DEFAULT_MAX_CONSECUTIVE_SKIPS = 10
        private const val CIRCUIT_BREAKER_NOTICE = "连续跳过多首不可播曲目，已暂停播放"

        internal fun resolveExpandedNeteaseQueueIndex(
            activePlaybackSource: TrackSource,
            activeTrack: AudioTrack?,
            updatedTracks: List<AudioTrack>
        ): Int {
            if (activePlaybackSource != TrackSource.NETEASE) return -1
            val current = activeTrack ?: return -1
            if (updatedTracks.isEmpty()) return -1
            val currentFolder = current.folderUri
            if (currentFolder.isBlank() || updatedTracks.first().folderUri != currentFolder) {
                return -1
            }
            return updatedTracks.indexOfFirst { candidate ->
                if (current.neteaseId != null && candidate.neteaseId != null) {
                    candidate.neteaseId == current.neteaseId
                } else {
                    candidate.uri.isNotBlank() && candidate.uri == current.uri
                }
            }
        }
    }
}
