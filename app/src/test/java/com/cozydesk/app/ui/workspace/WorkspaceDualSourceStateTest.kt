package com.cozydesk.app.ui.workspace

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cozydesk.app.data.local.CookieCipher
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class WorkspaceDualSourceStateTest {

    private class InMemoryPreferencesDataStore(
        initial: Preferences = emptyPreferences()
    ) : DataStore<Preferences> {
        private val flow = MutableStateFlow(initial)
        override val data: Flow<Preferences> = flow
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(flow.value)
            flow.value = updated
            return updated
        }
        fun rawValue(key: Preferences.Key<String>): String? = flow.value[key]
    }

    private class FakeTestCookieCipher : CookieCipher {
        override fun encrypt(plaintext: String): String {
            val encoded = Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))
            return CookieCipher.ENCRYPTED_PREFIX + encoded
        }

        override fun decrypt(ciphertext: String): String? {
            if (!isEncrypted(ciphertext)) return null
            val payload = ciphertext.removePrefix(CookieCipher.ENCRYPTED_PREFIX)
            return String(Base64.getDecoder().decode(payload), Charsets.UTF_8)
        }
    }

    @Test
    fun musicPlayerState_keepsLocalTrackCountIndependentOfNeteaseTab() {
        val neteaseTracks = listOf(
            AudioTrack(
                id = 1L,
                uri = "netease://song/1",
                title = "Focus Rain",
                artist = "Netease",
                durationMs = 180_000L,
                folderUri = "netease_playlist:10",
                folderName = "学习纯音乐",
                source = TrackSource.NETEASE,
                neteaseId = 1L
            )
        )

        val stateOnNeteaseTab = MusicPlayerState(
            source = MusicSourceType.NETEASE,
            playlist = neteaseTracks,
            localTrackCount = 14,
            activeQueueSize = 1
        )

        assertEquals(1, stateOnNeteaseTab.playlist.size)
        assertEquals(14, stateOnNeteaseTab.localTrackCount)
    }

    @Test
    fun musicPlayerState_hasActiveQueueRemainsTrueWhenSwitchingToEmptyLocalTabDuringNeteasePlayback() {
        val playingNeteaseTrack = AudioTrack(
            id = 88L,
            uri = "netease://song/88",
            title = "Night Piano",
            artist = "Artist",
            durationMs = 200_000L,
            folderUri = "netease_playlist:1",
            folderName = "歌单",
            source = TrackSource.NETEASE,
            neteaseId = 88L
        )

        // 切回空的本地歌源 Tab，但网易云队列仍在播放（activeQueueSize = 20）
        val switchedToEmptyLocalTab = MusicPlayerState(
            source = MusicSourceType.LOCAL,
            playlist = emptyList(),
            currentTrack = playingNeteaseTrack,
            isPlaying = true,
            localTrackCount = 0,
            activeQueueSize = 20
        )

        assertFalse(switchedToEmptyLocalTab.hasTracks)
        assertTrue(switchedToEmptyLocalTab.hasActiveQueue)

        // 彻底无歌、无活跃队列时才禁用上一曲/下一曲
        val trulyEmpty = MusicPlayerState(
            source = MusicSourceType.LOCAL,
            playlist = emptyList(),
            currentTrack = null,
            localTrackCount = 0,
            activeQueueSize = 0
        )
        assertFalse(trulyEmpty.hasActiveQueue)
    }

    @Test
    fun userPreferencesRepository_encryptsCookiesAndAutoMigratesPhase4Plaintext() = runBlocking {
        val cookieKey = stringPreferencesKey("netease_cookies")
        val legacyPlaintext = """{"MUSIC_U":"legacy_token_123","__csrf":"csrf_abc"}"""
        val store = InMemoryPreferencesDataStore(
            mutablePreferencesOf(cookieKey to legacyPlaintext)
        )
        val cipher = FakeTestCookieCipher()
        val repo = UserPreferencesRepository(dataStore = store, cookieCipher = cipher)

        // 1. 向下兼容直接可读 Phase 4 明文 Cookie，不要求重新扫码
        val beforeMigration = repo.preferencesFlow.first()
        assertEquals("legacy_token_123", beforeMigration.neteaseCookies["MUSIC_U"])
        assertEquals("csrf_abc", beforeMigration.neteaseCookies["__csrf"])

        // 2. 启动迁移将明文加密回写，再次读取结果完全一致
        val migrated = repo.migrateLegacyPlaintextCookiesIfNeeded()
        assertTrue(migrated)
        val storedRaw = store.rawValue(cookieKey).orEmpty()
        assertTrue(storedRaw.startsWith(CookieCipher.ENCRYPTED_PREFIX))
        assertFalse(storedRaw.contains("legacy_token_123"))

        val afterMigration = repo.preferencesFlow.first()
        assertEquals("legacy_token_123", afterMigration.neteaseCookies["MUSIC_U"])
        assertEquals("csrf_abc", afterMigration.neteaseCookies["__csrf"])

        // 3. 再次执行迁移幂等返回 false
        assertFalse(repo.migrateLegacyPlaintextCookiesIfNeeded())
    }

    @Test
    fun deskSceneAndCustomWallpaper_resolveExpectedThemeMode() {
        val snowPrefs = UserPreferences(selectedSceneId = DeskScene.SNOW_CABIN.id)
        assertEquals(DeskScene.SNOW_CABIN, snowPrefs.deskScene)
        assertEquals(ThemeMode.DAY, snowPrefs.themeMode)

        val libraryPrefs = UserPreferences(selectedSceneId = DeskScene.MIDNIGHT_LIBRARY.id)
        assertEquals(DeskScene.MIDNIGHT_LIBRARY, libraryPrefs.deskScene)
        assertEquals(ThemeMode.NIGHT, libraryPrefs.themeMode)

        val customLightPrefs = UserPreferences(
            selectedSceneId = DeskScene.CUSTOM_WALLPAPER.id,
            customWallpaperPath = "/data/user/0/com.cozydesk.app/files/custom_wallpapers/w.jpg",
            customWallpaperUseDarkTheme = false
        )
        assertEquals(DeskScene.CUSTOM_WALLPAPER, customLightPrefs.deskScene)
        assertEquals(ThemeMode.DAY, customLightPrefs.themeMode)

        // 自定义壁纸路径为空时自动安全回退到内置场景
        val missingCustomPrefs = UserPreferences(
            isNightMode = true,
            selectedSceneId = DeskScene.CUSTOM_WALLPAPER.id,
            customWallpaperPath = null
        )
        assertEquals(DeskScene.RAINY_LAMP, missingCustomPrefs.deskScene)
        assertEquals(ThemeMode.NIGHT, missingCustomPrefs.themeMode)
    }

    @Test
    fun workspaceUiState_defaultsToDashboardAndOrdersDashboardBeforeFocusSpace() {
        val initialState = WorkspaceUiState()
        assertEquals(
            com.cozydesk.app.domain.model.WorkspaceDestination.DASHBOARD,
            initialState.destination
        )
        assertEquals(
            listOf(
                com.cozydesk.app.domain.model.WorkspaceDestination.DASHBOARD,
                com.cozydesk.app.domain.model.WorkspaceDestination.FOCUS_SPACE
            ),
            com.cozydesk.app.domain.model.WorkspaceDestination.entries.take(2)
        )
    }

    @Test
    fun musicSourceType_defaultsToNeteaseAndOrdersNeteaseBeforeLocal() {
        assertEquals(
            listOf(MusicSourceType.NETEASE, MusicSourceType.LOCAL),
            MusicSourceType.entries
        )
        assertEquals(MusicSourceType.NETEASE, UserPreferences().defaultMusicSource)
        assertEquals(MusicSourceType.NETEASE, MusicPlayerState().source)
        assertEquals(MusicSourceType.NETEASE, MusicSourceType.fromName(null))
        assertEquals(MusicSourceType.NETEASE, MusicSourceType.fromName("unknown"))
        assertEquals(MusicSourceType.LOCAL, MusicSourceType.fromName("local"))
        assertEquals(MusicSourceType.NETEASE, MusicSourceType.fromName("NETEASE"))
    }

    @Test
    fun userPreferencesRepository_persistsDefaultMusicSourceAndDefaultsToNetease() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        val repo = UserPreferencesRepository(dataStore = store, cookieCipher = FakeTestCookieCipher())

        assertEquals(MusicSourceType.NETEASE, repo.preferencesFlow.first().defaultMusicSource)

        repo.setDefaultMusicSource(MusicSourceType.LOCAL)
        assertEquals(MusicSourceType.LOCAL, repo.preferencesFlow.first().defaultMusicSource)

        repo.setDefaultMusicSource(MusicSourceType.NETEASE)
        assertEquals(MusicSourceType.NETEASE, repo.preferencesFlow.first().defaultMusicSource)
    }
}
