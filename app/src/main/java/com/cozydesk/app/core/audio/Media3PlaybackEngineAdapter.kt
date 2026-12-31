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
import com.google.common.util.concurrent.ListenableFuture
import java.io.File

/**
 * 生产环境 Media3 [MediaController] 适配器：
 * 封装 `SessionToken`、`ListenableFuture`、`Player.Listener`、`MediaItem` 映射、`C.TIME_UNSET`
 * 以及 HTTP 响应码解包逻辑，使 [MusicPlayerController] 与 Android/Media3 解耦。
 */
internal class Media3PlaybackEngineAdapter(
    context: Context
) : PlaybackEngineAdapter {

    private val appContext: Context = context.applicationContext
    private var listener: PlaybackEngineListener? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var isReleased: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            listener?.onIsPlayingChanged(isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            listener?.onPlaybackStateChanged(playbackState.toEnginePlaybackState())
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            listener?.onMediaItemTransition(mediaItem?.mediaId)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            listener?.onRepeatModeChanged(repeatMode.toEngineRepeatMode())
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            listener?.onShuffleModeEnabledChanged(shuffleModeEnabled)
        }

        override fun onPlayerError(error: PlaybackException) {
            listener?.onPlayerError(error.toEngineError())
        }
    }

    override val isConnected: Boolean
        get() = mediaController != null

    override val isPlaying: Boolean
        get() = mediaController?.isPlaying == true

    override val playWhenReady: Boolean
        get() = mediaController?.playWhenReady == true

    override val playbackState: EnginePlaybackState
        get() = mediaController?.playbackState?.toEnginePlaybackState() ?: EnginePlaybackState.IDLE

    override val mediaItemCount: Int
        get() = mediaController?.mediaItemCount ?: 0

    override val currentMediaItemId: String?
        get() = mediaController?.currentMediaItem?.mediaId

    override val currentMediaItemIndex: Int
        get() = mediaController?.currentMediaItemIndex ?: -1

    override val currentPositionMs: Long
        get() = mediaController?.currentPosition ?: 0L

    override val durationMs: Long
        get() {
            val raw = mediaController?.duration ?: C.TIME_UNSET
            return if (raw == C.TIME_UNSET || raw <= 0L) 0L else raw
        }

    override val repeatMode: EngineRepeatMode
        get() = mediaController?.repeatMode?.toEngineRepeatMode() ?: EngineRepeatMode.OFF

    override val shuffleModeEnabled: Boolean
        get() = mediaController?.shuffleModeEnabled == true

    override val hasNextMediaItem: Boolean
        get() = mediaController?.hasNextMediaItem() == true

    override val hasPreviousMediaItem: Boolean
        get() = mediaController?.hasPreviousMediaItem() == true

    override fun setListener(listener: PlaybackEngineListener?) {
        this.listener = listener
    }

    override fun connect() {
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
                mediaController = controller
                controller.addListener(playerListener)
                listener?.onConnected()
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    override fun release() {
        if (isReleased) return
        isReleased = true
        listener = null
        mediaController?.removeListener(playerListener)
        mediaController = null
        controllerFuture?.let { future ->
            MediaController.releaseFuture(future)
        }
        controllerFuture = null
    }

    override fun setMediaItems(items: List<EngineQueueItem>, startIndex: Int, startPositionMs: Long) {
        mediaController?.setMediaItems(items.map { it.toMediaItem() }, startIndex, startPositionMs)
    }

    override fun setSingleMediaItem(item: EngineQueueItem, startPositionMs: Long) {
        mediaController?.setMediaItem(item.toMediaItem(), startPositionMs)
    }

    override fun addMediaItems(index: Int, items: List<EngineQueueItem>) {
        mediaController?.addMediaItems(index, items.map { it.toMediaItem() })
    }

    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        mediaController?.removeMediaItems(fromIndex, toIndex)
    }

    override fun clearMediaItems() {
        mediaController?.clearMediaItems()
    }

    override fun mediaIdAt(index: Int): String? {
        val controller = mediaController ?: return null
        if (index !in 0 until controller.mediaItemCount) return null
        return runCatching { controller.getMediaItemAt(index).mediaId }.getOrNull()
    }

    override fun prepare() {
        mediaController?.prepare()
    }

    override fun play() {
        mediaController?.play()
    }

    override fun pause() {
        mediaController?.pause()
    }

    override fun stop() {
        mediaController?.stop()
    }

    override fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
    }

    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        mediaController?.seekToDefaultPosition(mediaItemIndex)
    }

    override fun seekToNext() {
        mediaController?.seekToNextMediaItem()
    }

    override fun seekToPrevious() {
        mediaController?.seekToPreviousMediaItem()
    }

    override fun setRepeatMode(mode: EngineRepeatMode) {
        mediaController?.repeatMode = mode.toMedia3RepeatMode()
    }

    override fun setShuffleModeEnabled(enabled: Boolean) {
        mediaController?.shuffleModeEnabled = enabled
    }

    override fun setVolume(volume: Float) {
        mediaController?.volume = volume
    }

    private fun Int.toEnginePlaybackState(): EnginePlaybackState = when (this) {
        Player.STATE_BUFFERING -> EnginePlaybackState.BUFFERING
        Player.STATE_READY -> EnginePlaybackState.READY
        Player.STATE_ENDED -> EnginePlaybackState.ENDED
        else -> EnginePlaybackState.IDLE
    }

    private fun Int.toEngineRepeatMode(): EngineRepeatMode = when (this) {
        Player.REPEAT_MODE_ONE -> EngineRepeatMode.ONE
        Player.REPEAT_MODE_ALL -> EngineRepeatMode.ALL
        else -> EngineRepeatMode.OFF
    }

    private fun EngineRepeatMode.toMedia3RepeatMode(): Int = when (this) {
        EngineRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        EngineRepeatMode.ONE -> Player.REPEAT_MODE_ONE
        EngineRepeatMode.ALL -> Player.REPEAT_MODE_ALL
    }

    private fun PlaybackException.toEngineError(): EngineError {
        var httpCode: Int? = null
        var cause: Throwable? = this.cause
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                httpCode = cause.responseCode
                break
            }
            cause = cause.cause
            depth++
        }
        val recoverableIo = when (errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
            else -> false
        }
        return EngineError(
            httpStatusCode = httpCode,
            isRecoverableIo = recoverableIo,
            message = message
        )
    }

    private fun EngineQueueItem.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(albumTitle)

        artworkUri?.takeIf { it.isNotBlank() }?.let { path ->
            val resolvedArtworkUri = if (
                path.startsWith("content://") ||
                path.startsWith("file://") ||
                path.startsWith("http://") ||
                path.startsWith("https://")
            ) {
                path.toUri()
            } else {
                Uri.fromFile(File(path))
            }
            metadataBuilder.setArtworkUri(resolvedArtworkUri)
        }

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(resolvedUri.toUri())
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}

/**
 * Android 主线程分发器（保证在主线程直调，非主线程 post 至 Main Looper）。
 */
internal fun createAndroidMainThreadDispatcher(): (() -> Unit) -> Unit {
    val mainHandler = Handler(Looper.getMainLooper())
    return { block ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
