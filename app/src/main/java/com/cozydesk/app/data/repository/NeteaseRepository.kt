package com.cozydesk.app.data.repository

import com.cozydesk.app.data.remote.netease.NeteaseResponseParser
import com.cozydesk.app.domain.contract.NeteaseDataSource
import com.cozydesk.app.domain.contract.StreamResolutionResult
import com.cozydesk.app.domain.contract.TrackStreamResolver
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseStreamInfo
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 网易云音乐仓库：封装直连数据源、账号/Cookie 持久化、10 分钟音频直链 TTL 缓存、歌词内存与离线磁盘缓存。
 * 同时实现 [TrackStreamResolver] 供 Media3 播放引擎按需解析网易云可播直链。
 */
class NeteaseRepository(
    private val dataSource: NeteaseDataSource,
    private val preferencesRepository: UserPreferencesRepository,
    private val lyricsDiskCache: LyricsCacheStore? = null
) : TrackStreamResolver {

    private data class CachedStream(
        val streamInfo: NeteaseStreamInfo,
        val quality: NeteaseQualityLevel,
        val cachedAtMs: Long
    )

    private val streamCache = ConcurrentHashMap<Long, CachedStream>()
    private val lyricsCache = ConcurrentHashMap<Long, SongLyrics>()

    override suspend fun resolvePlayableStream(track: AudioTrack): StreamResolutionResult {
        if (track.source == TrackSource.LOCAL) {
            return StreamResolutionResult.Playable(uri = track.uri, isVipPreview = false)
        }

        val songId = track.neteaseId ?: track.id.takeIf { it > 0L }
            ?: return StreamResolutionResult.Skip(
                reason = "无效的网易云曲目 ID",
                isVipOrNoCopyright = false
            )

        val prefs = preferencesRepository.preferencesFlow.first()
        val quality = prefs.parsedNeteaseQuality
        val skipVipPreview = prefs.skipVipPreview
        val now = System.currentTimeMillis()

        val cached = streamCache[songId]
        if (cached != null &&
            cached.quality == quality &&
            (now - cached.cachedAtMs) < STREAM_CACHE_TTL_MS &&
            !cached.streamInfo.url.isNullOrBlank()
        ) {
            return evaluateStreamInfo(cached.streamInfo, skipVipPreview)
        }

        return when (val result = dataSource.resolveSongUrl(songId, quality)) {
            is NeteaseResult.Error -> StreamResolutionResult.Skip(
                reason = result.message,
                isVipOrNoCopyright = !result.isNetworkError
            )
            is NeteaseResult.Success -> {
                val info = result.data
                val url = info.url?.takeIf { it.isNotBlank() }
                if (url == null) {
                    streamCache.remove(songId)
                    StreamResolutionResult.Skip(
                        reason = "暂无可用音源（无版权或需要 VIP）",
                        isVipOrNoCopyright = true
                    )
                } else {
                    streamCache[songId] = CachedStream(
                        streamInfo = info,
                        quality = quality,
                        cachedAtMs = System.currentTimeMillis()
                    )
                    evaluateStreamInfo(info, skipVipPreview)
                }
            }
        }
    }

    override fun invalidateCachedStream(track: AudioTrack) {
        val songId = track.neteaseId ?: track.id.takeIf { it > 0L } ?: return
        streamCache.remove(songId)
    }

    fun buildQrContentUrl(unikey: String): String =
        "https://music.163.com/login?codekey=$unikey"

    suspend fun createQrKey(): NeteaseResult<String> = dataSource.createQrKey()

    suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult> {
        val result = dataSource.pollQrStatus(unikey)
        if (result is NeteaseResult.Success && result.data.code == QR_CODE_AUTHORIZED) {
            if (result.data.cookies.isNotEmpty()) {
                preferencesRepository.mergeNeteaseCookies(result.data.cookies)
                clearStreamCache()
            }
            refreshAccountInfo()
        }
        return result
    }

    suspend fun refreshAccountInfo(): NeteaseResult<NeteaseAccountState> {
        val result = dataSource.getAccountInfo()
        if (result is NeteaseResult.Success) {
            val account = result.data
            if (account.isLoggedIn && account.uid != null) {
                preferencesRepository.saveNeteaseAccount(
                    uid = account.uid,
                    nickname = account.nickname,
                    avatarUrl = account.avatarUrl
                )
            }
        }
        return result
    }

    suspend fun applyManualCookie(rawCookie: String): NeteaseResult<NeteaseAccountState> {
        val trimmed = rawCookie.trim()
        val parsed = NeteaseResponseParser.parseCookieString(trimmed).ifEmpty {
            if (trimmed.isNotBlank() && !trimmed.contains('=')) {
                mapOf("MUSIC_U" to trimmed)
            } else {
                emptyMap()
            }
        }
        if (parsed.isEmpty()) {
            return NeteaseResult.Error("Cookie 格式无效，请粘贴包含 MUSIC_U 的 Cookie")
        }

        preferencesRepository.saveNeteaseCookies(parsed)
        clearStreamCache()

        return when (val accountResult = refreshAccountInfo()) {
            is NeteaseResult.Error -> accountResult
            is NeteaseResult.Success -> {
                if (!accountResult.data.isLoggedIn) {
                    preferencesRepository.clearNeteaseAuth()
                    NeteaseResult.Error("Cookie 无效或已过期，请检查后重试")
                } else {
                    accountResult
                }
            }
        }
    }

    suspend fun applyPublicUid(uid: Long) {
        clearStreamCache()
        preferencesRepository.setNeteasePublicUid(uid)
    }

    suspend fun logout() {
        clearStreamCache()
        preferencesRepository.clearNeteaseAuth()
    }

    suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>> =
        dataSource.getUserPlaylists(uid)

    suspend fun getPlaylistTracks(playlistId: Long): NeteaseResult<List<AudioTrack>> =
        dataSource.getPlaylistTracks(playlistId)

    suspend fun getPlaylistTracksInBatches(
        playlistId: Long,
        initialBatchSize: Int = NeteaseDataSource.INITIAL_PLAYLIST_BATCH_SIZE,
        remainingBatchSize: Int = NeteaseDataSource.REMAINING_PLAYLIST_BATCH_SIZE,
        onBatchLoaded: suspend (tracks: List<AudioTrack>, totalCount: Int, isComplete: Boolean) -> Unit
    ): NeteaseResult<List<AudioTrack>> =
        dataSource.getPlaylistTracksInBatches(
            playlistId = playlistId,
            initialBatchSize = initialBatchSize,
            remainingBatchSize = remainingBatchSize,
            onBatchLoaded = onBatchLoaded
        )

    suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics> {
        if (songId <= 0L) {
            return NeteaseResult.Error("无效的网易云曲目 ID")
        }
        lyricsCache[songId]?.let { cached ->
            return NeteaseResult.Success(cached)
        }
        if (lyricsDiskCache != null) {
            val diskCached = withContext(Dispatchers.IO) {
                lyricsDiskCache.get(songId)
            }
            if (diskCached != null) {
                lyricsCache[songId] = diskCached
                return NeteaseResult.Success(diskCached)
            }
        }
        return when (val result = dataSource.getSongLyrics(songId)) {
            is NeteaseResult.Error -> result
            is NeteaseResult.Success -> {
                lyricsCache[songId] = result.data
                if (lyricsDiskCache != null) {
                    withContext(Dispatchers.IO) {
                        lyricsDiskCache.put(result.data)
                    }
                }
                result
            }
        }
    }

    fun clearStreamCache() {
        streamCache.clear()
    }

    private fun evaluateStreamInfo(
        info: NeteaseStreamInfo,
        skipVipPreview: Boolean
    ): StreamResolutionResult {
        val url = info.url?.takeIf { it.isNotBlank() }
            ?: return StreamResolutionResult.Skip(
                reason = "暂无可用音源（无版权或需要 VIP）",
                isVipOrNoCopyright = true
            )
        if (info.isFreeTrial && skipVipPreview) {
            return StreamResolutionResult.Skip(
                reason = "VIP 试听曲目",
                isVipOrNoCopyright = true
            )
        }
        return StreamResolutionResult.Playable(
            uri = url,
            isVipPreview = info.isFreeTrial
        )
    }

    companion object {
        private const val STREAM_CACHE_TTL_MS: Long = 10L * 60L * 1000L
        private const val QR_CODE_AUTHORIZED: Int = 803
    }
}
