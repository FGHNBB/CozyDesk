package com.cozydesk.app.domain.contract

import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseStreamInfo
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics

/**
 * 网易云音乐直连数据源契约（由 Phase 4 协议/网络层实现）。
 */
interface NeteaseDataSource {
    suspend fun createQrKey(): NeteaseResult<String>
    suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult>
    suspend fun getAccountInfo(): NeteaseResult<NeteaseAccountState>
    suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>>
    suspend fun getPlaylistTracks(playlistId: Long): NeteaseResult<List<AudioTrack>>
    suspend fun getPlaylistTracksInBatches(
        playlistId: Long,
        initialBatchSize: Int = INITIAL_PLAYLIST_BATCH_SIZE,
        remainingBatchSize: Int = REMAINING_PLAYLIST_BATCH_SIZE,
        onBatchLoaded: suspend (tracks: List<AudioTrack>, totalCount: Int, isComplete: Boolean) -> Unit
    ): NeteaseResult<List<AudioTrack>> {
        val result = getPlaylistTracks(playlistId)
        if (result is NeteaseResult.Success) {
            onBatchLoaded(result.data, result.data.size, true)
        }
        return result
    }
    suspend fun resolveSongUrl(songId: Long, level: NeteaseQualityLevel): NeteaseResult<NeteaseStreamInfo>
    suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics>

    companion object {
        const val INITIAL_PLAYLIST_BATCH_SIZE: Int = 100
        const val REMAINING_PLAYLIST_BATCH_SIZE: Int = 200
    }
}
