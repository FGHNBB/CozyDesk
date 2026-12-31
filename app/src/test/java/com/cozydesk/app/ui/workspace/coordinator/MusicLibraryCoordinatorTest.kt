package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class MusicLibraryCoordinatorTest {

    private class FakeMusicPlaybackPort(
        initialState: MusicPlayerState = MusicPlayerState()
    ) : MusicPlaybackPort {
        override val state: MutableStateFlow<MusicPlayerState> = MutableStateFlow(initialState)
        override val invalidTrackUris = MutableSharedFlow<String>(extraBufferCapacity = 16)
        override val events = MutableSharedFlow<String>(extraBufferCapacity = 16)

        val setSourceCalls = CopyOnWriteArrayList<MusicSourceType>()
        val setVolumeCalls = CopyOnWriteArrayList<Float>()
        val syncCalls = CopyOnWriteArrayList<Triple<List<AudioTrack>, List<AuthorizedMusicFolder>, Boolean>>()
        val removedLocalUris = CopyOnWriteArrayList<String>()
        val playedTracks = CopyOnWriteArrayList<AudioTrack>()
        var lastFolderFilter: String? = null
        var toggleCount = 0
        var lastSeekMs: Long? = null
        var nextCount = 0
        var prevCount = 0
        var cycleRepeatCount = 0

        override fun setSource(source: MusicSourceType) {
            setSourceCalls += source
            state.value = state.value.copy(source = source)
        }

        override fun setVolume(volume: Float) {
            setVolumeCalls += volume
            state.value = state.value.copy(volume = volume)
        }

        override fun syncLocalPlaylist(
            tracks: List<AudioTrack>,
            authorizedFolders: List<AuthorizedMusicFolder>,
            isScanning: Boolean
        ) {
            syncCalls += Triple(tracks, authorizedFolders, isScanning)
            state.value = state.value.copy(
                playlist = tracks,
                authorizedFolders = authorizedFolders,
                isScanning = isScanning,
                localTrackCount = tracks.size
            )
        }

        override fun selectFolderFilter(folderUri: String?) {
            lastFolderFilter = folderUri
            state.value = state.value.copy(selectedFolderUri = folderUri)
        }

        override fun playTrack(track: AudioTrack) {
            playedTracks += track
            state.value = state.value.copy(currentTrack = track)
        }

        override fun removeLocalTrack(uri: String) {
            removedLocalUris += uri
        }

        override fun togglePlayPause() {
            toggleCount++
        }

        override fun seekTo(positionMs: Long) {
            lastSeekMs = positionMs
        }

        override fun skipToNext() {
            nextCount++
        }

        override fun skipToPrevious() {
            prevCount++
        }

        override fun cycleRepeatMode() {
            cycleRepeatCount++
        }
    }

    private class FakeLocalMusicLibraryPort : LocalMusicLibraryPort {
        val tracksFlow = MutableStateFlow<List<AudioTrack>>(emptyList())
        val removedInvalidUris = CopyOnWriteArrayList<String>()
        val removedFolders = CopyOnWriteArrayList<String>()
        val deletedTrackUris = CopyOnWriteArrayList<String>()

        var deleteResult: Boolean = true
        var rescanHandler: suspend (List<AuthorizedMusicFolder>) -> MusicScanResult = {
            MusicScanResult(importedCount = 2, skippedCount = 0, folderName = "学习音乐")
        }
        var importFolderHandler: suspend (String) -> MusicScanResult = {
            MusicScanResult(importedCount = 3, skippedCount = 0, folderName = "书桌目录")
        }
        var importFilesHandler: suspend (List<String>) -> MusicScanResult = { uris ->
            MusicScanResult(importedCount = uris.size, skippedCount = 0, folderName = "单曲")
        }

        override fun observeAllTracks(): Flow<List<AudioTrack>> = tracksFlow

        override suspend fun removeInvalidTrack(uri: String) {
            removedInvalidUris += uri
        }

        override suspend fun rescanAuthorizedFolders(folders: List<AuthorizedMusicFolder>): MusicScanResult =
            rescanHandler(folders)

        override suspend fun importFolder(treeUri: String): MusicScanResult =
            importFolderHandler(treeUri)

        override suspend fun importSingleFiles(uris: List<String>): MusicScanResult =
            importFilesHandler(uris)

        override suspend fun removeFolder(folderUri: String) {
            removedFolders += folderUri
        }

        override suspend fun deleteLocalTrack(uri: String): Boolean {
            deletedTrackUris += uri
            return deleteResult
        }
    }

    private class FakeMusicPreferencesPort(
        initial: UserPreferences = UserPreferences()
    ) : MusicPreferencesPort {
        val prefs = MutableStateFlow(initial)
        override val preferencesFlow: Flow<UserPreferences> = prefs
        val defaultSourceWrites = CopyOnWriteArrayList<MusicSourceType>()
        val volumeWrites = CopyOnWriteArrayList<Float>()

        override suspend fun setDefaultMusicSource(source: MusicSourceType) {
            defaultSourceWrites += source
            prefs.value = prefs.value.copy(defaultMusicSource = source)
        }

        override suspend fun setMusicVolume(volume: Float) {
            volumeWrites += volume
            prefs.value = prefs.value.copy(musicVolume = volume)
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

    private fun localTrack(
        id: Long = 1L,
        uri: String = "content://music/$id",
        title: String = "Track $id"
    ) = AudioTrack(
        id = id,
        uri = uri,
        title = title,
        artist = "Artist",
        durationMs = 120_000L,
        folderUri = "content://tree/study",
        folderName = "学习音乐",
        source = TrackSource.LOCAL
    )

    private fun neteaseTrack(id: Long = 99L) = AudioTrack(
        id = id,
        uri = "netease://song/$id",
        title = "Cloud $id",
        artist = "Artist",
        durationMs = 180_000L,
        folderUri = "netease_playlist:1",
        folderName = "歌单",
        source = TrackSource.NETEASE,
        neteaseId = id
    )

    private fun withCoordinator(
        initialPrefs: UserPreferences = UserPreferences(),
        block: suspend (
            coordinator: MusicLibraryCoordinator,
            playback: FakeMusicPlaybackPort,
            library: FakeLocalMusicLibraryPort,
            prefs: FakeMusicPreferencesPort,
            notices: CopyOnWriteArrayList<String>
        ) -> Unit
    ) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val playback = FakeMusicPlaybackPort()
        val library = FakeLocalMusicLibraryPort()
        val prefs = FakeMusicPreferencesPort(initialPrefs)
        val notices = CopyOnWriteArrayList<String>()
        val coordinator = MusicLibraryCoordinator(
            scope = scope,
            playbackPort = playback,
            libraryPort = library,
            preferencesPort = prefs,
            onNotice = { notices += it },
            volumePersistDebounceMs = 80L
        )
        try {
            block(coordinator, playback, library, prefs, notices)
        } finally {
            coordinator.clear()
            scope.cancel()
        }
    }

    @Test
    fun start_restoresDefaultSourceAndVolumeWhenUserHasNotSelected() = withCoordinator(
        initialPrefs = UserPreferences(
            defaultMusicSource = MusicSourceType.LOCAL,
            musicVolume = 0.42f
        )
    ) { coordinator, playback, _, _, _ ->
        coordinator.start()

        assertEquals(listOf(MusicSourceType.LOCAL), playback.setSourceCalls.toList())
        assertEquals(listOf(0.42f), playback.setVolumeCalls.toList())
    }

    @Test
    fun start_doesNotOverwriteEarlierUserSelectMusicSource() = withCoordinator(
        initialPrefs = UserPreferences(
            defaultMusicSource = MusicSourceType.NETEASE,
            musicVolume = 0.65f
        )
    ) { coordinator, playback, _, _, _ ->
        coordinator.selectMusicSource(MusicSourceType.LOCAL)
        coordinator.start()

        assertEquals(listOf(MusicSourceType.LOCAL), playback.setSourceCalls.toList())
        assertEquals(listOf(0.65f), playback.setVolumeCalls.toList())
    }

    @Test
    fun start_syncsLocalPlaylistPrunesInvalidUrisAndForwardsEvents() = withCoordinator(
        initialPrefs = UserPreferences(
            authorizedMusicFolders = setOf(AuthorizedMusicFolder("content://tree/a", "目录A").encode())
        )
    ) { coordinator, playback, library, _, notices ->
        val track = localTrack(1L)
        library.tracksFlow.value = listOf(track)
        coordinator.start()

        awaitUntil { playback.syncCalls.isNotEmpty() }
        val (tracks, folders, scanning) = playback.syncCalls.last()
        assertEquals(listOf(track), tracks)
        assertEquals(listOf(AuthorizedMusicFolder("content://tree/a", "目录A")), folders)
        assertFalse(scanning)

        playback.invalidTrackUris.tryEmit("content://music/broken")
        awaitUntil { library.removedInvalidUris.contains("content://music/broken") }

        playback.events.tryEmit("播放器提示")
        awaitUntil { notices.contains("播放器提示") }
    }

    @Test
    fun rescanFolders_emptyAuthorizedFolders_emitsNoticeAndResetsScanning() = withCoordinator(
        initialPrefs = UserPreferences(authorizedMusicFolders = emptySet())
    ) { coordinator, _, _, _, notices ->
        coordinator.rescanFolders()

        awaitUntil { notices.isNotEmpty() }
        assertEquals(listOf("暂无已授权的本地音乐文件夹"), notices.toList())
        assertFalse(coordinator.isScanningMusic.value)
    }

    @Test
    fun importAndRescan_guardReentrancyAndResetScanningInFinally() = withCoordinator(
        initialPrefs = UserPreferences(
            authorizedMusicFolders = setOf(AuthorizedMusicFolder("content://tree/a", "目录A").encode())
        )
    ) { coordinator, _, library, _, notices ->
        val gate = CompletableDeferred<MusicScanResult>()
        var importCalls = 0
        library.importFolderHandler = {
            importCalls++
            gate.await()
        }

        coordinator.importMusicFolder("content://tree/first")
        assertTrue(coordinator.isScanningMusic.value)

        // 重入调用被忽略
        coordinator.importMusicFolder("content://tree/second")
        coordinator.importSingleMusicFiles(listOf("content://file/1"))
        coordinator.rescanFolders()
        assertEquals(1, importCalls)

        gate.complete(MusicScanResult(importedCount = 4, skippedCount = 1, folderName = "书房"))
        awaitUntil { !coordinator.isScanningMusic.value && notices.isNotEmpty() }
        assertEquals("导入完成：「书房」共 4 首，跳过 1 项", notices.single())

        // 异常路径也必须复位 isScanningMusic（隔离测试 Scope 以免触发默认未捕获异常处理器）
        val capturedErrors = CopyOnWriteArrayList<Throwable>()
        val errorScope = CoroutineScope(
            SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, t -> capturedErrors += t }
        )
        val errorCoordinator = MusicLibraryCoordinator(
            scope = errorScope,
            playbackPort = FakeMusicPlaybackPort(),
            libraryPort = library,
            preferencesPort = FakeMusicPreferencesPort(
                UserPreferences(
                    authorizedMusicFolders = setOf(AuthorizedMusicFolder("content://tree/a", "目录A").encode())
                )
            ),
            onNotice = { notices += it }
        )
        try {
            library.rescanHandler = { throw IllegalStateException("IO boom") }
            errorCoordinator.rescanFolders()
            awaitUntil { !errorCoordinator.isScanningMusic.value && capturedErrors.size == 1 }
            assertEquals("IO boom", capturedErrors.single().message)
        } finally {
            errorCoordinator.clear()
            errorScope.cancel()
        }

        // 空单曲列表直接跳过
        coordinator.importSingleMusicFiles(emptyList())
        assertFalse(coordinator.isScanningMusic.value)
    }

    @Test
    fun importNotices_formatAllBranches() = withCoordinator(
        initialPrefs = UserPreferences(
            authorizedMusicFolders = setOf(AuthorizedMusicFolder("content://tree/a", "目录A").encode())
        )
    ) { coordinator, _, library, _, notices ->
        library.importFolderHandler = {
            MusicScanResult(importedCount = 0, skippedCount = 0, folderName = "空目录", errorMessage = "无读取权限")
        }
        coordinator.importMusicFolder("content://tree/1")
        awaitUntil { notices.size == 1 }
        assertEquals("无读取权限", notices[0])

        library.importFolderHandler = {
            MusicScanResult(importedCount = 0, skippedCount = 0, folderName = null, errorMessage = null)
        }
        coordinator.importMusicFolder("content://tree/2")
        awaitUntil { notices.size == 2 }
        assertEquals("未在「所选目录」中找到支持的音频文件", notices[1])

        library.rescanHandler = {
            MusicScanResult(importedCount = 5, skippedCount = 2, folderName = "目录A", errorMessage = "partial")
        }
        coordinator.rescanFolders()
        awaitUntil { notices.size == 3 }
        assertEquals("重新扫描完成：导入 5 首，跳过 2 项（部分目录受限）", notices[2])

        library.importFilesHandler = {
            MusicScanResult(importedCount = 3, skippedCount = 0, folderName = "单曲", errorMessage = null)
        }
        coordinator.importSingleMusicFiles(listOf("content://f1"))
        awaitUntil { notices.size == 4 }
        assertEquals("导入完成：「单曲」共 3 首曲目", notices[3])
    }

    @Test
    fun deleteLocalTrack_ignoresNonLocalAndReportsDeletedOrMissing() = withCoordinator { coordinator, playback, library, _, notices ->
        coordinator.deleteLocalTrack(neteaseTrack(99L))
        assertTrue(library.deletedTrackUris.isEmpty())
        assertTrue(playback.removedLocalUris.isEmpty())

        val track = localTrack(id = 7L, title = "Rain Study")
        library.deleteResult = true
        coordinator.deleteLocalTrack(track)
        awaitUntil { notices.size == 1 }
        assertEquals(listOf(track.uri), library.deletedTrackUris.toList())
        assertEquals(listOf(track.uri), playback.removedLocalUris.toList())
        assertEquals("已移除《Rain Study》", notices[0])

        library.deleteResult = false
        coordinator.deleteLocalTrack(track)
        awaitUntil { notices.size == 2 }
        assertEquals("未找到可移除的本地曲目", notices[1])
    }

    @Test
    fun setVolume_clampsBoundsAndDebounces80msPersistence() = withCoordinator { coordinator, playback, _, prefs, _ ->
        coordinator.setVolume(-0.3f)
        coordinator.setVolume(0.55f)
        coordinator.setVolume(1.8f)

        // 播放器立即收到钳位值
        assertEquals(listOf(0f, 0.55f, 1f), playback.setVolumeCalls.toList())
        // 防抖窗口内尚未写入偏好
        assertTrue(prefs.volumeWrites.isEmpty())

        awaitUntil(timeoutMs = 500L) { prefs.volumeWrites.isNotEmpty() }
        // 仅最后一次钳位值被持久化
        assertEquals(listOf(1f), prefs.volumeWrites.toList())
    }

    @Test
    fun applyRestoredPreferences_cancelsPendingVolumePersistAndUpdatesPlayback() = withCoordinator { coordinator, playback, _, prefs, _ ->
        coordinator.setVolume(0.25f)
        coordinator.applyRestoredPreferences(UserPreferences(musicVolume = 0.77f))

        delay(140L)
        assertTrue(prefs.volumeWrites.isEmpty())
        assertEquals(0.77f, playback.setVolumeCalls.last(), 0.0001f)
    }

    @Test
    fun actionsFacade_delegatesAllCallbacksAndHooks() = withCoordinator { coordinator, playback, library, prefs, notices ->
        var folderHookCount = 0
        var filesHookCount = 0
        val actions = coordinator.createActions(
            onImportMusicFolder = { folderHookCount++ },
            onImportSingleMusicFiles = { filesHookCount++ }
        )

        val track = localTrack(3L)
        actions.importMusicFolder()
        actions.importSingleMusicFiles()
        actions.selectMusicSource(MusicSourceType.LOCAL)
        actions.updateDefaultMusicSource(MusicSourceType.LOCAL)
        actions.selectFolderFilter("content://tree/a")
        actions.playTrack(track)
        actions.togglePlayPause()
        actions.seekTo(4_500L)
        actions.skipNext()
        actions.skipPrevious()
        actions.cycleRepeatMode()
        actions.removeFolder("content://tree/a")

        assertEquals(1, folderHookCount)
        assertEquals(1, filesHookCount)
        assertEquals("content://tree/a", playback.lastFolderFilter)
        assertEquals(listOf(track), playback.playedTracks.toList())
        assertEquals(1, playback.toggleCount)
        assertEquals(4_500L, playback.lastSeekMs)
        assertEquals(1, playback.nextCount)
        assertEquals(1, playback.prevCount)
        assertEquals(1, playback.cycleRepeatCount)

        awaitUntil { prefs.defaultSourceWrites.contains(MusicSourceType.LOCAL) }
        awaitUntil { library.removedFolders.contains("content://tree/a") }
        assertTrue(notices.contains("开屏音乐台默认页已设为「本地音乐」"))
        assertTrue(notices.contains("已移除本地音乐文件夹"))
    }
}
