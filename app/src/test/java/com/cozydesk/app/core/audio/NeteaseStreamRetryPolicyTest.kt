package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.contract.StreamResolutionResult
import com.cozydesk.app.domain.contract.TrackStreamResolver
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseStreamRetryPolicyTest {

    @Test
    fun first403Error_consumesSingleSilentRetry_secondFailureFallsBackToSkipGuard() = runBlocking {
        val retryPolicy = NeteaseStreamRetryPolicy(maxRetriesPerTrack = 1)
        val skipGuard = PlaybackSkipGuard(hardMaxSkips = 10)
        val invalidatedIds = mutableListOf<Long>()
        var resolveCount = 0

        val fakeResolver = object : TrackStreamResolver {
            override suspend fun resolvePlayableStream(track: AudioTrack): StreamResolutionResult {
                resolveCount++
                return StreamResolutionResult.Playable(
                    uri = "https://m8.music.126.net/fresh_$resolveCount.mp3",
                    isVipPreview = false
                )
            }

            override fun invalidateCachedStream(track: AudioTrack) {
                track.neteaseId?.let { invalidatedIds.add(it) }
            }
        }

        val track1 = neteaseTrack(1001L, "夜曲")
        val track2 = neteaseTrack(1002L, "晴天")
        val trackKey1 = "netease:${track1.neteaseId}"

        // 首次遇 403 -> 允许静默重解析单次重试同一首歌，不触发 skipGuard 计数
        assertTrue(NeteaseStreamRetryPolicy.isRecoverableHttpStatus(403))
        val shouldRetryFirst = retryPolicy.tryConsumeRetry(trackKey1, isRecoverableError = true)
        assertTrue(shouldRetryFirst)
        fakeResolver.invalidateCachedStream(track1)
        val retriedResult = fakeResolver.resolvePlayableStream(track1)
        assertTrue(retriedResult is StreamResolutionResult.Playable)
        assertEquals(listOf(1001L), invalidatedIds)
        assertEquals(0, skipGuard.consecutiveFailureCount)

        // 重试后的同一首歌再次遇 403 -> 拒绝再次重试，交由 skipGuard 跳过至下一首
        val shouldRetrySecond = retryPolicy.tryConsumeRetry(trackKey1, isRecoverableError = true)
        assertFalse(shouldRetrySecond)
        assertTrue(skipGuard.recordFailureAndCanContinue(trackKey1, playlistSize = 2))
        val nextIndex = skipGuard.nextIndex(0, playlistSize = 2, repeatMode = PlaybackRepeatMode.LIST_LOOP)
        assertEquals(1, nextIndex)
        assertEquals(track2.neteaseId, listOf(track1, track2)[nextIndex].neteaseId)
    }

    @Test
    fun resetAfterPlaybackReady_restoresRetryQuotaForFutureUrlExpiration() {
        val retryPolicy = NeteaseStreamRetryPolicy(maxRetriesPerTrack = 1)
        val trackKey = "netease:2002"

        assertTrue(retryPolicy.tryConsumeRetry(trackKey, isRecoverableError = true))
        assertTrue(retryPolicy.hasRetried(trackKey))
        assertFalse(retryPolicy.tryConsumeRetry(trackKey, isRecoverableError = true))

        // 播放成功后恢复配额
        retryPolicy.reset()
        assertFalse(retryPolicy.hasRetried(trackKey))
        assertTrue(retryPolicy.tryConsumeRetry(trackKey, isRecoverableError = true))
    }

    @Test
    fun nonRecoverableError_doesNotRetry() {
        val retryPolicy = NeteaseStreamRetryPolicy(maxRetriesPerTrack = 1)

        assertFalse(NeteaseStreamRetryPolicy.isRecoverableHttpStatus(200))
        assertFalse(NeteaseStreamRetryPolicy.isRecoverableHttpStatus(500))
        assertTrue(NeteaseStreamRetryPolicy.isRecoverableHttpStatus(403))
        assertTrue(NeteaseStreamRetryPolicy.isRecoverableHttpStatus(404))
        assertTrue(NeteaseStreamRetryPolicy.isRecoverableHttpStatus(410))
        assertFalse(retryPolicy.tryConsumeRetry("netease:3003", isRecoverableError = false))
    }

    private fun neteaseTrack(songId: Long, title: String) = AudioTrack(
        id = songId,
        uri = "netease://song/$songId",
        title = title,
        artist = "测试歌手",
        durationMs = 210_000L,
        folderUri = "netease_playlist:1",
        folderName = "专注歌单",
        source = TrackSource.NETEASE,
        neteaseId = songId
    )
}
