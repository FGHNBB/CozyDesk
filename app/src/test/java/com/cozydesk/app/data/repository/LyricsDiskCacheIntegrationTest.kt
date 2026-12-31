package com.cozydesk.app.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cozydesk.app.domain.contract.NeteaseDataSource
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseStreamInfo
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class LyricsDiskCacheIntegrationTest {

    private class FakeLyricsDataSource(
        private val onFetch: (Long) -> NeteaseResult<SongLyrics>
    ) : NeteaseDataSource {
        val fetchCount = AtomicInteger(0)

        override suspend fun createQrKey(): NeteaseResult<String> = NeteaseResult.Error("unused")
        override suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult> = NeteaseResult.Error("unused")
        override suspend fun getAccountInfo(): NeteaseResult<NeteaseAccountState> = NeteaseResult.Error("unused")
        override suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>> = NeteaseResult.Error("unused")
        override suspend fun getPlaylistTracks(playlistId: Long): NeteaseResult<List<AudioTrack>> = NeteaseResult.Error("unused")
        override suspend fun getPlaylistTracksInBatches(
            playlistId: Long,
            initialBatchSize: Int,
            remainingBatchSize: Int,
            onBatchLoaded: suspend (List<AudioTrack>, Int, Boolean) -> Unit
        ): NeteaseResult<List<AudioTrack>> = NeteaseResult.Error("unused")
        override suspend fun resolveSongUrl(songId: Long, quality: NeteaseQualityLevel): NeteaseResult<NeteaseStreamInfo> =
            NeteaseResult.Error("unused")

        override suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics> {
            fetchCount.incrementAndGet()
            return onFetch(songId)
        }
    }

    @Test
    fun neteaseRepository_persistsLyricsToDiskAndServesOfflineWithoutNetwork() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "cozydesk_repo_lrc_test_${System.nanoTime()}")
        try {
            val expected = SongLyrics(
                songId = 8808L,
                lines = listOf(LyricLine(2500L, "Starlight over desk", "书桌上的星光")),
                hasTranslation = true,
                isInstrumental = false
            )
            val diskCache = LyricsDiskCache(tempDir)
            val onlineSource = FakeLyricsDataSource { NeteaseResult.Success(expected) }
            val dataStore = PreferenceDataStoreFactory.create(
                scope = this,
                produceFile = { tempDir.resolve("prefs_a.preferences_pb") }
            )
            val prefs = UserPreferencesRepository(dataStore = dataStore)
            val onlineRepo = NeteaseRepository(
                dataSource = onlineSource,
                preferencesRepository = prefs,
                lyricsDiskCache = diskCache
            )

            // 首次联网拉取并写入磁盘缓存
            val first = onlineRepo.getSongLyrics(8808L)
            assertTrue(first is NeteaseResult.Success)
            assertEquals(expected, (first as NeteaseResult.Success).data)
            assertEquals(1, onlineSource.fetchCount.get())

            // 模拟断网重开应用（新仓库实例、空内存缓存、数据源必定报网络错）
            val offlineSource = FakeLyricsDataSource {
                NeteaseResult.Error("无网络连接", isNetworkError = true)
            }
            val offlineRepo = NeteaseRepository(
                dataSource = offlineSource,
                preferencesRepository = prefs,
                lyricsDiskCache = LyricsDiskCache(tempDir)
            )

            val cached = offlineRepo.getSongLyrics(8808L)
            assertTrue(cached is NeteaseResult.Success)
            assertEquals(expected, (cached as NeteaseResult.Success).data)
            assertEquals(0, offlineSource.fetchCount.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
