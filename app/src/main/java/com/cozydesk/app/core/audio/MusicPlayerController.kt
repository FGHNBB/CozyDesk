package com.cozydesk.app.core.audio

import android.content.Context
import com.cozydesk.app.domain.contract.StreamResolutionResult
import com.cozydesk.app.domain.contract.TrackStreamResolver
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.CoroutineDispatcher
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

/**
 * 应用级书桌音乐双源播放控制器（Phase 3 本地 SAF + Phase 4 网易云直连）。
 *
 * 通过 [PlaybackEngineAdapter] 接缝解耦底层 Media3 [androidx.media3.session.MediaController]，对外提供：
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
class MusicPlayerController internal constructor(
    private val engine: PlaybackEngineAdapter,
    private val streamResolver: TrackStreamResolver,
    private val controllerScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainThreadDispatch: (() -> Unit) -> Unit = { it() },
    private val ownsScope: Boolean = false,
    private val positionPollIntervalMs: Long = POSITION_POLL_INTERVAL_MS
) {
    constructor(
        context: Context,
        streamResolver: TrackStreamResolver
    ) : this(
        engine = Media3PlaybackEngineAdapter(context),
        streamResolver = streamResolver,
        controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        ioDispatcher = Dispatchers.IO,
        mainThreadDispatch = createAndroidMainThreadDispatcher(),
        ownsScope = true
    )

    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _invalidTrackUris = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val invalidTrackUris: SharedFlow<String> = _invalidTrackUris.asSharedFlow()

    private val skipGuard = PlaybackSkipGuard(hardMaxSkips = DEFAULT_MAX_CONSECUTIVE_SKIPS)
    private val retryPolicy = NeteaseStreamRetryPolicy(maxRetriesPerTrack = 1)

    private var positionTickerJob: Job? = null
    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null

    private var localTracks: List<AudioTrack> = emptyList()
    private var neteaseTracks: List<AudioTrack> = emptyList()

    private var activePlaybackSource: TrackSource = TrackSource.LOCAL
    private var activePlaybackQueue: List<AudioTrack> = emptyList()
    private var activePlaybackIndex: Int = -1
    private var activeNeteaseTrack: AudioTrack? = null
    private var priorityNextCount: Int = 0
    private var hasCustomQueueEdits: Boolean = false

    private var loadedQueueKeys: List<String> = emptyList()
    private var pendingPlayTrack: AudioTrack? = null
    private var pendingTogglePlay: Boolean = false

    private var neteaseRequestSequence: Long = 0L
    private var prefetchedForRequestId: Long = -1L
    private var handledEndedRequestId: Long = -1L

    // PRD #4 / PRD #9: 临时增益系数（绝不修改 _state.value.volume 中保存的用户音量滑块值）
    private var linkageGainMultiplier: Float = 1f
    private var sleepFadeGainMultiplier: Float = 1f

    private var isReleased: Boolean = false

    private val engineListener = object : PlaybackEngineListener {
        override fun onConnected() {
            runOnMain {
                if (isReleased) return@runOnMain
                onEngineConnected()
            }
        }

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
            syncStateFromEngine()
        }

        override fun onPlaybackStateChanged(playbackState: EnginePlaybackState) {
            if (!engine.isConnected) return
            when (playbackState) {
                EnginePlaybackState.READY -> {
                    if (engine.isPlaying || engine.playWhenReady) {
                        skipGuard.reset()
                        retryPolicy.reset()
                        if (activePlaybackSource == TrackSource.NETEASE) {
                            maybePrefetchNextNeteaseTrack()
                        }
                    }
                    syncStateFromEngine()
                }

                EnginePlaybackState.ENDED -> {
                    stopPositionTicker()
                    handlePlaybackEnded()
                }

                else -> {
                    syncStateFromEngine()
                }
            }
        }

        override fun onMediaItemTransition(mediaId: String?) {
            if (activePlaybackSource == TrackSource.LOCAL && priorityNextCount > 0 && mediaId != null) {
                val transitionedIndex = activePlaybackQueue.indexOfFirst { it.trackKey() == mediaId }
                if (transitionedIndex == activePlaybackIndex + 1) {
                    priorityNextCount = (priorityNextCount - 1).coerceAtLeast(0)
                    if (priorityNextCount == 0 && engine.isConnected && !hasMixedSources(activePlaybackQueue)) {
                        applyRepeatModeToEngine(_state.value.repeatMode)
                    }
                }
            }
            syncStateFromEngine()
        }

        override fun onRepeatModeChanged(repeatMode: EngineRepeatMode) {
            if (activePlaybackSource == TrackSource.LOCAL && priorityNextCount == 0) {
                syncRepeatModeFromEngine()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (activePlaybackSource == TrackSource.LOCAL && priorityNextCount == 0) {
                syncRepeatModeFromEngine()
            }
        }

        override fun onPlayerError(error: EngineError) {
            handlePlaybackError(error)
        }
    }

    init {
        engine.setListener(engineListener)
        engine.connect()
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

            if (isNeteaseActive || hasCustomQueueEdits) {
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
                        activeQueueSize = activePlaybackQueue.size,
                        activeQueue = activePlaybackQueue,
                        activeQueueIndex = activePlaybackIndex,
                        priorityNextCount = priorityNextCount
                    )
                }
                return@runOnMain
            }

            activePlaybackSource = TrackSource.LOCAL
            activePlaybackQueue = tracks

            val currentUri = engine.currentMediaItemId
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
                    activeQueueSize = activePlaybackQueue.size,
                    activeQueue = activePlaybackQueue,
                    activeQueueIndex = activePlaybackIndex,
                    priorityNextCount = priorityNextCount
                )
            }

            if (!engine.isConnected) return@runOnMain
            syncEngineQueuePreservingCurrent(tracks)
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
            if (hasCustomQueueEdits) {
                val queueIndex = activePlaybackQueue.indexOfFirst {
                    it.source == TrackSource.LOCAL && it.uri == trackUri
                }
                localTracks = updatedTracks
                if (queueIndex >= 0) {
                    removeFromQueueAtInternal(queueIndex, emitNotice = false)
                } else {
                    _state.update { state ->
                        val displayed = if (state.source == MusicSourceType.LOCAL) updatedTracks else state.playlist
                        state.copy(
                            playlist = displayed,
                            currentIndex = resolveDisplayedIndex(displayed, state.currentTrack),
                            localTrackCount = updatedTracks.size
                        )
                    }
                }
                return@runOnMain
            }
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
                if (hasCustomQueueEdits || priorityNextCount > 0) {
                    val existingKeys = activePlaybackQueue.map { it.trackKey() }.toHashSet()
                    val additions = tracks.filter { it.trackKey() !in existingKeys }
                    if (additions.isNotEmpty()) {
                        activePlaybackQueue = activePlaybackQueue + additions
                    }
                } else {
                    activePlaybackQueue = tracks
                    activePlaybackIndex = matchedActiveIndex
                }
            }

            _state.update { state ->
                if (state.source != MusicSourceType.NETEASE) {
                    state.copy(
                        localTrackCount = localTracks.size,
                        activeQueueSize = activePlaybackQueue.size,
                        activeQueue = activePlaybackQueue,
                        activeQueueIndex = activePlaybackIndex,
                        priorityNextCount = priorityNextCount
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
                        activeQueueSize = activePlaybackQueue.size,
                        activeQueue = activePlaybackQueue,
                        activeQueueIndex = activePlaybackIndex,
                        priorityNextCount = priorityNextCount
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
                    activeQueueSize = activePlaybackQueue.size,
                    activeQueue = activePlaybackQueue,
                    activeQueueIndex = activePlaybackIndex,
                    priorityNextCount = priorityNextCount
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
            hasCustomQueueEdits = false
            priorityNextCount = 0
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

            hasCustomQueueEdits = false
            priorityNextCount = 0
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

    /**
     * 将任意曲目加入「下一首播放」优先队列：
     * - 保持先进先出（FIFO）插播顺序；
     * - 在 [PlaybackRepeatMode.SHUFFLE] 模式下，插播曲目严格按入队顺序优先播放完毕后才恢复随机；
     * - 若当前活跃队列为空，则建立单曲队列并就绪，不意外打断或清空本地/网易云歌单。
     */
    fun enqueuePlayNext(track: AudioTrack) {
        runOnMain {
            if (isReleased) return@runOnMain
            hasCustomQueueEdits = true

            if (activePlaybackQueue.isEmpty()) {
                activePlaybackQueue = listOf(track)
                activePlaybackIndex = 0
                priorityNextCount = 0
                activePlaybackSource = track.source
                activeNeteaseTrack = track.takeIf { it.source == TrackSource.NETEASE }

                val displayed = tracksForSource(_state.value.source)
                _state.update { state ->
                    state.copy(
                        currentTrack = track,
                        currentIndex = resolveDisplayedIndex(displayed, track),
                        durationMs = track.durationMs,
                        positionMs = 0L,
                        localTrackCount = localTracks.size,
                        activeQueueSize = 1,
                        activeQueue = activePlaybackQueue,
                        activeQueueIndex = 0,
                        priorityNextCount = 0
                    )
                }
                if (track.source == TrackSource.LOCAL && engine.isConnected) {
                    syncEngineQueuePreservingCurrent(activePlaybackQueue)
                }
                _events.tryEmit("已加入播放队列：《${track.title}》")
                return@runOnMain
            }

            val mutable = activePlaybackQueue.toMutableList()
            var cur = activePlaybackIndex.coerceIn(0, mutable.lastIndex)
            val existingIdx = findTrackIndex(mutable, track)
            val windowStart = cur + 1
            val windowEnd = (cur + priorityNextCount).coerceAtMost(mutable.lastIndex)

            if (existingIdx in windowStart..windowEnd) {
                mutable.removeAt(existingIdx)
                val insertPos = (cur + priorityNextCount).coerceIn(0, mutable.size)
                mutable.add(insertPos, track)
            } else {
                if (existingIdx >= 0 && existingIdx != cur) {
                    mutable.removeAt(existingIdx)
                    if (existingIdx < cur) {
                        cur--
                    }
                }
                val insertPos = (cur + 1 + priorityNextCount).coerceIn(0, mutable.size)
                mutable.add(insertPos, track)
                priorityNextCount++
            }

            activePlaybackQueue = mutable
            activePlaybackIndex = cur

            if (activePlaybackSource == TrackSource.LOCAL && engine.isConnected) {
                if (!hasMixedSources(activePlaybackQueue)) {
                    syncEngineQueuePreservingCurrent(activePlaybackQueue)
                    if (priorityNextCount > 0) {
                        runCatching { engine.setShuffleModeEnabled(false) }
                    }
                } else {
                    // 跨源插播（本地队列中插入网易云曲目）：保持当前本地曲目继续播放不中断，
                    // 切至单曲不自动循环以便 ENDED 时无缝切入网易云曲目。
                    applyNeteaseSingleItemRepeatMode()
                }
            }

            _state.update { state ->
                state.copy(
                    localTrackCount = localTracks.size,
                    activeQueueSize = activePlaybackQueue.size,
                    activeQueue = activePlaybackQueue,
                    activeQueueIndex = activePlaybackIndex,
                    priorityNextCount = priorityNextCount
                )
            }
            _events.tryEmit("已加入下一首播放：《${track.title}》")
        }
    }

    /**
     * 在「当前队列」视图中点击指定索引直接跳转播放。
     */
    fun playQueueItemAt(index: Int) {
        runOnMain {
            if (isReleased) return@runOnMain
            if (index !in activePlaybackQueue.indices) return@runOnMain

            priorityNextCount = if (index in (activePlaybackIndex + 1)..(activePlaybackIndex + priorityNextCount)) {
                (activePlaybackIndex + priorityNextCount - index).coerceAtLeast(0)
            } else {
                0
            }
            playActiveQueueIndex(index = index, resetGuard = true)
        }
    }

    /**
     * 仅从当前活跃播放队列移除指定索引的曲目，绝不删除本地文件或 Room 数据库记录。
     */
    fun removeFromQueueAt(index: Int) {
        runOnMain {
            if (isReleased) return@runOnMain
            removeFromQueueAtInternal(index = index, emitNotice = false)
        }
    }

    /**
     * 一键清空当前活跃播放队列并停止播放（绝不删除本地曲库或网易云歌单）。
     */
    fun clearQueue() {
        runOnMain {
            if (isReleased) return@runOnMain
            clearQueueInternal(emitNotice = true)
        }
    }

    private fun removeFromQueueAtInternal(index: Int, emitNotice: Boolean) {
        if (index !in activePlaybackQueue.indices) return
        hasCustomQueueEdits = true

        val wasPlaying = _state.value.isPlaying || engine.isPlaying
        val oldCur = activePlaybackIndex
        val mutable = activePlaybackQueue.toMutableList()
        val removedTrack = mutable.removeAt(index)

        if (index in (oldCur + 1)..(oldCur + priorityNextCount)) {
            priorityNextCount = (priorityNextCount - 1).coerceAtLeast(0)
        }

        if (mutable.isEmpty()) {
            clearQueueInternal(emitNotice = false)
            if (emitNotice) {
                _events.tryEmit("已移出队列：《${removedTrack.title}》")
            }
            return
        }

        when {
            index < oldCur -> {
                activePlaybackQueue = mutable
                activePlaybackIndex = oldCur - 1
                if (activePlaybackSource == TrackSource.LOCAL && !hasMixedSources(mutable) && engine.isConnected) {
                    syncEngineQueuePreservingCurrent(mutable)
                }
                publishQueueSnapshot()
            }

            index > oldCur -> {
                activePlaybackQueue = mutable
                if (activePlaybackSource == TrackSource.LOCAL && !hasMixedSources(mutable) && engine.isConnected) {
                    syncEngineQueuePreservingCurrent(mutable)
                    if (priorityNextCount == 0) {
                        applyRepeatModeToEngine(_state.value.repeatMode)
                    }
                }
                publishQueueSnapshot()
            }

            else -> {
                // 移除了当前正在播放/选中的曲目
                activePlaybackQueue = mutable
                val nextIndex = index.coerceAtMost(mutable.lastIndex)
                activePlaybackIndex = nextIndex
                if (wasPlaying) {
                    playActiveQueueIndex(index = nextIndex, resetGuard = true)
                } else {
                    cancelNeteaseJobs()
                    stopPositionTicker()
                    val nextTrack = mutable[nextIndex]
                    activePlaybackSource = nextTrack.source
                    activeNeteaseTrack = nextTrack.takeIf { it.source == TrackSource.NETEASE }
                    if (engine.isConnected) {
                        if (nextTrack.source == TrackSource.LOCAL && !hasMixedSources(mutable)) {
                            syncEngineQueuePreservingCurrent(mutable)
                        } else {
                            runCatching {
                                engine.pause()
                                engine.clearMediaItems()
                            }
                            loadedQueueKeys = emptyList()
                        }
                    }
                    val displayed = tracksForSource(_state.value.source)
                    _state.update { state ->
                        state.copy(
                            currentTrack = nextTrack,
                            currentIndex = resolveDisplayedIndex(displayed, nextTrack),
                            isPlaying = false,
                            positionMs = 0L,
                            durationMs = nextTrack.durationMs,
                            localTrackCount = localTracks.size,
                            activeQueueSize = activePlaybackQueue.size,
                            activeQueue = activePlaybackQueue,
                            activeQueueIndex = activePlaybackIndex,
                            priorityNextCount = priorityNextCount
                        )
                    }
                }
            }
        }
        if (emitNotice) {
            _events.tryEmit("已移出队列：《${removedTrack.title}》")
        }
    }

    private fun clearQueueInternal(emitNotice: Boolean) {
        hasCustomQueueEdits = true
        pendingPlayTrack = null
        pendingTogglePlay = false
        cancelNeteaseJobs()
        stopPositionTicker()
        skipGuard.reset()
        retryPolicy.reset()
        activePlaybackQueue = emptyList()
        activePlaybackIndex = -1
        activeNeteaseTrack = null
        priorityNextCount = 0
        loadedQueueKeys = emptyList()
        if (engine.isConnected) {
            runCatching {
                engine.pause()
                engine.clearMediaItems()
            }
        }
        _state.update { state ->
            state.copy(
                currentTrack = null,
                currentIndex = -1,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                localTrackCount = localTracks.size,
                activeQueueSize = 0,
                activeQueue = emptyList(),
                activeQueueIndex = -1,
                priorityNextCount = 0
            )
        }
        if (emitNotice) {
            _events.tryEmit("已清空当前播放队列")
        }
    }

    private fun publishQueueSnapshot() {
        val displayed = tracksForSource(_state.value.source)
        _state.update { state ->
            state.copy(
                currentIndex = resolveDisplayedIndex(displayed, state.currentTrack),
                localTrackCount = localTracks.size,
                activeQueueSize = activePlaybackQueue.size,
                activeQueue = activePlaybackQueue,
                activeQueueIndex = activePlaybackIndex,
                priorityNextCount = priorityNextCount
            )
        }
    }

    private fun consumeNextPriorityIndex(): Int? {
        if (priorityNextCount <= 0) return null
        val nextIndex = activePlaybackIndex + 1
        if (nextIndex !in activePlaybackQueue.indices) {
            priorityNextCount = 0
            return null
        }
        priorityNextCount--
        return nextIndex
    }

    private fun playActiveQueueIndex(index: Int, resetGuard: Boolean) {
        val queue = activePlaybackQueue
        if (index !in queue.indices) return
        val target = queue[index]
        when (target.source) {
            TrackSource.NETEASE -> {
                activePlaybackSource = TrackSource.NETEASE
                playNeteaseTrackAt(index = index, resetGuard = resetGuard)
            }

            TrackSource.LOCAL -> {
                playLocalTrackAt(index = index, queue = queue, resetGuard = resetGuard)
            }
        }
    }

    private fun hasMixedSources(queue: List<AudioTrack>): Boolean =
        queue.any { it.source == TrackSource.LOCAL } && queue.any { it.source == TrackSource.NETEASE }

    fun togglePlayPause() {
        runOnMain {
            if (isReleased) return@runOnMain
            if (!engine.isConnected) {
                val hasAnyTracks = activePlaybackQueue.isNotEmpty() ||
                    tracksForSource(_state.value.source).isNotEmpty()
                if (hasAnyTracks) {
                    pendingTogglePlay = true
                    engine.connect()
                }
                return@runOnMain
            }

            if (engine.isPlaying) {
                runCatching { engine.pause() }
                syncStateFromEngine()
                return@runOnMain
            }

            if (resolveJob?.isActive == true) {
                return@runOnMain
            }

            if (activePlaybackSource == TrackSource.NETEASE && activePlaybackQueue.isNotEmpty()) {
                val canResumeDirectly = engine.mediaItemCount > 0 &&
                    activeNeteaseTrack != null &&
                    engine.currentMediaItemId == activeNeteaseTrack?.trackKey() &&
                    (engine.playbackState == EnginePlaybackState.READY ||
                        engine.playbackState == EnginePlaybackState.BUFFERING)

                if (canResumeDirectly) {
                    skipGuard.reset()
                    runCatching { engine.play() }
                    syncStateFromEngine()
                } else {
                    val targetIndex = activePlaybackIndex.takeIf { it in activePlaybackQueue.indices } ?: 0
                    playNeteaseTrackAt(index = targetIndex, resetGuard = true)
                }
                return@runOnMain
            }

            if (activePlaybackSource == TrackSource.LOCAL && activePlaybackQueue.isNotEmpty() &&
                (_state.value.currentTrack == null || _state.value.currentTrack?.source == TrackSource.LOCAL)
            ) {
                val targetIndex = activePlaybackIndex.takeIf { it in activePlaybackQueue.indices } ?: 0
                if (hasMixedSources(activePlaybackQueue)) {
                    playLocalTrackAt(index = targetIndex, queue = activePlaybackQueue, resetGuard = true)
                    return@runOnMain
                }
                runCatching {
                    skipGuard.reset()
                    if (engine.mediaItemCount == 0 || loadedQueueKeys != activePlaybackQueue.map { it.trackKey() }) {
                        ensureLocalQueueLoaded(activePlaybackQueue, startIndex = targetIndex)
                        engine.seekToDefaultPosition(targetIndex)
                        engine.prepare()
                        engine.play()
                    } else if (engine.playbackState == EnginePlaybackState.ENDED) {
                        engine.seekToDefaultPosition(0)
                        engine.prepare()
                        engine.play()
                    } else if (engine.playbackState == EnginePlaybackState.IDLE) {
                        engine.prepare()
                        engine.play()
                    } else {
                        engine.play()
                    }
                }
                syncStateFromEngine()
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
                engine.seekTo(clamped)
            }
        }
    }

    fun skipToNext() {
        runOnMain {
            if (isReleased) return@runOnMain
            skipGuard.reset()

            // 「下一首播放」手动插播队列严格优先于随机/顺序切歌
            val priorityIndex = consumeNextPriorityIndex()
            if (priorityIndex != null) {
                playActiveQueueIndex(index = priorityIndex, resetGuard = true)
                return@runOnMain
            }

            if (activePlaybackQueue.isNotEmpty() &&
                (activePlaybackSource == TrackSource.NETEASE || hasMixedSources(activePlaybackQueue))
            ) {
                val nextIndex = skipGuard.nextIndex(
                    currentIndex = activePlaybackIndex,
                    playlistSize = activePlaybackQueue.size,
                    repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
                )
                if (nextIndex in activePlaybackQueue.indices) {
                    playActiveQueueIndex(index = nextIndex, resetGuard = true)
                }
                return@runOnMain
            }

            val localQueue = activePlaybackQueue.takeIf { it.isNotEmpty() } ?: localTracks
            if (activePlaybackSource == TrackSource.LOCAL && localQueue.isNotEmpty()) {
                if (!engine.isConnected) {
                    val nextIndex = skipGuard.nextIndex(
                        currentIndex = activePlaybackIndex,
                        playlistSize = localQueue.size,
                        repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
                    )
                    if (nextIndex in localQueue.indices) {
                        playLocalTrackAt(index = nextIndex, queue = localQueue, resetGuard = true)
                    }
                    return@runOnMain
                }

                runCatching {
                    if (engine.mediaItemCount == 0 || loadedQueueKeys != localQueue.map { it.trackKey() }) {
                        val nextIndex = skipGuard.nextIndex(
                            currentIndex = activePlaybackIndex,
                            playlistSize = localQueue.size,
                            repeatMode = effectiveSkipRepeatMode(_state.value.repeatMode)
                        ).coerceIn(0, localQueue.lastIndex)
                        playLocalTrackAt(index = nextIndex, queue = localQueue, resetGuard = true)
                        return@runCatching
                    }
                    applyRepeatModeToEngine(_state.value.repeatMode)
                    if (engine.repeatMode == EngineRepeatMode.ONE) {
                        val nextIndex = (engine.currentMediaItemIndex + 1).mod(engine.mediaItemCount)
                        engine.seekToDefaultPosition(nextIndex)
                    } else if (engine.hasNextMediaItem) {
                        engine.seekToNext()
                    } else {
                        engine.seekToDefaultPosition(0)
                    }
                    engine.prepare()
                    engine.play()
                }
                syncStateFromEngine()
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

            if (activePlaybackQueue.isNotEmpty() &&
                (activePlaybackSource == TrackSource.NETEASE || hasMixedSources(activePlaybackQueue))
            ) {
                val prevIndex = skipGuard.previousIndex(
                    currentIndex = activePlaybackIndex,
                    playlistSize = activePlaybackQueue.size,
                    repeatMode = _state.value.repeatMode
                )
                if (prevIndex in activePlaybackQueue.indices) {
                    playActiveQueueIndex(index = prevIndex, resetGuard = true)
                }
                return@runOnMain
            }

            val localQueue = activePlaybackQueue.takeIf { it.isNotEmpty() } ?: localTracks
            if (activePlaybackSource == TrackSource.LOCAL && localQueue.isNotEmpty()) {
                if (!engine.isConnected) {
                    val prevIndex = skipGuard.previousIndex(
                        currentIndex = activePlaybackIndex,
                        playlistSize = localQueue.size,
                        repeatMode = _state.value.repeatMode
                    )
                    if (prevIndex in localQueue.indices) {
                        playLocalTrackAt(index = prevIndex, queue = localQueue, resetGuard = true)
                    }
                    return@runOnMain
                }

                runCatching {
                    if (engine.mediaItemCount == 0 || loadedQueueKeys != localQueue.map { it.trackKey() }) {
                        val prevIndex = skipGuard.previousIndex(
                            currentIndex = activePlaybackIndex,
                            playlistSize = localQueue.size,
                            repeatMode = _state.value.repeatMode
                        ).coerceIn(0, localQueue.lastIndex)
                        playLocalTrackAt(index = prevIndex, queue = localQueue, resetGuard = true)
                        return@runCatching
                    }
                    if (engine.repeatMode == EngineRepeatMode.ONE) {
                        val prevIndex = (engine.currentMediaItemIndex - 1).mod(engine.mediaItemCount)
                        engine.seekToDefaultPosition(prevIndex)
                    } else if (engine.hasPreviousMediaItem) {
                        engine.seekToPrevious()
                    } else {
                        engine.seekToDefaultPosition(engine.mediaItemCount - 1)
                    }
                    engine.prepare()
                    engine.play()
                }
                syncStateFromEngine()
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
            if (engine.isConnected) {
                if (activePlaybackSource == TrackSource.LOCAL && !hasMixedSources(activePlaybackQueue)) {
                    applyRepeatModeToEngine(nextMode)
                    if (priorityNextCount > 0 && nextMode == PlaybackRepeatMode.SHUFFLE) {
                        runCatching { engine.setShuffleModeEnabled(false) }
                    }
                } else {
                    applyNeteaseSingleItemRepeatMode()
                }
            }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        applyEffectiveVolumeToEngine()
    }

    /**
     * 调整番茄钟音频联动临时增益系数（0f..1f），不改动 [state] 中的用户音量滑块值。
     */
    fun setLinkageGainMultiplier(multiplier: Float) {
        val clamped = if (multiplier.isFinite()) multiplier.coerceIn(0f, 1f) else 1f
        if (linkageGainMultiplier == clamped) return
        linkageGainMultiplier = clamped
        applyEffectiveVolumeToEngine()
    }

    /**
     * 调整定时淡出临时增益系数（0f..1f），不改动 [state] 中的用户音量滑块值。
     */
    fun setSleepFadeGainMultiplier(multiplier: Float) {
        val clamped = if (multiplier.isFinite()) multiplier.coerceIn(0f, 1f) else 1f
        if (sleepFadeGainMultiplier == clamped) return
        sleepFadeGainMultiplier = clamped
        applyEffectiveVolumeToEngine()
    }

    /**
     * 仅在正在播放时暂停（供番茄钟联动与定时淡出调用，不触发切歌或连接）。
     */
    fun pausePlayback() {
        runOnMain {
            if (isReleased || !engine.isConnected) return@runOnMain
            if (engine.isPlaying || engine.playWhenReady) {
                runCatching { engine.pause() }
                syncStateFromEngine()
            }
        }
    }

    /**
     * 仅在已有活跃播放队列且当前暂停时恢复播放（供番茄钟联动调用）。
     */
    fun resumePlayback() {
        runOnMain {
            if (isReleased || _state.value.isPlaying) return@runOnMain
            if (!engine.isConnected) {
                if (activePlaybackQueue.isNotEmpty()) {
                    pendingTogglePlay = true
                    engine.connect()
                }
                return@runOnMain
            }
            if (activePlaybackQueue.isNotEmpty()) {
                togglePlayPause()
            }
        }
    }

    private fun applyEffectiveVolumeToEngine() {
        val effective = (_state.value.volume * linkageGainMultiplier * sleepFadeGainMultiplier)
            .coerceIn(0f, 1f)
        runOnMain {
            if (isReleased) return@runOnMain
            runCatching {
                engine.setVolume(effective)
            }
        }
    }

    fun release() {
        runOnMain {
            if (isReleased) return@runOnMain
            isReleased = true
            cancelNeteaseJobs()
            stopPositionTicker()
            engine.release()
            if (ownsScope) {
                controllerScope.cancel()
            }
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
                activeQueueSize = activePlaybackQueue.size,
                activeQueue = activePlaybackQueue,
                activeQueueIndex = activePlaybackIndex,
                priorityNextCount = priorityNextCount
            )
        }

        if (!engine.isConnected) {
            pendingPlayTrack = targetTrack
            pendingTogglePlay = false
            engine.connect()
            return
        }

        runCatching {
            if (hasMixedSources(queue)) {
                applyNeteaseSingleItemRepeatMode()
                engine.setSingleMediaItem(targetTrack.toEngineQueueItem(), 0L)
                loadedQueueKeys = listOf(targetTrack.trackKey())
            } else {
                applyRepeatModeToEngine(_state.value.repeatMode)
                if (priorityNextCount > 0 && _state.value.repeatMode == PlaybackRepeatMode.SHUFFLE) {
                    engine.setShuffleModeEnabled(false)
                }
                ensureLocalQueueLoaded(queue, startIndex = index)
                if (engine.currentMediaItemIndex != index || engine.currentPositionMs > 0L) {
                    engine.seekToDefaultPosition(index)
                }
            }
            engine.prepare()
            engine.play()
        }
        syncStateFromEngine()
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
                activeQueueSize = activePlaybackQueue.size,
                activeQueue = activePlaybackQueue,
                activeQueueIndex = activePlaybackIndex,
                priorityNextCount = priorityNextCount
            )
        }

        if (!engine.isConnected) {
            pendingPlayTrack = targetTrack
            pendingTogglePlay = false
            engine.connect()
            return
        }

        runCatching {
            if (engine.isPlaying) {
                engine.pause()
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

                    if (!engine.isConnected) return@launch
                    val queueItem = targetTrack.toEngineQueueItem(resolvedUri = resolvedUri)
                    runCatching {
                        applyNeteaseSingleItemRepeatMode()
                        engine.setSingleMediaItem(queueItem, 0L)
                        loadedQueueKeys = listOf(targetTrack.trackKey())
                        engine.prepare()
                        engine.play()
                    }
                    syncStateFromEngine()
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
        prefetchJob = controllerScope.launch(ioDispatcher) {
            runCatching {
                streamResolver.resolvePlayableStream(nextTrack)
            }
        }
    }

    private fun handlePlaybackEnded() {
        val isMixedLocal = activePlaybackSource == TrackSource.LOCAL && hasMixedSources(activePlaybackQueue)
        if (activePlaybackSource != TrackSource.NETEASE && !isMixedLocal) {
            syncStateFromEngine()
            return
        }
        if (resolveJob?.isActive == true) {
            return
        }
        val currentRequestId = neteaseRequestSequence
        if (activePlaybackSource == TrackSource.NETEASE && handledEndedRequestId == currentRequestId) {
            return
        }
        if (activePlaybackSource == TrackSource.NETEASE) {
            handledEndedRequestId = currentRequestId
        }

        val queue = activePlaybackQueue
        if (queue.isEmpty()) {
            syncStateFromEngine()
            return
        }

        if (_state.value.repeatMode != PlaybackRepeatMode.SINGLE_LOOP) {
            val priorityIndex = consumeNextPriorityIndex()
            if (priorityIndex != null) {
                playActiveQueueIndex(index = priorityIndex, resetGuard = true)
                return
            }
        }

        val nextIndex = skipGuard.nextIndex(
            currentIndex = activePlaybackIndex,
            playlistSize = queue.size,
            repeatMode = _state.value.repeatMode
        )
        if (nextIndex in queue.indices) {
            playActiveQueueIndex(index = nextIndex, resetGuard = true)
        } else {
            syncStateFromEngine()
        }
    }

    private fun handlePlaybackError(error: EngineError) {
        if (!engine.isConnected) return
        if (activePlaybackSource == TrackSource.NETEASE) {
            handleNeteasePlaybackError(error)
        } else {
            handleLocalPlaybackError()
        }
    }

    private fun handleNeteasePlaybackError(error: EngineError) {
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
            runCatching { engine.stop() }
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

        runCatching { engine.stop() }
        playNeteaseTrackAt(index = nextIndex, resetGuard = false)
    }

    private fun isRecoverableNeteaseStreamError(error: EngineError): Boolean {
        if (error.httpStatusCode != null) {
            return NeteaseStreamRetryPolicy.isRecoverableHttpStatus(error.httpStatusCode)
        }
        return error.isRecoverableIo
    }

    private fun handleLocalPlaybackError() {
        val playlist = localTracks
        val failedIndex = engine.currentMediaItemIndex
        val failedMediaId = engine.currentMediaItemId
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

        val itemCount = engine.mediaItemCount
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
            engine.mediaIdAt(nextIndex)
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
            engine.seekToDefaultPosition(nextIndex)
            engine.prepare()
            engine.play()
        }
        syncStateFromEngine()
    }

    private fun stopPlaybackForCircuitBreaker(notice: String?) {
        skipGuard.reset()
        retryPolicy.reset()
        cancelNeteaseJobs()
        stopPositionTicker()
        runCatching {
            engine.pause()
            engine.stop()
        }
        if (!notice.isNullOrBlank()) {
            _events.tryEmit(notice)
        }
        syncStateFromEngine()
    }

    private fun onEngineConnected() {
        runCatching {
            val effective = (_state.value.volume * linkageGainMultiplier * sleepFadeGainMultiplier)
                .coerceIn(0f, 1f)
            engine.setVolume(effective)
            if (activePlaybackSource == TrackSource.LOCAL) {
                applyRepeatModeToEngine(_state.value.repeatMode)
            } else {
                applyNeteaseSingleItemRepeatMode()
            }
        }

        if (activePlaybackSource == TrackSource.LOCAL && localTracks.isNotEmpty()) {
            syncEngineQueuePreservingCurrent(localTracks)
        } else if (engine.mediaItemCount > 0) {
            loadedQueueKeys = List(engine.mediaItemCount) { idx ->
                engine.mediaIdAt(idx).orEmpty()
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
                syncStateFromEngine()
                if (engine.isPlaying) {
                    startPositionTicker()
                }
            }
        }
    }

    private fun syncEngineQueuePreservingCurrent(tracks: List<AudioTrack>) {
        val newKeys = tracks.map { it.trackKey() }
        if (newKeys == loadedQueueKeys && engine.mediaItemCount == newKeys.size) {
            syncStateFromEngine()
            return
        }

        runCatching {
            if (tracks.isEmpty()) {
                engine.clearMediaItems()
                loadedQueueKeys = emptyList()
                stopPositionTicker()
                syncStateFromEngine()
                return
            }

            val queueItems = tracks.map { it.toEngineQueueItem() }
            val currentItemIndex = engine.currentMediaItemIndex
            val currentMediaId = engine.currentMediaItemId
            val newIndexOfCurrent = currentMediaId?.let { id ->
                newKeys.indexOf(id)
            } ?: -1

            val canPreserveInPlace = engine.mediaItemCount > 0 &&
                currentItemIndex in 0 until engine.mediaItemCount &&
                newIndexOfCurrent >= 0

            if (canPreserveInPlace) {
                if (currentItemIndex + 1 < engine.mediaItemCount) {
                    engine.removeMediaItems(currentItemIndex + 1, engine.mediaItemCount)
                }
                if (currentItemIndex > 0) {
                    engine.removeMediaItems(0, currentItemIndex)
                }
                if (newIndexOfCurrent > 0) {
                    engine.addMediaItems(0, queueItems.subList(0, newIndexOfCurrent))
                }
                if (newIndexOfCurrent + 1 < queueItems.size) {
                    engine.addMediaItems(
                        newIndexOfCurrent + 1,
                        queueItems.subList(newIndexOfCurrent + 1, queueItems.size)
                    )
                }
                loadedQueueKeys = newKeys
            } else {
                val wasPlaying = engine.isPlaying
                val fallbackIndex = activePlaybackIndex.coerceIn(0, tracks.lastIndex)
                engine.setMediaItems(queueItems, fallbackIndex, 0L)
                engine.prepare()
                if (wasPlaying) {
                    engine.play()
                } else {
                    engine.pause()
                }
                loadedQueueKeys = newKeys
            }
        }
        syncStateFromEngine()
    }

    private fun ensureLocalQueueLoaded(
        tracks: List<AudioTrack>,
        startIndex: Int
    ) {
        val newKeys = tracks.map { it.trackKey() }
        if (engine.mediaItemCount == newKeys.size && loadedQueueKeys == newKeys) {
            return
        }
        val queueItems = tracks.map { it.toEngineQueueItem() }
        engine.setMediaItems(queueItems, startIndex.coerceIn(0, tracks.lastIndex), 0L)
        loadedQueueKeys = newKeys
    }

    private fun applyRepeatModeToEngine(mode: PlaybackRepeatMode) {
        runCatching {
            when (mode) {
                PlaybackRepeatMode.LIST_LOOP -> {
                    engine.setShuffleModeEnabled(false)
                    engine.setRepeatMode(EngineRepeatMode.ALL)
                }

                PlaybackRepeatMode.SINGLE_LOOP -> {
                    engine.setShuffleModeEnabled(false)
                    engine.setRepeatMode(EngineRepeatMode.ONE)
                }

                PlaybackRepeatMode.SHUFFLE -> {
                    engine.setRepeatMode(EngineRepeatMode.ALL)
                    engine.setShuffleModeEnabled(true)
                }
            }
        }
    }

    private fun applyNeteaseSingleItemRepeatMode() {
        runCatching {
            engine.setShuffleModeEnabled(false)
            engine.setRepeatMode(EngineRepeatMode.OFF)
        }
    }

    private fun syncRepeatModeFromEngine() {
        if (!engine.isConnected) return
        val mappedMode = when {
            engine.repeatMode == EngineRepeatMode.ONE -> PlaybackRepeatMode.SINGLE_LOOP
            engine.shuffleModeEnabled -> PlaybackRepeatMode.SHUFFLE
            else -> PlaybackRepeatMode.LIST_LOOP
        }
        _state.update { current ->
            if (current.repeatMode == mappedMode) current else current.copy(repeatMode = mappedMode)
        }
    }

    private fun syncStateFromEngine() {
        if (!engine.isConnected) return
        val currentState = _state.value
        val displayed = tracksForSource(currentState.source)

        if (activePlaybackSource == TrackSource.NETEASE) {
            val resolvedTrack = activeNeteaseTrack
                ?: activePlaybackQueue.getOrNull(activePlaybackIndex)
                ?: currentState.currentTrack
            val displayIndex = resolveDisplayedIndex(displayed, resolvedTrack)
            val hasLoadedActiveItem = engine.mediaItemCount > 0 &&
                resolvedTrack != null &&
                engine.currentMediaItemId == resolvedTrack.trackKey()
            val rawPosition = if (hasLoadedActiveItem) {
                engine.currentPositionMs.coerceAtLeast(0L)
            } else {
                0L
            }
            val resolvedDuration = if (hasLoadedActiveItem) {
                resolveDurationMs(resolvedTrack)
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
                    isPlaying = engine.isPlaying,
                    positionMs = clampedPosition,
                    durationMs = resolvedDuration,
                    localTrackCount = localTracks.size,
                    activeQueueSize = activePlaybackQueue.size,
                    activeQueue = activePlaybackQueue,
                    activeQueueIndex = activePlaybackIndex,
                    priorityNextCount = priorityNextCount
                )
            }
            return
        }

        val localQueue = activePlaybackQueue.takeIf { it.isNotEmpty() } ?: localTracks
        val currentMediaId = engine.currentMediaItemId
        val matchedLocalIndex = when {
            currentMediaId != null -> localQueue.indexOfFirst { it.trackKey() == currentMediaId }
            engine.mediaItemCount > 0 && engine.currentMediaItemIndex in localQueue.indices ->
                engine.currentMediaItemIndex
            else -> -1
        }
        if (matchedLocalIndex >= 0) {
            activePlaybackIndex = matchedLocalIndex
        }

        val resolvedTrack = when {
            matchedLocalIndex >= 0 -> localQueue[matchedLocalIndex]
            currentState.currentTrack != null && engine.mediaItemCount == 0 -> currentState.currentTrack
            localQueue.isNotEmpty() -> localQueue.getOrNull(
                activePlaybackIndex.coerceIn(0, localQueue.lastIndex)
            )
            else -> null
        }
        val displayIndex = resolveDisplayedIndex(displayed, resolvedTrack)
        val rawPosition = if (engine.mediaItemCount > 0) {
            engine.currentPositionMs.coerceAtLeast(0L)
        } else {
            0L
        }
        val resolvedDuration = resolveDurationMs(resolvedTrack)
        val clampedPosition = if (resolvedDuration > 0L) {
            rawPosition.coerceAtMost(resolvedDuration)
        } else {
            rawPosition
        }

        _state.update { state ->
            state.copy(
                currentIndex = displayIndex,
                currentTrack = resolvedTrack,
                isPlaying = engine.isPlaying,
                positionMs = clampedPosition,
                durationMs = resolvedDuration,
                localTrackCount = localTracks.size,
                activeQueueSize = activePlaybackQueue.size,
                activeQueue = activePlaybackQueue,
                activeQueueIndex = activePlaybackIndex,
                priorityNextCount = priorityNextCount
            )
        }
    }

    private fun resolveDurationMs(track: AudioTrack?): Long {
        val engineDuration = engine.durationMs
        return if (engineDuration > 0L) {
            engineDuration
        } else {
            track?.durationMs?.coerceAtLeast(0L) ?: 0L
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = controllerScope.launch {
            while (isActive) {
                if (!engine.isConnected || !engine.isPlaying) {
                    break
                }
                val currentTrack = _state.value.currentTrack
                val dur = resolveDurationMs(currentTrack)
                val pos = engine.currentPositionMs.coerceAtLeast(0L).let {
                    if (dur > 0L) it.coerceAtMost(dur) else it
                }
                _state.update { state ->
                    if (state.positionMs == pos && state.durationMs == dur) {
                        state
                    } else {
                        state.copy(positionMs = pos, durationMs = dur)
                    }
                }
                delay(positionPollIntervalMs)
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

    private fun AudioTrack.toEngineQueueItem(resolvedUri: String = uri): EngineQueueItem =
        EngineQueueItem(
            mediaId = trackKey(),
            resolvedUri = resolvedUri,
            title = title,
            artist = artist,
            albumTitle = folderName,
            artworkUri = coverUrl?.takeIf { it.isNotBlank() }
                ?: artworkPath?.takeIf { it.isNotBlank() }
        )

    private fun runOnMain(block: () -> Unit) {
        mainThreadDispatch(block)
    }

    companion object {
        private const val POSITION_POLL_INTERVAL_MS = 500L
        private const val DEFAULT_MAX_CONSECUTIVE_SKIPS = 10
        internal const val CIRCUIT_BREAKER_NOTICE = "连续跳过多首不可播曲目，已暂停播放"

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
