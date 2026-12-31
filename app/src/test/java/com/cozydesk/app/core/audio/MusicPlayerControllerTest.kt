package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.contract.StreamResolutionResult
import com.cozydesk.app.domain.contract.TrackStreamResolver
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class MusicPlayerControllerTest {

    private class FakePlaybackEngineAdapter(
        initiallyConnected: Boolean = true
    ) : PlaybackEngineAdapter {
        private var listener: PlaybackEngineListener? = null
        private val items = mutableListOf<EngineQueueItem>()

        override var isConnected: Boolean = initiallyConnected
        override var isPlaying: Boolean = false
        override var playWhenReady: Boolean = false
        override var playbackState: EnginePlaybackState = EnginePlaybackState.IDLE
        override val mediaItemCount: Int get() = items.size
        override var currentMediaItemIndex: Int = -1
        override val currentMediaItemId: String?
            get() = items.getOrNull(currentMediaItemIndex)?.mediaId
        override var currentPositionMs: Long = 0L
        override var durationMs: Long = 0L
        private var _repeatMode: EngineRepeatMode = EngineRepeatMode.OFF
        private var _shuffleModeEnabled: Boolean = false
        override val repeatMode: EngineRepeatMode get() = _repeatMode
        override val shuffleModeEnabled: Boolean get() = _shuffleModeEnabled
        override val hasNextMediaItem: Boolean
            get() = currentMediaItemIndex in 0 until items.lastIndex
        override val hasPreviousMediaItem: Boolean
            get() = currentMediaItemIndex > 0

        val callLog = CopyOnWriteArrayList<String>()
        var connectCalls = 0
        var setMediaItemsCalls = 0
        var setSingleMediaItemCalls = 0
        var addMediaItemsCalls = 0
        var removeMediaItemsCalls = 0
        var clearMediaItemsCalls = 0
        var pauseCalls = 0
        var stopCalls = 0
        var lastSetSingleUri: String? = null
        var autoReadyOnPlay: Boolean = true

        fun currentIds(): List<String> = items.map { it.mediaId }

        fun simulateConnected() {
            isConnected = true
            listener?.onConnected()
        }

        fun emitError(error: EngineError) {
            listener?.onPlayerError(error)
        }

        fun emitEnded() {
            isPlaying = false
            playbackState = EnginePlaybackState.ENDED
            listener?.onPlaybackStateChanged(EnginePlaybackState.ENDED)
        }

        override fun setListener(listener: PlaybackEngineListener?) {
            this.listener = listener
        }

        override fun connect() {
            connectCalls++
            callLog += "connect"
            if (isConnected) {
                listener?.onConnected()
            }
        }

        override fun release() {
            callLog += "release"
            isConnected = false
            isPlaying = false
        }

        override fun setMediaItems(items: List<EngineQueueItem>, startIndex: Int, startPositionMs: Long) {
            setMediaItemsCalls++
            callLog += "setMediaItems(${items.size},$startIndex)"
            this.items.clear()
            this.items.addAll(items)
            currentMediaItemIndex = if (items.isEmpty()) -1 else startIndex.coerceIn(0, items.lastIndex)
            currentPositionMs = startPositionMs
        }

        override fun setSingleMediaItem(item: EngineQueueItem, startPositionMs: Long) {
            setSingleMediaItemCalls++
            lastSetSingleUri = item.resolvedUri
            callLog += "setSingleMediaItem(${item.mediaId})"
            items.clear()
            items.add(item)
            currentMediaItemIndex = 0
            currentPositionMs = startPositionMs
        }

        override fun addMediaItems(index: Int, items: List<EngineQueueItem>) {
            addMediaItemsCalls++
            callLog += "addMediaItems($index,${items.size})"
            this.items.addAll(index, items)
            if (index <= currentMediaItemIndex) {
                currentMediaItemIndex += items.size
            }
        }

        override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
            removeMediaItemsCalls++
            callLog += "removeMediaItems($fromIndex,$toIndex)"
            val removedCount = (toIndex - fromIndex).coerceAtLeast(0)
            this.items.subList(fromIndex, toIndex).clear()
            if (currentMediaItemIndex >= toIndex) {
                currentMediaItemIndex -= removedCount
            } else if (currentMediaItemIndex in fromIndex until toIndex) {
                currentMediaItemIndex = if (items.isEmpty()) -1 else fromIndex.coerceAtMost(items.lastIndex)
            }
        }

        override fun clearMediaItems() {
            clearMediaItemsCalls++
            callLog += "clearMediaItems"
            items.clear()
            currentMediaItemIndex = -1
            currentPositionMs = 0L
        }

        override fun mediaIdAt(index: Int): String? = items.getOrNull(index)?.mediaId

        override fun prepare() {
            callLog += "prepare"
            if (items.isNotEmpty() && autoReadyOnPlay) {
                playbackState = EnginePlaybackState.READY
                listener?.onPlaybackStateChanged(EnginePlaybackState.READY)
            }
        }

        override fun play() {
            callLog += "play"
            playWhenReady = true
            if (items.isNotEmpty() && autoReadyOnPlay) {
                isPlaying = true
                playbackState = EnginePlaybackState.READY
                listener?.onIsPlayingChanged(true)
            }
        }

        override fun pause() {
            pauseCalls++
            callLog += "pause"
            playWhenReady = false
            if (isPlaying) {
                isPlaying = false
                listener?.onIsPlayingChanged(false)
            }
        }

        override fun stop() {
            stopCalls++
            callLog += "stop"
            playWhenReady = false
            isPlaying = false
            playbackState = EnginePlaybackState.IDLE
        }

        override fun seekTo(positionMs: Long) {
            currentPositionMs = positionMs
        }

        override fun seekToDefaultPosition(mediaItemIndex: Int) {
            currentMediaItemIndex = if (items.isEmpty()) -1 else mediaItemIndex.coerceIn(0, items.lastIndex)
            currentPositionMs = 0L
        }

        override fun seekToNext() {
            if (hasNextMediaItem) {
                currentMediaItemIndex++
                currentPositionMs = 0L
            }
        }

        override fun seekToPrevious() {
            if (hasPreviousMediaItem) {
                currentMediaItemIndex--
                currentPositionMs = 0L
            }
        }

        override fun setRepeatMode(mode: EngineRepeatMode) {
            _repeatMode = mode
        }

        override fun setShuffleModeEnabled(enabled: Boolean) {
            _shuffleModeEnabled = enabled
        }

        override fun setVolume(volume: Float) = Unit
    }

    private class FakeStreamResolver : TrackStreamResolver {
        val resolveCalls = CopyOnWriteArrayList<Long>()
        val invalidatedIds = CopyOnWriteArrayList<Long>()
        var resolveHandler: suspend (AudioTrack) -> StreamResolutionResult = { track ->
            StreamResolutionResult.Playable("https://stream.example/${track.neteaseId}.mp3", false)
        }

        override suspend fun resolvePlayableStream(track: AudioTrack): StreamResolutionResult {
            track.neteaseId?.let { resolveCalls += it }
            return resolveHandler(track)
        }

        override fun invalidateCachedStream(track: AudioTrack) {
            track.neteaseId?.let { invalidatedIds += it }
        }
    }

    private suspend fun awaitUntil(timeoutMs: Long = 1_500L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Condition was not met within ${timeoutMs}ms")
            }
            delay(5L)
        }
    }

    private fun localTrack(id: Long, title: String = "Local $id") = AudioTrack(
        id = id,
        uri = "content://music/$id",
        title = title,
        artist = "Artist",
        durationMs = 180_000L,
        folderUri = "content://tree/study",
        folderName = "Study",
        source = TrackSource.LOCAL
    )

    private fun neteaseTrack(id: Long, playlistId: Long = 100L) = AudioTrack(
        id = id,
        uri = "netease://song/$id",
        title = "Cloud $id",
        artist = "Artist",
        durationMs = 200_000L,
        folderUri = "netease_playlist:$playlistId",
        folderName = "Playlist $playlistId",
        source = TrackSource.NETEASE,
        neteaseId = id
    )

    private fun withController(
        initiallyConnected: Boolean = true,
        block: suspend (
            controller: MusicPlayerController,
            engine: FakePlaybackEngineAdapter,
            resolver: FakeStreamResolver,
            events: CopyOnWriteArrayList<String>,
            invalidUris: CopyOnWriteArrayList<String>
        ) -> Unit
    ) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val engine = FakePlaybackEngineAdapter(initiallyConnected)
        val resolver = FakeStreamResolver()
        val controller = MusicPlayerController(
            engine = engine,
            streamResolver = resolver,
            controllerScope = scope,
            ioDispatcher = Dispatchers.Unconfined,
            mainThreadDispatch = { it() },
            ownsScope = false,
            positionPollIntervalMs = 5_000L
        )
        val events = CopyOnWriteArrayList<String>()
        val invalidUris = CopyOnWriteArrayList<String>()
        val eventsJob = controller.events.onEach { events += it }.launchIn(scope)
        val invalidJob = controller.invalidTrackUris.onEach { invalidUris += it }.launchIn(scope)
        try {
            block(controller, engine, resolver, events, invalidUris)
        } finally {
            eventsJob.cancel()
            invalidJob.cancel()
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun browsingIsolation_setNeteaseTracksSetSourceAndSyncLocalNeverInterruptOrResolve() = withController { controller, engine, resolver, _, _ ->
        val local = listOf(localTrack(1L), localTrack(2L))
        val netease = listOf(neteaseTrack(10L), neteaseTrack(11L))
        controller.syncLocalPlaylist(local, listOf(AuthorizedMusicFolder("content://tree/study", "Study")), false)
        controller.playTrack(local[0])
        assertTrue(controller.state.value.isPlaying)
        val pausesBefore = engine.pauseCalls

        // 切到网易云浏览歌单 + 再切回本地
        controller.setSource(MusicSourceType.NETEASE)
        controller.setNeteaseTracks(netease)
        controller.setSource(MusicSourceType.LOCAL)
        assertEquals(pausesBefore, engine.pauseCalls)
        assertTrue(resolver.resolveCalls.isEmpty())

        // 开始播网易云后，后台 syncLocalPlaylist 也不打断当前流
        controller.playTrack(netease[0])
        awaitUntil { controller.state.value.isPlaying && controller.state.value.currentTrack?.neteaseId == 10L }
        val pausesAfterNetease = engine.pauseCalls
        controller.syncLocalPlaylist(listOf(localTrack(3L)), emptyList(), false)
        assertEquals(pausesAfterNetease, engine.pauseCalls)
        assertTrue(controller.state.value.isPlaying)
        assertEquals(10L, controller.state.value.currentTrack?.neteaseId)
        assertEquals(1, controller.state.value.localTrackCount)
    }

    @Test
    fun activeVsNonActivePlaylistBatchExpansion_updatesQueueOnlyForMatchingPlaylist() = withController { controller, _, _, _, _ ->
        val batch1 = listOf(neteaseTrack(1L, 100L), neteaseTrack(2L, 100L))
        val batch2 = batch1 + listOf(neteaseTrack(3L, 100L), neteaseTrack(4L, 100L))
        val otherPlaylist = listOf(neteaseTrack(50L, 200L))

        controller.setNeteaseTracks(batch1)
        controller.playTrack(batch1[0])
        awaitUntil { controller.state.value.activeQueueSize == 2 }

        // 浏览另一张歌单不劫持活跃队列
        controller.setNeteaseTracks(otherPlaylist)
        assertEquals(2, controller.state.value.activeQueueSize)

        // 原歌单后台补齐 -> 无缝扩展队列
        controller.setNeteaseTracks(batch2)
        assertEquals(4, controller.state.value.activeQueueSize)
    }

    @Test
    fun deferredPlayAndToggle_replayOnEngineConnected() = withController(initiallyConnected = false) { controller, engine, _, _, _ ->
        val track = localTrack(1L)
        controller.syncLocalPlaylist(listOf(track), emptyList(), false)
        controller.playTrack(track)
        assertFalse(controller.state.value.isPlaying)

        engine.simulateConnected()
        awaitUntil { controller.state.value.isPlaying }
        assertEquals(track.uri, controller.state.value.currentTrack?.uri)

        // 再测延迟 togglePlayPause
        val toggleEngine = FakePlaybackEngineAdapter(initiallyConnected = false)
        val toggleScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val toggleController = MusicPlayerController(
            engine = toggleEngine,
            streamResolver = FakeStreamResolver(),
            controllerScope = toggleScope,
            ioDispatcher = Dispatchers.Unconfined,
            mainThreadDispatch = { it() }
        )
        try {
            toggleController.syncLocalPlaylist(listOf(track), emptyList(), false)
            toggleController.togglePlayPause()
            assertFalse(toggleController.state.value.isPlaying)
            toggleEngine.simulateConnected()
            awaitUntil { toggleController.state.value.isPlaying }
        } finally {
            toggleController.release()
            toggleScope.cancel()
        }
    }

    @Test
    fun staleResolveJobRace_ignoredViaRequestSequence() = withController { controller, engine, resolver, _, _ ->
        val track1 = neteaseTrack(1L)
        val track2 = neteaseTrack(2L)
        val gate1 = CompletableDeferred<StreamResolutionResult>()

        resolver.resolveHandler = { track ->
            if (track.neteaseId == 1L) gate1.await()
            else StreamResolutionResult.Playable("https://stream.example/2.mp3", false)
        }

        controller.setNeteaseTracks(listOf(track1, track2))
        controller.playTrack(track1)
        controller.playTrack(track2)
        awaitUntil { engine.lastSetSingleUri == "https://stream.example/2.mp3" }

        // 过期请求返回后不得覆盖第 2 首
        gate1.complete(StreamResolutionResult.Playable("https://stream.example/1.mp3", false))
        delay(25L)
        assertEquals("https://stream.example/2.mp3", engine.lastSetSingleUri)
        assertEquals(2L, controller.state.value.currentTrack?.neteaseId)
    }

    @Test
    fun neteaseRecoverable403_retriesOnceInvalidatingCache_thenSkips() = withController { controller, engine, resolver, events, _ ->
        val t1 = neteaseTrack(1L)
        val t2 = neteaseTrack(2L)
        val attempts = AtomicInteger(0)
        resolver.resolveHandler = { track ->
            if (track.neteaseId == 1L) {
                val n = attempts.incrementAndGet()
                StreamResolutionResult.Playable("https://stream.example/1_v$n.mp3", false)
            } else {
                StreamResolutionResult.Playable("https://stream.example/2.mp3", false)
            }
        }

        controller.setNeteaseTracks(listOf(t1, t2))
        controller.playTrack(t1)
        awaitUntil { engine.lastSetSingleUri == "https://stream.example/1_v1.mp3" }

        // 首次 403 -> 失效缓存并静默重试第 1 首（重试 URL 在 prepare 阶段失败，不触发 READY/isPlaying）
        engine.autoReadyOnPlay = false
        engine.emitError(EngineError(httpStatusCode = 403))
        awaitUntil { engine.lastSetSingleUri == "https://stream.example/1_v2.mp3" }
        assertEquals(listOf(1L), resolver.invalidatedIds.toList())
        assertTrue(events.isEmpty())

        // 重试后再遇 403 -> 自动跳过到第 2 首
        engine.emitError(EngineError(httpStatusCode = 403))
        awaitUntil { engine.lastSetSingleUri == "https://stream.example/2.mp3" }
        assertEquals(listOf(1L, 1L), resolver.invalidatedIds.toList())
        assertTrue(events.any { it.contains("Cloud 1") })
    }

    @Test
    fun circuitBreaker_haltsNeteaseAfterMaxSkips_andEmitsInvalidUrisForLocal() = withController { controller, engine, resolver, events, invalidUris ->
        // 网易云全 VIP 歌单触发熔断
        val vipQueue = (1L..12L).map { neteaseTrack(it) }
        resolver.resolveHandler = {
            StreamResolutionResult.Skip(reason = "VIP", isVipOrNoCopyright = true)
        }
        controller.setNeteaseTracks(vipQueue)
        controller.playTrack(vipQueue[0])

        awaitUntil { events.contains(MusicPlayerController.CIRCUIT_BREAKER_NOTICE) }
        assertFalse(controller.state.value.isPlaying)
        assertEquals(10, resolver.resolveCalls.size)

        // 本地全部失效（prepare 阶段即失败，未进入 READY/isPlaying）-> 上报 _invalidTrackUris 并触发熔断停播
        val badLocal = listOf(localTrack(101L), localTrack(102L))
        events.clear()
        engine.autoReadyOnPlay = false
        controller.syncLocalPlaylist(badLocal, emptyList(), false)
        controller.playTrack(badLocal[0])
        engine.emitError(EngineError(isRecoverableIo = true))
        engine.emitError(EngineError(isRecoverableIo = true))

        awaitUntil { invalidUris.size == 2 }
        assertEquals(listOf("content://music/101", "content://music/102"), invalidUris.toList())
        assertTrue(events.any { it.contains("重新扫描文件夹") })
    }

    @Test
    fun prefetchNextNeteaseTrack_runsOncePerRequestSequence() = withController { controller, engine, resolver, _, _ ->
        val t1 = neteaseTrack(1L)
        val t2 = neteaseTrack(2L)
        controller.setNeteaseTracks(listOf(t1, t2))
        controller.playTrack(t1)

        awaitUntil { resolver.resolveCalls.toList() == listOf(1L, 2L) }
        // 再次触发 READY/isPlaying 事件不应重复预取
        engine.pause()
        engine.play()
        delay(25L)
        assertEquals(listOf(1L, 2L), resolver.resolveCalls.toList())
    }

    @Test
    fun stateEnded_dedupedPerRequestId() = withController { controller, engine, resolver, _, _ ->
        val t1 = neteaseTrack(1L)
        val t2 = neteaseTrack(2L)
        controller.setNeteaseTracks(listOf(t1, t2))
        controller.playTrack(t1)
        awaitUntil { engine.lastSetSingleUri == "https://stream.example/1.mp3" }

        // 阻塞第 2 首解析，清掉第 1 首开播期已触发的预取记录后连续触发两次 ENDED，不应重复前进或重复解析
        resolver.resolveCalls.clear()
        val gate = CompletableDeferred<StreamResolutionResult>()
        resolver.resolveHandler = { track ->
            if (track.neteaseId == 2L) gate.await()
            else StreamResolutionResult.Playable("https://stream.example/${track.neteaseId}.mp3", false)
        }
        engine.emitEnded()
        engine.emitEnded()
        assertEquals(2L, controller.state.value.currentTrack?.neteaseId)

        gate.complete(StreamResolutionResult.Playable("https://stream.example/2.mp3", false))
        awaitUntil { engine.lastSetSingleUri == "https://stream.example/2.mp3" }
        assertEquals(2L, controller.state.value.currentTrack?.neteaseId)
        assertEquals(1, resolver.resolveCalls.count { it == 2L })
    }

    @Test
    fun localQueueSync_performsInPlaceDiffWithoutSetMediaItems() = withController { controller, engine, _, _, _ ->
        val t1 = localTrack(1L)
        val t2 = localTrack(2L)
        val t3 = localTrack(3L)
        val t4 = localTrack(4L)
        controller.syncLocalPlaylist(listOf(t1, t2, t3), emptyList(), false)
        controller.playTrack(t2)
        val setMediaCallsAfterStart = engine.setMediaItemsCalls

        // 在当前播放曲目 t2 前后增删 -> 原地 remove/add，不调用 setMediaItems
        controller.syncLocalPlaylist(listOf(t4, t2), emptyList(), false)
        assertEquals(setMediaCallsAfterStart, engine.setMediaItemsCalls)
        assertTrue(engine.removeMediaItemsCalls > 0)
        assertTrue(engine.addMediaItemsCalls > 0)
        assertEquals(listOf(t4.uri, t2.uri), engine.currentIds())
        assertEquals(t2.uri, engine.currentMediaItemId)
    }

    @Test
    fun removeLocalTrack_clearsPendingPlayTrackAndZombieItem() = withController(initiallyConnected = false) { controller, engine, _, _, _ ->
        val t1 = localTrack(1L)
        val t2 = localTrack(2L)
        controller.syncLocalPlaylist(listOf(t1, t2), emptyList(), false)
        controller.playTrack(t1)

        // 连接前删除待播曲目 t1 -> 连接后绝不播放僵尸 t1
        controller.removeLocalTrack(t1.uri)
        engine.simulateConnected()
        delay(25L)

        assertFalse(controller.state.value.isPlaying)
        assertEquals(listOf(t2.uri), engine.currentIds())
        assertEquals(t2.uri, controller.state.value.currentTrack?.uri)

        // 清空剩余曲目 -> 彻底空队列
        controller.removeLocalTrack(t2.uri)
        assertTrue(engine.currentIds().isEmpty())
        assertNull(controller.state.value.currentTrack)
    }
}
