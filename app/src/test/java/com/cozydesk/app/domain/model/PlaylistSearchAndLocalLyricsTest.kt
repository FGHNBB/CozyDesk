package com.cozydesk.app.domain.model

import com.cozydesk.app.ui.workspace.coordinator.NeteasePlaybackPort
import com.cozydesk.app.ui.workspace.coordinator.NeteasePreferencesPort
import com.cozydesk.app.ui.workspace.coordinator.NeteaseSessionCoordinator
import com.cozydesk.app.ui.workspace.coordinator.NeteaseSessionPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PlaylistSearchAndLocalLyricsTest {

    private fun track(id: Long, title: String, artist: String, source: TrackSource = TrackSource.LOCAL) =
        AudioTrack(
            id = id,
            uri = if (source == TrackSource.LOCAL) "content://music/$id" else "netease://$id",
            title = title,
            artist = artist,
            durationMs = 180_000L,
            folderUri = "folder://study",
            folderName = "Study",
            source = source,
            neteaseId = if (source == TrackSource.NETEASE) id else null
        )

    @Test
    fun filterTracks_matchesTitleAndArtistCaseInsensitively() {
        val tracks = listOf(
            track(1L, "晴天", "周杰伦"),
            track(2L, "River Flows In You", "Yiruma"),
            track(3L, "夜的第七章", "Jay Chou")
        )

        assertEquals(tracks, PlaylistSearchFilter.filterTracks(tracks, "   "))
        assertEquals(listOf(tracks[0]), PlaylistSearchFilter.filterTracks(tracks, "晴天"))
        assertEquals(listOf(tracks[1]), PlaylistSearchFilter.filterTracks(tracks, "yiruma"))
        assertEquals(listOf(tracks[2]), PlaylistSearchFilter.filterTracks(tracks, "JAY"))
        assertTrue(PlaylistSearchFilter.filterTracks(tracks, "不存在的歌").isEmpty())
    }

    @Test
    fun autoCompleteProgressAndTriggerStates_behaveAccurately() {
        // 加载中且未补全 -> 显示进度条
        assertTrue(
            PlaylistSearchFilter.shouldShowAutoCompleteProgress(
                query = "晴天",
                loadedCount = 300,
                totalCount = 1080,
                isLoadingMore = true
            )
        )
        // 空搜索词 -> 不显示搜索下方的补全条
        assertFalse(
            PlaylistSearchFilter.shouldShowAutoCompleteProgress(
                query = " ",
                loadedCount = 300,
                totalCount = 1080,
                isLoadingMore = true
            )
        )
        // 补全完成后自动消失
        assertFalse(
            PlaylistSearchFilter.shouldShowAutoCompleteProgress(
                query = "晴天",
                loadedCount = 1080,
                totalCount = 1080,
                isLoadingMore = false
            )
        )
        // 未加载完且当前不在加载 -> 需要自动触发补全
        assertTrue(
            PlaylistSearchFilter.needsAutoCompleteTrigger(
                query = "晴天",
                loadedCount = 300,
                totalCount = 1080,
                isLoadingInitial = false,
                isLoadingMore = false
            )
        )
        // 已加载完 -> 不再触发
        assertFalse(
            PlaylistSearchFilter.needsAutoCompleteTrigger(
                query = "晴天",
                loadedCount = 1080,
                totalCount = 1080,
                isLoadingInitial = false,
                isLoadingMore = false
            )
        )
    }

    @Test
    fun coordinator_autoCompletesLargePlaylistOnSearch_andLoadsLocalLyrics() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val currentTrackFlow = MutableStateFlow<AudioTrack?>(null)
        val batchCallCount = AtomicInteger(0)

        val firstBatch = (1L..3L).map { track(it, "Song $it", "Artist $it", TrackSource.NETEASE) }
        val fullBatch = (1L..6L).map { track(it, "Song $it", "Artist $it", TrackSource.NETEASE) }

        val sessionPort = object : NeteaseSessionPort {
            override suspend fun createQrKey() = NeteaseResult.Error("unused")
            override fun buildQrContentUrl(unikey: String) = ""
            override suspend fun pollQrStatus(unikey: String) = NeteaseResult.Error("unused")
            override suspend fun refreshAccountInfo() = NeteaseResult.Success(NeteaseAccountState())
            override suspend fun applyManualCookie(rawCookie: String) = NeteaseResult.Error("unused")
            override suspend fun applyPublicUid(uid: Long) {}
            override suspend fun logout() {}
            override suspend fun getUserPlaylists(uid: Long) = NeteaseResult.Success(
                listOf(NeteasePlaylist(id = 99L, name = "大歌单", trackCount = 6))
            )
            override suspend fun getPlaylistTracksInBatches(
                playlistId: Long,
                onBatchLoaded: suspend (List<AudioTrack>, Int, Boolean) -> Unit
            ): NeteaseResult<List<AudioTrack>> {
                val call = batchCallCount.incrementAndGet()
                return if (call == 1) {
                    // 首次加载只完成第一批后中断
                    onBatchLoaded(firstBatch, 6, false)
                    NeteaseResult.Error("网络波动", isNetworkError = true)
                } else {
                    // 搜歌触发自动补全 -> 补齐剩余批次
                    onBatchLoaded(firstBatch, 6, false)
                    onBatchLoaded(fullBatch, 6, true)
                    NeteaseResult.Success(fullBatch)
                }
            }
            override suspend fun getSongLyrics(songId: Long) = NeteaseResult.Error("unused")
            override fun clearStreamCache() {}
        }

        val playbackPort = object : NeteasePlaybackPort {
            override val currentTrackFlow: Flow<AudioTrack?> = currentTrackFlow
            override fun setNeteaseTracks(tracks: List<AudioTrack>) {}
            override fun playTrack(track: AudioTrack) {}
        }
        val prefsPort = object : NeteasePreferencesPort {
            override val preferencesFlow: Flow<UserPreferences> = MutableStateFlow(UserPreferences())
            override suspend fun setNeteaseQualityLevel(level: NeteaseQualityLevel) {}
            override suspend fun setSkipVipPreview(skip: Boolean) {}
            override suspend fun setLyricStyle(config: LyricStyleConfig) {}
        }

        val localWithLrc = track(501L, "本地有歌词", "歌手A", TrackSource.LOCAL)
        val localWithoutLrc = track(502L, "本地无歌词", "歌手B", TrackSource.LOCAL)
        val expectedLocalLyrics = SongLyrics(
            songId = 501L,
            lines = listOf(LyricLine(1000L, "本地同步歌词第一句")),
            hasTranslation = false,
            isInstrumental = false
        )

        val coordinator = NeteaseSessionCoordinator(
            scope = scope,
            sessionPort = sessionPort,
            playbackPort = playbackPort,
            preferencesPort = prefsPort,
            onNotice = {},
            localLyricsLoader = { t ->
                if (t.id == 501L) expectedLocalLyrics else null
            }
        )

        try {
            coordinator.start()

            // 1. 选大歌单首次只加载 3/6 首
            coordinator.selectPlaylist(99L)
            assertEquals(3, coordinator.neteaseState.value.tracks.size)
            assertEquals(6, coordinator.neteaseState.value.totalPlaylistTrackCount)
            assertFalse(coordinator.neteaseState.value.isLoadingMoreTracks)

            // 2. 用户在搜索框输入后自动触发补全 -> 补齐至 6/6 首
            coordinator.ensureFullPlaylistLoadedForSearch()
            assertEquals(6, coordinator.neteaseState.value.tracks.size)
            assertFalse(coordinator.neteaseState.value.isLoadingMoreTracks)
            assertEquals(2, batchCallCount.get())

            // 3. 播放有同名 .lrc 的本地曲目 -> 加载同步歌词
            currentTrackFlow.value = localWithLrc
            assertEquals(expectedLocalLyrics, coordinator.lyricsState.value.lyrics)
            assertNull(coordinator.lyricsState.value.errorMessage)

            // 4. 切到无 .lrc 的本地曲目 -> 保持干净无报错
            currentTrackFlow.value = localWithoutLrc
            assertNull(coordinator.lyricsState.value.lyrics)
            assertNull(coordinator.lyricsState.value.errorMessage)
            assertFalse(coordinator.lyricsState.value.isLoading)
        } finally {
            coordinator.clear()
            scope.cancel()
        }
    }
}
