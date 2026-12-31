package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.contract.StreamResolutionResult
import com.cozydesk.app.domain.contract.TrackStreamResolver
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPlayerQueueTest {

    private class QueueFakeEngine : PlaybackEngineAdapter {
        private var listener: PlaybackEngineListener? = null
        private val items = mutableListOf<EngineQueueItem>()

        override var isConnected: Boolean = true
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
        override val hasNextMediaItem: Boolean get() = currentMediaItemIndex in 0 until items.lastIndex
        override val hasPreviousMediaItem: Boolean get() = currentMediaItemIndex > 0

        var pauseCalls = 0

        fun emitEnded() {
            isPlaying = false
            playbackState = EnginePlaybackState.ENDED
            listener?.onPlaybackStateChanged(EnginePlaybackState.ENDED)
        }

        override fun setListener(listener: PlaybackEngineListener?) {
            this.listener = listener
        }

        override fun connect() {
            if (isConnected) listener?.onConnected()
        }

        override fun release() {
            isConnected = false
            isPlaying = false
        }

        override fun setMediaItems(items: List<EngineQueueItem>, startIndex: Int, startPositionMs: Long) {
            this.items.clear()
            this.items.addAll(items)
            currentMediaItemIndex = if (items.isEmpty()) -1 else startIndex.coerceIn(0, items.lastIndex)
            currentPositionMs = startPositionMs
        }

        override fun setSingleMediaItem(item: EngineQueueItem, startPositionMs: Long) {
            items.clear()
            items.add(item)
            currentMediaItemIndex = 0
            currentPositionMs = startPositionMs
        }

        override fun addMediaItems(index: Int, items: List<EngineQueueItem>) {
            this.items.addAll(index, items)
            if (index <= currentMediaItemIndex) {
                currentMediaItemIndex += items.size
            }
        }

        override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
            val removed = (toIndex - fromIndex).coerceAtLeast(0)
            this.items.subList(fromIndex, toIndex).clear()
            if (currentMediaItemIndex >= toIndex) {
                currentMediaItemIndex -= removed
            } else if (currentMediaItemIndex in fromIndex until toIndex) {
                currentMediaItemIndex = if (items.isEmpty()) -1 else fromIndex.coerceAtMost(items.lastIndex)
            }
        }

        override fun clearMediaItems() {
            items.clear()
            currentMediaItemIndex = -1
            currentPositionMs = 0L
        }

        override fun mediaIdAt(index: Int): String? = items.getOrNull(index)?.mediaId

        override fun prepare() {
            if (items.isNotEmpty()) {
                playbackState = EnginePlaybackState.READY
                listener?.onPlaybackStateChanged(EnginePlaybackState.READY)
            }
        }

        override fun play() {
            playWhenReady = true
            if (items.isNotEmpty()) {
                isPlaying = true
                playbackState = EnginePlaybackState.READY
                listener?.onIsPlayingChanged(true)
            }
        }

        override fun pause() {
            pauseCalls++
            playWhenReady = false
            if (isPlaying) {
                isPlaying = false
                listener?.onIsPlayingChanged(false)
            }
        }

        override fun stop() {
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

    private val fakeResolver = object : TrackStreamResolver {
        override suspend fun resolvePlayableStream(track: AudioTrack): StreamResolutionResult =
            StreamResolutionResult.Playable("https://stream.example/${track.neteaseId}.mp3", false)

        override fun invalidateCachedStream(track: AudioTrack) = Unit
    }

    private fun localTrack(id: Long) = AudioTrack(
        id = id,
        uri = "content://music/$id",
        title = "Local $id",
        artist = "Local Artist",
        durationMs = 180_000L,
        folderUri = "content://tree/study",
        folderName = "Study",
        source = TrackSource.LOCAL
    )

    private fun neteaseTrack(id: Long) = AudioTrack(
        id = id,
        uri = "netease://$id",
        title = "Cloud $id",
        artist = "Cloud Artist",
        durationMs = 200_000L,
        folderUri = "netease_playlist://100",
        folderName = "Focus",
        source = TrackSource.NETEASE,
        neteaseId = id
    )

    private fun withController(
        block: suspend (MusicPlayerController, QueueFakeEngine) -> Unit
    ) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val engine = QueueFakeEngine()
        val controller = MusicPlayerController(
            engine = engine,
            streamResolver = fakeResolver,
            controllerScope = scope,
            ioDispatcher = Dispatchers.Unconfined,
            mainThreadDispatch = { it() },
            ownsScope = false,
            positionPollIntervalMs = 5_000L
        )
        try {
            block(controller, engine)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun shuffleMode_playNextTracksPlayInExactEnqueuedOrderBeforeResumingShuffle() = withController { controller, engine ->
        val tracks = (1L..5L).map { neteaseTrack(it) }
        controller.setNeteaseTracks(tracks)
        controller.playTrack(tracks[0]) // playing Cloud 1

        // 切至随机模式: LIST_LOOP -> SINGLE_LOOP -> SHUFFLE
        controller.cycleRepeatMode()
        controller.cycleRepeatMode()
        assertEquals(PlaybackRepeatMode.SHUFFLE, controller.state.value.repeatMode)

        // 依次插播 Cloud 4、Cloud 2
        controller.enqueuePlayNext(tracks[3])
        controller.enqueuePlayNext(tracks[1])

        assertEquals(2, controller.state.value.priorityNextCount)
        assertEquals(
            listOf(1L, 4L, 2L, 3L, 5L),
            controller.state.value.activeQueue.map { it.neteaseId }
        )

        // 曲目自然结束 -> 必须先播 Cloud 4
        engine.emitEnded()
        assertEquals(4L, controller.state.value.currentTrack?.neteaseId)
        assertEquals(1, controller.state.value.priorityNextCount)

        // 手动下一首 -> 必须接着播 Cloud 2
        controller.skipToNext()
        assertEquals(2L, controller.state.value.currentTrack?.neteaseId)
        assertEquals(0, controller.state.value.priorityNextCount)

        // 插播队列已耗尽 -> 恢复正常随机切歌（不报错且切到其他曲目）
        controller.skipToNext()
        assertTrue(controller.state.value.currentTrack?.neteaseId != 2L)
        assertEquals(0, controller.state.value.priorityNextCount)
    }

    @Test
    fun localShuffleMode_playNextEnforcesExactOrderAndRestoresShuffle() = withController { controller, engine ->
        val tracks = (1L..4L).map { localTrack(it) }
        controller.syncLocalPlaylist(tracks, emptyList(), false)
        controller.playTrack(tracks[0])

        controller.cycleRepeatMode()
        controller.cycleRepeatMode()
        assertEquals(PlaybackRepeatMode.SHUFFLE, controller.state.value.repeatMode)

        // 插播 Local 4，再插播 Local 3
        controller.enqueuePlayNext(tracks[3])
        controller.enqueuePlayNext(tracks[2])
        assertEquals(2, controller.state.value.priorityNextCount)
        // 插播窗口非空时底层引擎暂时关闭 shuffle 以免自然切换乱序
        assertFalse(engine.shuffleModeEnabled)

        controller.skipToNext()
        assertEquals(4L, controller.state.value.currentTrack?.id)
        assertEquals(1, controller.state.value.priorityNextCount)

        controller.skipToNext()
        assertEquals(3L, controller.state.value.currentTrack?.id)
        assertEquals(0, controller.state.value.priorityNextCount)
        // 插播耗尽后恢复引擎 shuffle
        assertTrue(engine.shuffleModeEnabled)
    }

    @Test
    fun queueJumpRemoveAndClear_neverDeleteLocalLibraryOrInterruptOtherTrack() = withController { controller, engine ->
        val tracks = (1L..3L).map { localTrack(it) }
        controller.syncLocalPlaylist(tracks, emptyList(), false)
        controller.playTrack(tracks[0])
        assertTrue(controller.state.value.isPlaying)

        // 点选跳转到第 3 首
        controller.playQueueItemAt(2)
        assertEquals(3L, controller.state.value.currentTrack?.id)
        assertEquals(2, controller.state.value.activeQueueIndex)

        // 仅从队列移除第 1 首（非当前播放曲目）：不得暂停当前播放，且不得删本地曲库
        val pausesBefore = engine.pauseCalls
        controller.removeFromQueueAt(0)
        assertEquals(pausesBefore, engine.pauseCalls)
        assertEquals(3L, controller.state.value.currentTrack?.id)
        assertEquals(1, controller.state.value.activeQueueIndex)
        assertEquals(2, controller.state.value.activeQueue.size)
        assertEquals(3, controller.state.value.localTrackCount)

        // 一键清空队列：停止播放、清空队列，但本地曲库仍完整保留 3 首
        controller.clearQueue()
        assertFalse(controller.state.value.isPlaying)
        assertNull(controller.state.value.currentTrack)
        assertEquals(0, controller.state.value.activeQueue.size)
        assertEquals(-1, controller.state.value.activeQueueIndex)
        assertEquals(3, controller.state.value.localTrackCount)
    }
}
