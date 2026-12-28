package com.cozydesk.app.data.repository

import com.cozydesk.app.domain.model.BackupFocusSession
import com.cozydesk.app.domain.model.BackupPayload
import com.cozydesk.app.domain.model.BackupPreferences
import com.cozydesk.app.domain.model.BackupTask
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRepositoryTest {

    @Test
    fun encodeAndDecodePayload_roundTripPreservesAllDomainFields() {
        val original = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = 1_760_000_000_000L,
            appVersionName = "1.0.0-beta",
            tasks = listOf(
                BackupTask(
                    id = 11L,
                    title = "线性代数第五章特征值习题",
                    subjectTag = "数学",
                    estimatedPomodoros = 4,
                    completedPomodoros = 2,
                    isCompleted = false,
                    createdAt = 1_759_900_000_000L,
                    completedAt = null
                ),
                BackupTask(
                    id = 12L,
                    title = "英语长难句精翻",
                    subjectTag = "英语",
                    estimatedPomodoros = 2,
                    completedPomodoros = 2,
                    isCompleted = true,
                    createdAt = 1_759_800_000_000L,
                    completedAt = 1_759_850_000_000L
                )
            ),
            focusSessions = listOf(
                BackupFocusSession(
                    taskId = 11L,
                    mode = "FOCUS",
                    durationSeconds = 1500,
                    completedAt = 1_759_910_000_000L
                ),
                BackupFocusSession(
                    taskId = null,
                    mode = "STOPWATCH",
                    durationSeconds = 2100,
                    completedAt = 1_759_920_000_000L
                )
            ),
            dailyCheckIns = listOf(
                DailyCheckIn(
                    dateEpochDay = 20_500L,
                    mood = CheckInMood.FOCUSED,
                    note = "高效完成了特征值推导",
                    updatedAt = 1_759_930_000_000L
                )
            ),
            preferences = BackupPreferences(
                isNightMode = true,
                selectedSceneId = DeskScene.MIDNIGHT_LIBRARY.id,
                keepScreenOn = true,
                staticBackgroundPowerSave = true,
                focusMinutes = 45,
                shortBreakMinutes = 10,
                longBreakMinutes = 20,
                enableSoundAlert = true,
                enableVibration = false,
                isNavRailCollapsed = true,
                isMusicDrawerOpen = false,
                musicVolume = 0.65f,
                whiteNoiseMasterVolume = 0.55f,
                enabledWhiteNoises = setOf(WhiteNoiseId.RAIN.id, WhiteNoiseId.FIREPLACE.id),
                whiteNoiseVolumes = mapOf(WhiteNoiseId.RAIN.id to 0.7f, WhiteNoiseId.FIREPLACE.id to 0.4f)
            )
        )

        val encoded = BackupCodec.encodePayload(original)
        val decodedResult = BackupCodec.decodeAndValidatePayload(encoded)

        assertTrue("Valid payload must decode cleanly", decodedResult.isSuccess)
        assertEquals(original, decodedResult.getOrThrow())
    }

    @Test
    fun decodeAndValidatePayload_rejectsUnsupportedSchemaVersionsAndInvalidJson() {
        val validJson = BackupCodec.encodePayload(
            BackupPayload(schemaVersion = 1, exportedAt = 1_760_000_000_000L)
        )
        assertTrue(BackupCodec.decodeAndValidatePayload(validJson).isSuccess)

        val versionZeroJson = BackupCodec.encodePayload(
            BackupPayload(schemaVersion = 0, exportedAt = 1_760_000_000_000L)
        )
        val versionZeroResult = BackupCodec.decodeAndValidatePayload(versionZeroJson)
        assertTrue(versionZeroResult.isFailure)
        assertTrue(
            versionZeroResult.exceptionOrNull()?.message.orEmpty().contains("schemaVersion=0")
        )

        val versionFutureJson = BackupCodec.encodePayload(
            BackupPayload(schemaVersion = 99, exportedAt = 1_760_000_000_000L)
        )
        val versionFutureResult = BackupCodec.decodeAndValidatePayload(versionFutureJson)
        assertTrue(versionFutureResult.isFailure)
        assertTrue(
            versionFutureResult.exceptionOrNull()?.message.orEmpty().contains("schemaVersion=99")
        )

        assertTrue(BackupCodec.decodeAndValidatePayload("   ").isFailure)
        assertTrue(BackupCodec.decodeAndValidatePayload("{not-valid-json").isFailure)
    }

    @Test
    fun toBackupPreferencesAndEncodePayload_strictlyExcludesSensitiveCredentialsAndPaths() {
        val sensitivePreferences = UserPreferences(
            isNightMode = false,
            selectedSceneId = DeskScene.CUSTOM_WALLPAPER.id,
            customWallpaperPath = "/data/user/0/com.cozydesk.app/files/custom_wallpapers/private_desk.jpg",
            customWallpaperScrimAlpha = 0.28f,
            customWallpaperUseDarkTheme = true,
            staticBackgroundPowerSave = false,
            keepScreenOn = true,
            focusMinutes = 30,
            shortBreakMinutes = 5,
            longBreakMinutes = 15,
            enableSoundAlert = true,
            enableVibration = true,
            activeFocusTaskId = 42L,
            isNavRailCollapsed = false,
            isMusicDrawerOpen = true,
            musicVolume = 0.75f,
            whiteNoiseMasterVolume = 0.6f,
            enabledWhiteNoises = setOf(WhiteNoiseId.RAIN.id, "unknown_noise_id"),
            whiteNoiseVolumes = mapOf(
                WhiteNoiseId.RAIN.id to 0.8f,
                "unknown_noise_id" to 0.5f
            ),
            authorizedMusicFolders = setOf(
                "content://com.android.externalstorage.documents/tree/primary%3AMusic|||SecretMusicFolder"
            ),
            neteaseCookies = mapOf(
                "MUSIC_U" to "SUPER_SECRET_MUSIC_U_TOKEN_XYZ123456",
                "__csrf" to "SUPER_SECRET_CSRF_TOKEN_987654"
            ),
            neteaseUid = 9988776655L,
            neteaseNickname = "PrivateNeteaseNick",
            neteaseAvatarUrl = "https://p1.music.126.net/private_avatar.jpg",
            neteaseQualityLevel = NeteaseQualityLevel.EXHIGH.apiValue,
            skipVipPreview = true
        )

        val backupPrefs = BackupCodec.toBackupPreferences(sensitivePreferences)

        // 自定义壁纸（开启暗色面板）必须安全回退为内置暗色场景，不保留 custom_wallpaper
        assertEquals(DeskScene.RAINY_LAMP.id, backupPrefs.selectedSceneId)
        assertTrue(backupPrefs.isNightMode)
        assertEquals(setOf(WhiteNoiseId.RAIN.id), backupPrefs.enabledWhiteNoises)
        assertEquals(mapOf(WhiteNoiseId.RAIN.id to 0.8f), backupPrefs.whiteNoiseVolumes)

        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = 1_760_000_000_000L,
            appVersionName = "1.0.0-beta",
            preferences = backupPrefs
        )
        val rawJson = BackupCodec.encodePayload(payload)
        val loweredJson = rawJson.lowercase()

        // 硬性安全断言：导出 JSON 中绝对不含任何 Cookie、MUSIC_U、账号信息、自定义壁纸路径或 SAF URI
        assertFalse(rawJson.contains("neteaseCookies"))
        assertFalse(rawJson.contains("MUSIC_U"))
        assertFalse(rawJson.contains("SUPER_SECRET_MUSIC_U_TOKEN"))
        assertFalse(rawJson.contains("SUPER_SECRET_CSRF_TOKEN"))
        assertFalse(loweredJson.contains("cookie"))
        assertFalse(rawJson.contains("9988776655"))
        assertFalse(rawJson.contains("PrivateNeteaseNick"))
        assertFalse(rawJson.contains("private_avatar"))
        assertFalse(rawJson.contains("custom_wallpapers"))
        assertFalse(rawJson.contains("private_desk.jpg"))
        assertFalse(rawJson.contains("custom_wallpaper"))
        assertFalse(rawJson.contains("content://"))
        assertFalse(rawJson.contains("SecretMusicFolder"))
    }

    @Test
    fun toBackupPreferences_dayCustomWallpaperFallsBackToAfternoonSunAndClampsValues() {
        val dayCustomPrefs = UserPreferences(
            isNightMode = false,
            selectedSceneId = DeskScene.CUSTOM_WALLPAPER.id,
            customWallpaperPath = "/data/user/0/com.cozydesk.app/files/custom_wallpapers/day.jpg",
            customWallpaperUseDarkTheme = false,
            focusMinutes = 999,
            shortBreakMinutes = 0,
            longBreakMinutes = -5,
            musicVolume = Float.NaN,
            whiteNoiseMasterVolume = 2.5f
        )

        val backupPrefs = BackupCodec.toBackupPreferences(dayCustomPrefs)

        assertEquals(DeskScene.AFTERNOON_SUN.id, backupPrefs.selectedSceneId)
        assertFalse(backupPrefs.isNightMode)
        assertEquals(180, backupPrefs.focusMinutes)
        assertEquals(1, backupPrefs.shortBreakMinutes)
        assertEquals(1, backupPrefs.longBreakMinutes)
        assertEquals(0.8f, backupPrefs.musicVolume, 0.0001f)
        assertEquals(1.0f, backupPrefs.whiteNoiseMasterVolume, 0.0001f)
    }
}
