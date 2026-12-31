package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.QrLoginState
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class NeteaseSessionCoordinatorTest {

    private class FakeNeteaseSessionPort : NeteaseSessionPort {
        var createQrKeyHandler: suspend () -> NeteaseResult<String> = { NeteaseResult.Success("key-1") }
        var pollQrHandler: suspend (String) -> NeteaseResult<QrPollResult> = {
            NeteaseResult.Success(QrPollResult(code = 801))
        }
        var refreshAccountHandler: suspend () -> NeteaseResult<NeteaseAccountState> = {
            NeteaseResult.Success(NeteaseAccountState(isLoggedIn = true, uid = 42L, nickname = "Tester"))
        }
        var applyManualCookieHandler: suspend (String) -> NeteaseResult<NeteaseAccountState> = {
            NeteaseResult.Success(NeteaseAccountState(isLoggedIn = true, uid = 88L, nickname = "CookieUser"))
        }
        var getUserPlaylistsHandler: suspend (Long) -> NeteaseResult<List<NeteasePlaylist>> = {
            NeteaseResult.Success(emptyList())
        }
        var getPlaylistTracksHandler: suspend (
            playlistId: Long,
            onBatchLoaded: suspend (List<AudioTrack>, Int, Boolean) -> Unit
        ) -> NeteaseResult<List<AudioTrack>> = { _, _ -> NeteaseResult.Success(emptyList()) }
        var getSongLyricsHandler: suspend (Long) -> NeteaseResult<SongLyrics> = { songId ->
            NeteaseResult.Success(SongLyrics(songId = songId, lines = listOf(LyricLine(0L, "Hello"))))
        }

        val appliedPublicUids = CopyOnWriteArrayList<Long>()
        val logoutCount = AtomicInteger(0)
        val clearStreamCacheCount = AtomicInteger(0)
        val lyricsRequestedIds = CopyOnWriteArrayList<Long>()

        override suspend fun createQrKey(): NeteaseResult<String> = createQrKeyHandler()

        override fun buildQrContentUrl(unikey: String): String = "https://music.example/qr/$unikey"

        override suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult> = pollQrHandler(unikey)

        override suspend fun refreshAccountInfo(): NeteaseResult<NeteaseAccountState> = refreshAccountHandler()

        override suspend fun applyManualCookie(rawCookie: String): NeteaseResult<NeteaseAccountState> =
            applyManualCookieHandler(rawCookie)

        override suspend fun applyPublicUid(uid: Long) {
            appliedPublicUids += uid
        }

        override suspend fun logout() {
            logoutCount.incrementAndGet()
        }

        override suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>> =
            getUserPlaylistsHandler(uid)

        override suspend fun getPlaylistTracksInBatches(
            playlistId: Long,
            onBatchLoaded: suspend (tracks: List<AudioTrack>, totalCount: Int, isComplete: Boolean) -> Unit
        ): NeteaseResult<List<AudioTrack>> = getPlaylistTracksHandler(playlistId, onBatchLoaded)

        override suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics> {
            lyricsRequestedIds += songId
            return getSongLyricsHandler(songId)
        }

        override fun clearStreamCache() {
            clearStreamCacheCount.incrementAndGet()
        }
    }

    private class FakeNeteasePlaybackPort : NeteasePlaybackPort {
        override val currentTrackFlow = MutableStateFlow<AudioTrack?>(null)
        val setTracksHistory = CopyOnWriteArrayList<List<AudioTrack>>()
        val playedTracks = CopyOnWriteArrayList<AudioTrack>()

        override fun setNeteaseTracks(tracks: List<AudioTrack>) {
            setTracksHistory += tracks
        }

        override fun playTrack(track: AudioTrack) {
            playedTracks += track
            currentTrackFlow.value = track
        }
    }

    private class FakeNeteasePreferencesPort(
        initial: UserPreferences = UserPreferences()
    ) : NeteasePreferencesPort {
        val prefs = MutableStateFlow(initial)
        override val preferencesFlow: Flow<UserPreferences> = prefs
        val qualityWrites = CopyOnWriteArrayList<NeteaseQualityLevel>()
        val skipVipWrites = CopyOnWriteArrayList<Boolean>()
        val lyricStyleWrites = CopyOnWriteArrayList<LyricStyleConfig>()

        override suspend fun setNeteaseQualityLevel(level: NeteaseQualityLevel) {
            qualityWrites += level
            prefs.value = prefs.value.copy(neteaseQualityLevel = level.apiValue)
        }

        override suspend fun setSkipVipPreview(skip: Boolean) {
            skipVipWrites += skip
            prefs.value = prefs.value.copy(skipVipPreview = skip)
        }

        override suspend fun setLyricStyle(config: LyricStyleConfig) {
            lyricStyleWrites += config
            prefs.value = prefs.value.copy(lyricStyle = config)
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

    private fun neteaseTrack(id: Long, playlistId: Long = 1L) = AudioTrack(
        id = id,
        uri = "netease://song/$id",
        title = "Song $id",
        artist = "Artist",
        durationMs = 180_000L,
        folderUri = "netease_playlist:$playlistId",
        folderName = "Playlist $playlistId",
        source = TrackSource.NETEASE,
        neteaseId = id
    )

    private fun localTrack(id: Long = 900L) = AudioTrack(
        id = id,
        uri = "content://music/$id",
        title = "Local $id",
        artist = "Local",
        durationMs = 120_000L,
        folderUri = "content://tree/local",
        folderName = "Local",
        source = TrackSource.LOCAL
    )

    private fun withCoordinator(
        initialPrefs: UserPreferences = UserPreferences(),
        block: suspend (
            coordinator: NeteaseSessionCoordinator,
            session: FakeNeteaseSessionPort,
            playback: FakeNeteasePlaybackPort,
            prefs: FakeNeteasePreferencesPort,
            notices: CopyOnWriteArrayList<String>
        ) -> Unit
    ) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val session = FakeNeteaseSessionPort()
        val playback = FakeNeteasePlaybackPort()
        val prefs = FakeNeteasePreferencesPort(initialPrefs)
        val notices = CopyOnWriteArrayList<String>()
        val coordinator = NeteaseSessionCoordinator(
            scope = scope,
            sessionPort = session,
            playbackPort = playback,
            preferencesPort = prefs,
            onNotice = { notices += it },
            qrPollIntervalMs = 10L,
            qrSuccessDismissDelayMs = 20L
        )
        try {
            block(coordinator, session, playback, prefs, notices)
        } finally {
            coordinator.clear()
            scope.cancel()
        }
    }

    @Test
    fun start_restoresCookieSessionAndLoadsPlaylists() = withCoordinator(
        initialPrefs = UserPreferences(
            neteaseCookies = mapOf("MUSIC_U" to "fake-test-token"),
            neteaseUid = 42L,
            neteaseNickname = "OldNick"
        )
    ) { coordinator, session, _, _, _ ->
        val playlists = listOf(NeteasePlaylist(id = 10L, name = "Focus Mix"))
        val tracks = listOf(neteaseTrack(1L, playlistId = 10L))
        session.getUserPlaylistsHandler = { NeteaseResult.Success(playlists) }
        session.getPlaylistTracksHandler = { _, onBatch ->
            onBatch(tracks, 1, true)
            NeteaseResult.Success(tracks)
        }

        coordinator.start()

        awaitUntil { coordinator.neteaseState.value.tracks == tracks }
        assertEquals("Tester", coordinator.neteaseState.value.account.nickname)
        assertEquals(10L, coordinator.neteaseState.value.selectedPlaylistId)
    }

    @Test
    fun start_expiredCookie_clearsAccountWithChineseError() = withCoordinator(
        initialPrefs = UserPreferences(
            neteaseCookies = mapOf("MUSIC_U" to "expired-token"),
            neteaseUid = 42L
        )
    ) { coordinator, session, _, _, _ ->
        session.refreshAccountHandler = { NeteaseResult.Success(NeteaseAccountState(isLoggedIn = false)) }
        coordinator.start()

        awaitUntil { coordinator.neteaseState.value.errorMessage != null }
        assertFalse(coordinator.neteaseState.value.account.isLoggedIn)
        assertEquals("网易云登录态已过期，请重新扫码登录", coordinator.neteaseState.value.errorMessage)
    }

    @Test
    fun qrLogin_801_802_803_loadsPlaylistsAndAutoDismisses() = withCoordinator { coordinator, session, _, _, notices ->
        val step = AtomicInteger(0)
        val observedStates = CopyOnWriteArrayList<QrLoginState>()
        session.pollQrHandler = {
            when (step.getAndIncrement()) {
                0 -> {
                    observedStates += coordinator.neteaseState.value.qrLoginState
                    NeteaseResult.Success(QrPollResult(code = 801))
                }
                1 -> NeteaseResult.Success(QrPollResult(code = 802, nickname = "Alice", avatarUrl = "https://img/a"))
                else -> NeteaseResult.Success(QrPollResult(code = 803))
            }
        }
        session.getUserPlaylistsHandler = {
            NeteaseResult.Success(listOf(NeteasePlaylist(id = 77L, name = "Study")))
        }
        session.getPlaylistTracksHandler = { _, onBatch ->
            val list = listOf(neteaseTrack(101L, 77L))
            onBatch(list, 1, true)
            NeteaseResult.Success(list)
        }

        coordinator.openQrLogin()

        awaitUntil { !coordinator.neteaseState.value.isQrDialogOpen && coordinator.neteaseState.value.selectedPlaylistId == 77L }
        assertTrue(observedStates.single() is QrLoginState.Ready)
        assertEquals(QrLoginState.Idle, coordinator.neteaseState.value.qrLoginState)
        assertTrue(coordinator.neteaseState.value.account.isLoggedIn)
        assertEquals(42L, coordinator.neteaseState.value.account.uid)
        assertTrue(notices.contains("网易云登录成功"))
        assertEquals(77L, coordinator.neteaseState.value.selectedPlaylistId)
    }

    @Test
    fun qrLogin_800Expired_stopsLoopAndSetsExpiredState() = withCoordinator { coordinator, session, _, _, _ ->
        val pollCount = AtomicInteger(0)
        session.pollQrHandler = {
            pollCount.incrementAndGet()
            NeteaseResult.Success(QrPollResult(code = 800, message = ""))
        }

        coordinator.openQrLogin()

        awaitUntil { coordinator.neteaseState.value.qrLoginState is QrLoginState.Expired }
        delay(60L)
        assertEquals(1, pollCount.get())
        assertEquals(
            "二维码已过期，请点击刷新",
            (coordinator.neteaseState.value.qrLoginState as QrLoginState.Expired).message
        )
    }

    @Test
    fun qrLogin_dismiss_cancelsPollingAndResetsDialogState() = withCoordinator { coordinator, session, _, _, _ ->
        val pollCount = AtomicInteger(0)
        session.pollQrHandler = {
            pollCount.incrementAndGet()
            NeteaseResult.Success(QrPollResult(code = 801))
        }

        coordinator.openQrLogin()
        awaitUntil { pollCount.get() >= 1 }
        coordinator.dismissQrLogin()
        val countAtDismiss = pollCount.get()
        delay(60L)

        assertFalse(coordinator.neteaseState.value.isQrDialogOpen)
        assertEquals(QrLoginState.Idle, coordinator.neteaseState.value.qrLoginState)
        assertEquals(countAtDismiss, pollCount.get())
    }

    @Test
    fun selectPlaylist_batchedLoading_preservesFirstBatchOnSubsequentError() = withCoordinator { coordinator, session, playback, _, notices ->
        val firstBatch = listOf(neteaseTrack(1L, 5L), neteaseTrack(2L, 5L))
        session.getPlaylistTracksHandler = { _, onBatch ->
            onBatch(firstBatch, 10, false)
            NeteaseResult.Error("网络超时")
        }

        coordinator.selectPlaylist(5L)

        awaitUntil { notices.isNotEmpty() }
        val state = coordinator.neteaseState.value
        assertEquals(firstBatch, state.tracks)
        assertFalse(state.isLoadingTracks)
        assertFalse(state.isLoadingMoreTracks)
        assertEquals(10, state.totalPlaylistTrackCount)
        assertEquals("已加载前 2 首，剩余曲目加载失败：网络超时", notices.single())
        assertEquals(firstBatch, playback.setTracksHistory.last())
    }

    @Test
    fun selectPlaylist_firstBatchError_setsErrorAndClearsTotalCount() = withCoordinator { coordinator, session, _, _, notices ->
        session.getPlaylistTracksHandler = { _, _ ->
            NeteaseResult.Error("歌单受风控限制", isRiskControl = true)
        }

        coordinator.selectPlaylist(9L)

        awaitUntil { notices.isNotEmpty() }
        val state = coordinator.neteaseState.value
        assertTrue(state.tracks.isEmpty())
        assertFalse(state.isLoadingTracks)
        assertFalse(state.isLoadingMoreTracks)
        assertEquals(0, state.totalPlaylistTrackCount)
        assertEquals("歌单受风控限制", state.errorMessage)
        assertTrue(state.isRiskControlError)
        assertEquals("歌单受风控限制", notices.single())
    }

    @Test
    fun start_publicUidOnly_loadsPlaylistsWithoutRefreshingAccount() = withCoordinator(
        initialPrefs = UserPreferences(neteaseUid = 654321L)
    ) { coordinator, session, _, _, _ ->
        var refreshCalled = false
        session.refreshAccountHandler = {
            refreshCalled = true
            NeteaseResult.Error("should not be called")
        }
        session.getUserPlaylistsHandler = { uid ->
            assertEquals(654321L, uid)
            NeteaseResult.Success(listOf(NeteasePlaylist(id = 33L, name = "Public")))
        }

        coordinator.start()

        awaitUntil { coordinator.neteaseState.value.selectedPlaylistId == 33L }
        assertFalse(refreshCalled)
        assertTrue(coordinator.neteaseState.value.account.isPublicUidOnly)
        assertEquals(654321L, coordinator.neteaseState.value.account.uid)
    }

    @Test
    fun qrLogin_unknownCode_stopsPollingWithErrorState() = withCoordinator { coordinator, session, _, _, _ ->
        val pollCount = AtomicInteger(0)
        session.pollQrHandler = {
            pollCount.incrementAndGet()
            NeteaseResult.Success(QrPollResult(code = 999, message = ""))
        }

        coordinator.openQrLogin()

        awaitUntil { coordinator.neteaseState.value.qrLoginState is QrLoginState.Error }
        delay(50L)
        assertEquals(1, pollCount.get())
        assertEquals(
            "扫码登录异常（状态码 999）",
            (coordinator.neteaseState.value.qrLoginState as QrLoginState.Error).message
        )
    }

    @Test
    fun selectPlaylist_ignoresStalePlaylistCallbacks() = withCoordinator { coordinator, session, playback, _, _ ->
        val slowGate = CompletableDeferred<Unit>()
        val staleTracks = listOf(neteaseTrack(1L, 1L))
        val freshTracks = listOf(neteaseTrack(2L, 2L))

        session.getPlaylistTracksHandler = { playlistId, onBatch ->
            if (playlistId == 1L) {
                slowGate.await()
                onBatch(staleTracks, 1, true)
                NeteaseResult.Success(staleTracks)
            } else {
                onBatch(freshTracks, 1, true)
                NeteaseResult.Success(freshTracks)
            }
        }

        coordinator.selectPlaylist(1L)
        coordinator.selectPlaylist(2L)
        awaitUntil { coordinator.neteaseState.value.tracks == freshTracks }

        slowGate.complete(Unit)
        delay(40L)

        assertEquals(2L, coordinator.neteaseState.value.selectedPlaylistId)
        assertEquals(freshTracks, coordinator.neteaseState.value.tracks)
        assertEquals(freshTracks, playback.setTracksHistory.last())
    }

    @Test
    fun lyricsCollector_fetchesOnlyNeteaseCancelsOnRapidSkipAndClearsOnLocal() = withCoordinator { coordinator, session, playback, _, _ ->
        val firstLyricsGate = CompletableDeferred<NeteaseResult<SongLyrics>>()
        session.getSongLyricsHandler = { songId ->
            if (songId == 11L) {
                firstLyricsGate.await()
            } else {
                NeteaseResult.Success(SongLyrics(songId = songId, lines = listOf(LyricLine(0L, "Line $songId"))))
            }
        }
        coordinator.start()

        playback.currentTrackFlow.value = neteaseTrack(11L)
        awaitUntil { session.lyricsRequestedIds.contains(11L) }

        // 快速切到 12L，旧请求即使稍后返回也不得覆盖新歌词
        playback.currentTrackFlow.value = neteaseTrack(12L)
        awaitUntil { coordinator.lyricsState.value.lyrics?.songId == 12L }

        firstLyricsGate.complete(NeteaseResult.Success(SongLyrics(songId = 11L, lines = listOf(LyricLine(0L, "Stale")))))
        delay(30L)
        assertEquals(12L, coordinator.lyricsState.value.lyrics?.songId)

        // 切回本地曲目：清空歌词且不再请求歌词接口
        val countBeforeLocal = session.lyricsRequestedIds.size
        playback.currentTrackFlow.value = localTrack()
        awaitUntil { coordinator.lyricsState.value.lyrics == null && !coordinator.lyricsState.value.isLoading }
        assertEquals(countBeforeLocal, session.lyricsRequestedIds.size)
        assertNull(coordinator.lyricsState.value.errorMessage)
    }

    @Test
    fun applyPublicUid_andManualCookie_validateAndNeverLeakCookie() = withCoordinator { coordinator, session, _, _, notices ->
        coordinator.applyPublicUid("abc")
        assertEquals("请输入有效的数字 UID", notices.last())
        assertTrue(session.appliedPublicUids.isEmpty())

        coordinator.applyPublicUid(" 123456 ")
        awaitUntil { session.appliedPublicUids.contains(123456L) }
        assertTrue(coordinator.neteaseState.value.account.isPublicUidOnly)
        assertEquals("已绑定公开 UID：123456", notices.last())

        val secret = "MUSIC_U=super_secret_token_xyz"
        coordinator.applyManualCookie("   ")
        assertEquals("请输入有效的网易云 Cookie", notices.last())

        coordinator.applyManualCookie(secret)
        awaitUntil { notices.contains("网易云 Cookie 校验成功") }
        assertTrue(notices.none { it.contains("super_secret_token_xyz") || it.contains("MUSIC_U") })
    }

    @Test
    fun logout_andQualitySkipVipLyricStyle_behaveAsExpected() = withCoordinator { coordinator, session, playback, prefs, notices ->
        coordinator.openQrLogin()
        coordinator.logout()

        awaitUntil { session.logoutCount.get() == 1 }
        assertFalse(coordinator.neteaseState.value.isQrDialogOpen)
        assertFalse(coordinator.neteaseState.value.account.isLoggedIn)
        assertEquals(emptyList<AudioTrack>(), playback.setTracksHistory.last())
        assertTrue(notices.contains("已退出网易云账号"))

        coordinator.updateQuality(NeteaseQualityLevel.EXHIGH)
        awaitUntil { session.clearStreamCacheCount.get() == 1 }
        assertEquals(listOf(NeteaseQualityLevel.EXHIGH), prefs.qualityWrites.toList())
        assertTrue(notices.contains("网易云播放音质已切换为「极高音质」"))

        coordinator.setSkipVipPreview(false)
        awaitUntil { prefs.skipVipWrites == listOf(false) }

        coordinator.updateLyricStyle(LyricStyleConfig(fontSizeSp = 999f, alpha = -1f))
        awaitUntil { prefs.lyricStyleWrites.size == 1 }
        assertEquals(LyricStyleConfig.MAX_FONT_SIZE_SP, prefs.lyricStyleWrites.single().fontSizeSp, 0.001f)
        assertEquals(LyricStyleConfig.MIN_ALPHA, prefs.lyricStyleWrites.single().alpha, 0.001f)
    }
}
