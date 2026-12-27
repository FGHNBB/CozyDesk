package com.cozydesk.app.domain.contract

import com.cozydesk.app.domain.model.AudioTrack

/**
 * 曲目可播放音频流解析结果。
 */
sealed interface StreamResolutionResult {
    data class Playable(val uri: String, val isVipPreview: Boolean = false) : StreamResolutionResult
    data class Skip(val reason: String, val isVipOrNoCopyright: Boolean = true) : StreamResolutionResult
}

/**
 * 曲目播放流解析契约（供 Media3 播放引擎在切歌/重连时解析真实可播 URI）。
 */
interface TrackStreamResolver {
    suspend fun resolvePlayableStream(track: AudioTrack): StreamResolutionResult
    fun invalidateCachedStream(track: AudioTrack) {}
}
