package com.cozydesk.app.core.audio

/**
 * 纯 Kotlin 播放器运行状态抽象（隔离 Media3 `Player.STATE_*` 常量）。
 */
enum class EnginePlaybackState {
    IDLE,
    BUFFERING,
    READY,
    ENDED
}

/**
 * 纯 Kotlin 循环模式抽象（隔离 Media3 `Player.REPEAT_MODE_*` 常量）。
 */
enum class EngineRepeatMode {
    OFF,
    ONE,
    ALL
}

/**
 * 播放器错误摘要（由适配器提取 HTTP 状态码与可恢复 IO 标识）。
 */
data class EngineError(
    val httpStatusCode: Int? = null,
    val isRecoverableIo: Boolean = false,
    val message: String? = null
)

/**
 * 播放器队列条目领域描述（隔离 Media3 `MediaItem` / `MediaMetadata` / `android.net.Uri`）。
 */
data class EngineQueueItem(
    val mediaId: String,
    val resolvedUri: String,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val artworkUri: String? = null
)

/**
 * 播放器状态回调监听器（由 [MusicPlayerController] 实现）。
 */
interface PlaybackEngineListener {
    fun onConnected()
    fun onIsPlayingChanged(isPlaying: Boolean)
    fun onPlaybackStateChanged(playbackState: EnginePlaybackState)
    fun onMediaItemTransition(mediaId: String?)
    fun onRepeatModeChanged(repeatMode: EngineRepeatMode)
    fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean)
    fun onPlayerError(error: EngineError)
}

/**
 * 播放引擎窄接口接缝（零 Android / Media3 依赖）。
 * - 生产实现：[Media3PlaybackEngineAdapter]
 * - JVM 单测替身：`FakePlaybackEngineAdapter`
 */
interface PlaybackEngineAdapter {
    val isConnected: Boolean
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val playbackState: EnginePlaybackState
    val mediaItemCount: Int
    val currentMediaItemId: String?
    val currentMediaItemIndex: Int
    val currentPositionMs: Long
    val durationMs: Long
    val repeatMode: EngineRepeatMode
    val shuffleModeEnabled: Boolean
    val hasNextMediaItem: Boolean
    val hasPreviousMediaItem: Boolean

    fun setListener(listener: PlaybackEngineListener?)
    fun connect()
    fun release()

    fun setMediaItems(items: List<EngineQueueItem>, startIndex: Int, startPositionMs: Long)
    fun setSingleMediaItem(item: EngineQueueItem, startPositionMs: Long)
    fun addMediaItems(index: Int, items: List<EngineQueueItem>)
    fun removeMediaItems(fromIndex: Int, toIndex: Int)
    fun clearMediaItems()
    fun mediaIdAt(index: Int): String?

    fun prepare()
    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun seekToDefaultPosition(mediaItemIndex: Int)
    fun seekToNext()
    fun seekToPrevious()
    fun setRepeatMode(mode: EngineRepeatMode)
    fun setShuffleModeEnabled(enabled: Boolean)
    fun setVolume(volume: Float)
}
