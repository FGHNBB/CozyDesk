package com.cozydesk.app.data.repository

import com.cozydesk.app.domain.model.BackupCountdownEvent
import com.cozydesk.app.domain.model.BackupFocusSession
import com.cozydesk.app.domain.model.BackupPayload
import com.cozydesk.app.domain.model.BackupPreferences
import com.cozydesk.app.domain.model.BackupQuickNote
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupTask
import com.cozydesk.app.domain.model.BreakAudioBehavior
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.LyricColorPreset
import com.cozydesk.app.domain.model.LyricFontFamily
import com.cozydesk.app.domain.model.LyricFontWeight
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.TaskRecurrencePolicy
import com.cozydesk.app.domain.model.TaskRepeatRule
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
                    completedAt = null,
                    repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS.name,
                    repeatDaysMask = TaskRecurrencePolicy.WEEKDAYS_MASK,
                    lastResetEpochDay = 20_499L,
                    isPinned = true,
                    sortOrder = 2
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
            skipVipPreview = true,
            autoBackupEnabled = true,
            autoBackupRetentionCount = 14,
            autoBackupFolderUri = "content://com.android.externalstorage.documents/tree/primary%3ACozyAutoBackups",
            autoBackupFolderName = "PrivateAutoBackupDir",
            lastAutoBackupAtMillis = 1_760_000_000_000L,
            lastAutoBackupError = "PrivateBackupPermissionError"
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
        assertFalse(rawJson.contains("autoBackupFolderUri"))
        assertFalse(rawJson.contains("CozyAutoBackups"))
        assertFalse(rawJson.contains("PrivateAutoBackupDir"))
        assertFalse(rawJson.contains("PrivateBackupPermissionError"))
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

    @Test
    fun sanitizeAndProjectExtendedNonSensitivePreferences_clampsAndKeepsBackwardsCompatV1() {
        val rawExtended = BackupPreferences(
            isNightMode = false,
            selectedSceneId = "unknown_scene",
            neteaseQualityLevel = "invalid_quality",
            skipVipPreview = false,
            defaultMusicSource = "UNKNOWN_SOURCE",
            lyricEnabled = false,
            lyricShowBilingual = false,
            lyricFontSizeSp = 99f,
            lyricFontFamily = "UNKNOWN_FONT",
            lyricColorPreset = "UNKNOWN_COLOR",
            lyricFontWeight = "UNKNOWN_WEIGHT",
            lyricAlpha = 0.05f,
            whiteNoisePresets = listOf(
                WhiteNoisePresetSlot(
                    index = 1,
                    enabledIds = setOf(WhiteNoiseId.RAIN.id, "bogus"),
                    volumes = mapOf(WhiteNoiseId.RAIN.id to 1.8f, "bogus" to 0.5f),
                    masterVolume = Float.NaN
                )
            ),
            activeWhiteNoisePresetSlot = 9,
            lastWhiteNoiseToggleSnapshot = WhiteNoiseSnapshot(
                enabledIds = setOf("only_invalid"),
                volumes = mapOf("only_invalid" to 0.4f),
                masterVolume = 0.6f
            ),
            autoStartWhiteNoiseOnFocus = true,
            autoResumeMusicOnFocus = true,
            breakAudioBehavior = "INVALID_BEHAVIOR",
            breakDuckVolumeRatio = 0.95f,
            autoStartBreakAfterFocus = true,
            autoStartNextFocusAfterBreak = true,
            dailyFocusGoalMinutes = 9999,
            weeklyFocusGoalMinutes = 5
        )

        val sanitized = BackupCodec.sanitizeBackupPreferences(rawExtended)
        assertTrue(sanitized.autoStartWhiteNoiseOnFocus)
        assertTrue(sanitized.autoResumeMusicOnFocus)
        assertEquals(BreakAudioBehavior.KEEP_PLAYING.name, sanitized.breakAudioBehavior)
        assertEquals(BreakAudioBehavior.MAX_DUCK_VOLUME_RATIO, sanitized.breakDuckVolumeRatio, 0.0001f)
        assertTrue(sanitized.autoStartBreakAfterFocus)
        assertTrue(sanitized.autoStartNextFocusAfterBreak)
        assertEquals(FocusGoalPolicy.MAX_DAILY_GOAL_MINUTES, sanitized.dailyFocusGoalMinutes)
        assertEquals(FocusGoalPolicy.MIN_WEEKLY_GOAL_MINUTES, sanitized.weeklyFocusGoalMinutes)
        assertEquals(DeskScene.AFTERNOON_SUN.id, sanitized.selectedSceneId)
        assertEquals(NeteaseQualityLevel.HIGHER.apiValue, sanitized.neteaseQualityLevel)
        assertFalse(sanitized.skipVipPreview)
        assertEquals(MusicSourceType.NETEASE.name, sanitized.defaultMusicSource)
        assertFalse(sanitized.lyricEnabled)
        assertFalse(sanitized.lyricShowBilingual)
        assertEquals(LyricStyleConfig.MAX_FONT_SIZE_SP, sanitized.lyricFontSizeSp, 0.0001f)
        assertEquals(LyricFontFamily.DEFAULT.name, sanitized.lyricFontFamily)
        assertEquals(LyricColorPreset.THEME_PRIMARY.name, sanitized.lyricColorPreset)
        assertEquals(LyricFontWeight.MEDIUM.name, sanitized.lyricFontWeight)
        assertEquals(LyricStyleConfig.MIN_ALPHA, sanitized.lyricAlpha, 0.0001f)
        assertEquals(WhiteNoisePresetSlot.SLOT_COUNT, sanitized.whiteNoisePresets.size)
        assertEquals(setOf(WhiteNoiseId.RAIN.id), sanitized.whiteNoisePresets[1].enabledIds)
        assertEquals(mapOf(WhiteNoiseId.RAIN.id to 1.0f), sanitized.whiteNoisePresets[1].volumes)
        assertEquals(0.7f, sanitized.whiteNoisePresets[1].masterVolume, 0.0001f)
        assertNull(sanitized.activeWhiteNoisePresetSlot)
        assertNull(sanitized.lastWhiteNoiseToggleSnapshot)

        // 旧版 v1 JSON（仅包含最初 15 项字段）必须无损反序列化并补全安全默认值
        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "exportedAt": 1760000000000,
              "appVersionName": "1.0.0",
              "preferences": {
                "isNightMode": true,
                "selectedSceneId": "rainy_lamp",
                "focusMinutes": 40
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decodeAndValidatePayload(legacyV1Json).getOrThrow()
        assertEquals(40, decoded.preferences.focusMinutes)
        assertEquals(NeteaseQualityLevel.HIGHER.apiValue, decoded.preferences.neteaseQualityLevel)
        assertTrue(decoded.preferences.skipVipPreview)
        assertEquals(MusicSourceType.NETEASE.name, decoded.preferences.defaultMusicSource)
        assertEquals(LyricStyleConfig.DEFAULT_FONT_SIZE_SP, decoded.preferences.lyricFontSizeSp, 0.0001f)
        assertEquals(WhiteNoisePresetSlot.SLOT_COUNT, decoded.preferences.whiteNoisePresets.size)
        assertNull(decoded.preferences.activeWhiteNoisePresetSlot)
        assertNull(decoded.preferences.lastWhiteNoiseToggleSnapshot)
        assertFalse(decoded.preferences.autoStartWhiteNoiseOnFocus)
        assertFalse(decoded.preferences.autoResumeMusicOnFocus)
        assertEquals(FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES, decoded.preferences.dailyFocusGoalMinutes)
        assertEquals(FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES, decoded.preferences.weeklyFocusGoalMinutes)
        assertEquals(BreakAudioBehavior.KEEP_PLAYING.name, decoded.preferences.breakAudioBehavior)
        assertEquals(
            BreakAudioBehavior.DEFAULT_DUCK_VOLUME_RATIO,
            decoded.preferences.breakDuckVolumeRatio,
            0.0001f
        )
        assertFalse(decoded.preferences.autoStartBreakAfterFocus)
        assertFalse(decoded.preferences.autoStartNextFocusAfterBreak)
    }

    private class FakeBackupStoreAdapter(
        var currentPrefs: BackupPreferences = BackupPreferences(focusMinutes = 25, skipVipPreview = true)
    ) : BackupRepository.BackupStoreAdapter {
        val appliedPrefs = mutableListOf<BackupPreferences>()
        var dbRestoreCalls = 0
        var snapshotHandler: suspend () -> BackupPreferences = { currentPrefs }
        var applyHandler: suspend (BackupPreferences) -> Unit = { prefs ->
            appliedPrefs += prefs
            currentPrefs = prefs
        }
        var dbHandler: suspend (BackupPayload, BackupRestoreMode) -> BackupRepository.RestoreCounts =
            { _, _ -> BackupRepository.RestoreCounts(2, 1, 1, 0) }

        override suspend fun snapshotPreferences(): BackupPreferences = snapshotHandler()
        override suspend fun applyPreferences(preferences: BackupPreferences) = applyHandler(preferences)
        override suspend fun restoreDatabase(
            payload: BackupPayload,
            mode: BackupRestoreMode
        ): BackupRepository.RestoreCounts {
            dbRestoreCalls++
            return dbHandler(payload, mode)
        }
    }

    @Test
    fun importBackupJsonWithStore_successSanitizesPrefsAndRestoresDb() = runBlocking {
        val store = FakeBackupStoreAdapter()
        val json = BackupCodec.encodePayload(
            BackupPayload(
                schemaVersion = 1,
                exportedAt = 1_760_000_000_000L,
                preferences = BackupPreferences(focusMinutes = 999, skipVipPreview = false)
            )
        )

        val result = BackupRepository.importBackupJsonWithStore(
            rawJson = json,
            mode = BackupRestoreMode.MERGE_DEDUPLICATE,
            store = store
        )

        assertTrue(result.isSuccess)
        assertEquals(1, store.appliedPrefs.size)
        assertEquals(180, store.currentPrefs.focusMinutes)
        assertFalse(store.currentPrefs.skipVipPreview)
        assertEquals(1, store.dbRestoreCalls)
        assertTrue(result.getOrThrow().restoredPreferences)
    }

    @Test
    fun importBackupJsonWithStore_prefsFailureLeavesDatabaseUntouched() = runBlocking {
        val store = FakeBackupStoreAdapter()
        store.applyHandler = { throw IllegalStateException("DataStore 磁盘写入失败") }
        val json = BackupCodec.encodePayload(
            BackupPayload(schemaVersion = 1, exportedAt = 1_760_000_000_000L)
        )

        val result = BackupRepository.importBackupJsonWithStore(
            rawJson = json,
            mode = BackupRestoreMode.REPLACE_ALL,
            store = store
        )

        assertTrue(result.isFailure)
        assertEquals(0, store.dbRestoreCalls)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("应准确报告数据库未被修改: $message", message.contains("数据库未被修改"))
        assertFalse("不应伪报数据库已回滚: $message", message.contains("数据库已回滚"))
    }

    @Test
    fun importBackupJsonWithStore_dbFailureRollsBackPrefsSnapshot() = runBlocking {
        val original = BackupPreferences(focusMinutes = 35, defaultMusicSource = MusicSourceType.LOCAL.name)
        val store = FakeBackupStoreAdapter(currentPrefs = original)
        store.dbHandler = { _, _ -> throw IllegalStateException("SQLite 约束冲突") }
        val json = BackupCodec.encodePayload(
            BackupPayload(
                schemaVersion = 1,
                exportedAt = 1_760_000_000_000L,
                preferences = BackupPreferences(focusMinutes = 50, defaultMusicSource = MusicSourceType.NETEASE.name)
            )
        )

        val result = BackupRepository.importBackupJsonWithStore(
            rawJson = json,
            mode = BackupRestoreMode.REPLACE_ALL,
            store = store
        )

        assertTrue(result.isFailure)
        assertEquals(2, store.appliedPrefs.size)
        assertEquals(35, store.currentPrefs.focusMinutes)
        assertEquals(MusicSourceType.LOCAL.name, store.currentPrefs.defaultMusicSource)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("数据库与偏好设置均已回滚"))
    }

    @Test
    fun importBackupJsonWithStore_dbFailurePlusRollbackFailureReportsBoth() = runBlocking {
        val original = BackupPreferences(focusMinutes = 35)
        val store = FakeBackupStoreAdapter(currentPrefs = original)
        var applyAttempts = 0
        store.applyHandler = { prefs ->
            applyAttempts++
            if (applyAttempts == 2) throw IllegalStateException("回滚写入异常")
            store.appliedPrefs += prefs
            store.currentPrefs = prefs
        }
        store.dbHandler = { _, _ -> throw IllegalStateException("SQLite IO 错误") }
        val json = BackupCodec.encodePayload(
            BackupPayload(schemaVersion = 1, exportedAt = 1_760_000_000_000L)
        )

        val result = BackupRepository.importBackupJsonWithStore(
            rawJson = json,
            mode = BackupRestoreMode.REPLACE_ALL,
            store = store
        )

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()!!
        assertTrue(error.message.orEmpty().contains("数据库已回滚，但偏好设置回滚失败"))
        val suppressed = error.cause?.suppressed.orEmpty()
        assertEquals(1, suppressed.size)
        assertEquals("回滚写入异常", suppressed.single().message)
    }

    @Test
    fun importBackupJsonWithStore_cancellationRollsBackPrefsAndRethrows() = runBlocking {
        val original = BackupPreferences(focusMinutes = 25)
        val store = FakeBackupStoreAdapter(currentPrefs = original)
        store.dbHandler = { _, _ -> throw CancellationException("restore cancelled") }
        val json = BackupCodec.encodePayload(
            BackupPayload(
                schemaVersion = 1,
                exportedAt = 1_760_000_000_000L,
                preferences = BackupPreferences(focusMinutes = 60)
            )
        )

        var caught: CancellationException? = null
        try {
            BackupRepository.importBackupJsonWithStore(
                rawJson = json,
                mode = BackupRestoreMode.REPLACE_ALL,
                store = store
            )
        } catch (e: CancellationException) {
            caught = e
        }

        assertEquals("restore cancelled", caught?.message)
        assertEquals(2, store.appliedPrefs.size)
        assertEquals(25, store.currentPrefs.focusMinutes)
    }

    @Test
    fun decodeLegacyV1BackupTask_populatesSafeRecurringAndOrderingDefaults() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1760000000000,
              "appVersionName": "1.0.0",
              "tasks": [
                {
                  "id": 7,
                  "title": "旧版任务",
                  "subjectTag": "英语",
                  "estimatedPomodoros": 2,
                  "completedPomodoros": 1,
                  "isCompleted": false,
                  "createdAt": 1759990000000
                }
              ]
            }
        """.trimIndent()

        val decoded = BackupCodec.decodeAndValidatePayload(legacyJson).getOrThrow()
        val task = decoded.tasks.single()
        assertEquals("旧版任务", task.title)
        assertEquals(TaskRepeatRule.NONE.name, task.repeatRule)
        assertEquals(0, task.repeatDaysMask)
        assertNull(task.lastResetEpochDay)
        assertFalse(task.isPinned)
        assertEquals(0, task.sortOrder)
    }

    @Test
    fun backupPayload_includesQuickNotesAndCountdownsWithV1CompatAndExcludesScratchpad() {
        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = 1_760_000_000_000L,
            appVersionName = "1.3.0",
            quickNotes = listOf(
                BackupQuickNote(
                    content = "复盘概率论大数定律例题",
                    convertedToTask = true,
                    createdAt = 1_759_990_000_000L,
                    updatedAt = 1_759_991_000_000L
                )
            ),
            countdownEvents = listOf(
                BackupCountdownEvent(
                    title = "研究生初试",
                    targetEpochDay = 20_800L,
                    tag = "考试",
                    isFocus = true,
                    createdAt = 1_759_980_000_000L,
                    updatedAt = 1_759_985_000_000L
                )
            ),
            preferences = BackupPreferences(showFocusCountdownPill = false)
        )

        val encoded = BackupCodec.encodePayload(payload)
        val lowered = encoded.lowercase()
        assertFalse("Scratchpad stroke data must never enter sanitized backup", lowered.contains("scratchpad"))
        assertFalse("Scratchpad strokes must never enter sanitized backup", lowered.contains("strokes"))

        val decoded = BackupCodec.decodeAndValidatePayload(encoded).getOrThrow()
        assertEquals(payload, decoded)
        assertFalse(decoded.preferences.showFocusCountdownPill)

        // 旧版 v1 JSON 缺少 quickNotes / countdownEvents / showFocusCountdownPill 时安全补默认
        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "exportedAt": 1760000000000,
              "appVersionName": "1.2.0",
              "preferences": { "focusMinutes": 30 }
            }
        """.trimIndent()
        val legacyDecoded = BackupCodec.decodeAndValidatePayload(legacyV1Json).getOrThrow()
        assertTrue(legacyDecoded.quickNotes.isEmpty())
        assertTrue(legacyDecoded.countdownEvents.isEmpty())
        assertTrue(legacyDecoded.preferences.showFocusCountdownPill)
    }
}
