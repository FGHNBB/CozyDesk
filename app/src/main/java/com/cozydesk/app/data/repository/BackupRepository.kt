package com.cozydesk.app.data.repository

import androidx.room.withTransaction
import com.cozydesk.app.data.local.CozyDeskDatabase
import com.cozydesk.app.data.local.entity.CountdownEventEntity
import com.cozydesk.app.data.local.entity.DailyCheckInEntity
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.data.local.entity.QuickNoteEntity
import com.cozydesk.app.data.local.entity.TaskEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.data.local.entity.toEntity
import com.cozydesk.app.domain.model.BackupCountdownEvent
import com.cozydesk.app.domain.model.BackupFocusSession
import com.cozydesk.app.domain.model.BackupPayload
import com.cozydesk.app.domain.model.BackupPreferences
import com.cozydesk.app.domain.model.BackupQuickNote
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupRestoreResult
import com.cozydesk.app.domain.model.BackupTask
import com.cozydesk.app.domain.model.BreakAudioBehavior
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
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * 本地 JSON 备份编解码与脱敏映射工具（纯 JVM 可测）。
 */
object BackupCodec {

    val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val builtInSceneIds: Set<String> = DeskScene.builtInScenes.map { it.id }.toSet()

    /**
     * 仅允许 4 个内置场景 ID；自定义壁纸或未知 ID 自动回退为对应亮/暗内置场景 ID。
     */
    fun sanitizeBuiltInSceneId(selectedSceneId: String?, isNightMode: Boolean): String {
        val candidate = selectedSceneId?.trim()
        return if (candidate != null && candidate in builtInSceneIds) {
            candidate
        } else {
            if (isNightMode) DeskScene.RAINY_LAMP.id else DeskScene.AFTERNOON_SUN.id
        }
    }

    /**
     * 统一清洗与钳位全部非敏感可备份偏好字段（导出与恢复共用唯一权威映射）。
     * 仅允许 4 个内置场景 ID；自定义壁纸或未知 ID 自动回退为对应亮/暗内置场景 ID。
     */
    fun sanitizeBackupPreferences(backup: BackupPreferences): BackupPreferences {
        val safeSceneId = sanitizeBuiltInSceneId(backup.selectedSceneId, backup.isNightMode)
        val safeScene = DeskScene.fromId(safeSceneId, fallbackIsNight = backup.isNightMode)
        val safeLyric = LyricStyleConfig(
            enabled = backup.lyricEnabled,
            showBilingual = backup.lyricShowBilingual,
            fontSizeSp = backup.lyricFontSizeSp,
            fontFamily = LyricFontFamily.fromName(backup.lyricFontFamily),
            colorPreset = LyricColorPreset.fromName(backup.lyricColorPreset),
            fontWeight = LyricFontWeight.fromName(backup.lyricFontWeight),
            alpha = backup.lyricAlpha
        ).sanitized()

        return BackupPreferences(
            isNightMode = safeScene.defaultIsNight,
            selectedSceneId = safeScene.id,
            keepScreenOn = backup.keepScreenOn,
            staticBackgroundPowerSave = backup.staticBackgroundPowerSave,
            focusMinutes = backup.focusMinutes.coerceIn(1, 180),
            shortBreakMinutes = backup.shortBreakMinutes.coerceIn(1, 60),
            longBreakMinutes = backup.longBreakMinutes.coerceIn(1, 90),
            enableSoundAlert = backup.enableSoundAlert,
            enableVibration = backup.enableVibration,
            isNavRailCollapsed = backup.isNavRailCollapsed,
            isMusicDrawerOpen = backup.isMusicDrawerOpen,
            musicVolume = sanitizeUnitFloat(backup.musicVolume, fallback = 0.8f),
            whiteNoiseMasterVolume = sanitizeUnitFloat(backup.whiteNoiseMasterVolume, fallback = 0.7f),
            enabledWhiteNoises = sanitizeWhiteNoiseIds(backup.enabledWhiteNoises),
            whiteNoiseVolumes = sanitizeWhiteNoiseVolumes(backup.whiteNoiseVolumes),
            neteaseQualityLevel = NeteaseQualityLevel.fromApiValue(backup.neteaseQualityLevel).apiValue,
            skipVipPreview = backup.skipVipPreview,
            defaultMusicSource = MusicSourceType.fromName(backup.defaultMusicSource).name,
            lyricEnabled = safeLyric.enabled,
            lyricShowBilingual = safeLyric.showBilingual,
            lyricFontSizeSp = safeLyric.fontSizeSp,
            lyricFontFamily = safeLyric.fontFamily.name,
            lyricColorPreset = safeLyric.colorPreset.name,
            lyricFontWeight = safeLyric.fontWeight.name,
            lyricAlpha = safeLyric.alpha,
            whiteNoisePresets = WhiteNoisePresetSlot.sanitizeList(backup.whiteNoisePresets),
            activeWhiteNoisePresetSlot = backup.activeWhiteNoisePresetSlot
                ?.takeIf { it in 0 until WhiteNoisePresetSlot.SLOT_COUNT },
            lastWhiteNoiseToggleSnapshot = backup.lastWhiteNoiseToggleSnapshot?.sanitized(),
            autoStartWhiteNoiseOnFocus = backup.autoStartWhiteNoiseOnFocus,
            autoResumeMusicOnFocus = backup.autoResumeMusicOnFocus,
            breakAudioBehavior = BreakAudioBehavior.fromName(backup.breakAudioBehavior).name,
            breakDuckVolumeRatio = BreakAudioBehavior.sanitizeDuckVolumeRatio(backup.breakDuckVolumeRatio),
            autoStartBreakAfterFocus = backup.autoStartBreakAfterFocus,
            autoStartNextFocusAfterBreak = backup.autoStartNextFocusAfterBreak,
            showFocusCountdownPill = backup.showFocusCountdownPill,
            dailyFocusGoalMinutes = FocusGoalPolicy.clampDailyGoalMinutes(backup.dailyFocusGoalMinutes),
            weeklyFocusGoalMinutes = FocusGoalPolicy.clampWeeklyGoalMinutes(backup.weeklyFocusGoalMinutes)
        )
    }

    /**
     * 仅提取非敏感用户偏好字段，严格排除 Cookie、账号信息、壁纸路径/暗角/深色设置、当前任务 ID 与 SAF 目录凭证。
     */
    fun toBackupPreferences(prefs: UserPreferences): BackupPreferences {
        val effectiveNight = prefs.themeMode == ThemeMode.NIGHT
        return sanitizeBackupPreferences(
            BackupPreferences(
                isNightMode = effectiveNight,
                selectedSceneId = prefs.selectedSceneId,
                keepScreenOn = prefs.keepScreenOn,
                staticBackgroundPowerSave = prefs.staticBackgroundPowerSave,
                focusMinutes = prefs.focusMinutes,
                shortBreakMinutes = prefs.shortBreakMinutes,
                longBreakMinutes = prefs.longBreakMinutes,
                enableSoundAlert = prefs.enableSoundAlert,
                enableVibration = prefs.enableVibration,
                isNavRailCollapsed = prefs.isNavRailCollapsed,
                isMusicDrawerOpen = prefs.isMusicDrawerOpen,
                musicVolume = prefs.musicVolume,
                whiteNoiseMasterVolume = prefs.whiteNoiseMasterVolume,
                enabledWhiteNoises = prefs.enabledWhiteNoises,
                whiteNoiseVolumes = prefs.whiteNoiseVolumes,
                neteaseQualityLevel = prefs.neteaseQualityLevel,
                skipVipPreview = prefs.skipVipPreview,
                defaultMusicSource = prefs.defaultMusicSource.name,
                lyricEnabled = prefs.lyricStyle.enabled,
                lyricShowBilingual = prefs.lyricStyle.showBilingual,
                lyricFontSizeSp = prefs.lyricStyle.fontSizeSp,
                lyricFontFamily = prefs.lyricStyle.fontFamily.name,
                lyricColorPreset = prefs.lyricStyle.colorPreset.name,
                lyricFontWeight = prefs.lyricStyle.fontWeight.name,
                lyricAlpha = prefs.lyricStyle.alpha,
                whiteNoisePresets = prefs.whiteNoisePresets,
                activeWhiteNoisePresetSlot = prefs.activeWhiteNoisePresetSlot,
                lastWhiteNoiseToggleSnapshot = prefs.lastWhiteNoiseToggleSnapshot,
                autoStartWhiteNoiseOnFocus = prefs.autoStartWhiteNoiseOnFocus,
                autoResumeMusicOnFocus = prefs.autoResumeMusicOnFocus,
                breakAudioBehavior = prefs.breakAudioBehavior.name,
                breakDuckVolumeRatio = prefs.breakDuckVolumeRatio,
                autoStartBreakAfterFocus = prefs.autoStartBreakAfterFocus,
                autoStartNextFocusAfterBreak = prefs.autoStartNextFocusAfterBreak,
                showFocusCountdownPill = prefs.showFocusCountdownPill,
                dailyFocusGoalMinutes = prefs.dailyFocusGoalMinutes,
                weeklyFocusGoalMinutes = prefs.weeklyFocusGoalMinutes
            )
        )
    }

    fun sanitizeUnitFloat(value: Float, fallback: Float): Float =
        if (value.isFinite()) value.coerceIn(0f, 1f) else fallback

    fun sanitizeWhiteNoiseIds(ids: Set<String>): Set<String> =
        ids.asSequence()
            .map { it.trim() }
            .filter { WhiteNoiseId.fromId(it) != null }
            .toSet()

    fun sanitizeWhiteNoiseVolumes(volumes: Map<String, Float>): Map<String, Float> =
        buildMap {
            for ((rawKey, rawVolume) in volumes) {
                val id = rawKey.trim()
                if (WhiteNoiseId.fromId(id) != null && rawVolume.isFinite()) {
                    put(id, rawVolume.coerceIn(0f, 1f))
                }
            }
        }

    fun encodePayload(payload: BackupPayload): String = json.encodeToString(payload)

    fun decodeAndValidatePayload(rawJson: String): Result<BackupPayload> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("备份文件内容为空，无法导入"))
        }
        val payload = try {
            json.decodeFromString<BackupPayload>(rawJson)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("备份文件格式无效，无法解析 JSON 内容：${e.message ?: "未知错误"}", e)
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("备份文件内容格式错误：${e.message ?: "未知错误"}", e)
            )
        }

        if (payload.schemaVersion !in 1..BackupPayload.CURRENT_SCHEMA_VERSION) {
            return Result.failure(
                IllegalArgumentException(
                    "不支持的备份版本（schemaVersion=${payload.schemaVersion}），当前仅支持 1..${BackupPayload.CURRENT_SCHEMA_VERSION}"
                )
            )
        }
        return Result.success(payload)
    }
}

/**
 * 本地脱敏 JSON 备份导出与原子恢复仓库。
 */
class BackupRepository(
    private val database: CozyDeskDatabase,
    private val userPreferencesRepository: UserPreferencesRepository
) {

    fun encodePayload(payload: BackupPayload): String = BackupCodec.encodePayload(payload)

    fun decodeAndValidatePayload(rawJson: String): Result<BackupPayload> =
        BackupCodec.decodeAndValidatePayload(rawJson)

    suspend fun exportBackupJson(
        appVersionName: String,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val tasks = database.taskDao().getAllTasksOnce()
        val sessions = database.focusSessionDao().getAllSessions()
        val checkIns = database.dailyCheckInDao().getAllDesc()
        val quickNotes = database.quickNoteDao().getAllOnce()
        val countdownEvents = database.countdownEventDao().getAllOnce()
        val prefs = userPreferencesRepository.preferencesFlow.first()

        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = nowMs,
            appVersionName = appVersionName,
            tasks = tasks.map { task ->
                BackupTask(
                    id = task.id,
                    title = task.title,
                    subjectTag = task.subjectTag,
                    estimatedPomodoros = task.estimatedPomodoros,
                    completedPomodoros = task.completedPomodoros,
                    isCompleted = task.isCompleted,
                    createdAt = task.createdAt,
                    completedAt = task.completedAt,
                    repeatRule = TaskRepeatRule.fromName(task.repeatRule).name,
                    repeatDaysMask = TaskRecurrencePolicy.sanitizeMask(task.repeatDaysMask),
                    lastResetEpochDay = task.lastResetEpochDay,
                    isPinned = task.isPinned,
                    sortOrder = task.sortOrder
                )
            },
            focusSessions = sessions.map { session ->
                BackupFocusSession(
                    taskId = session.taskId,
                    mode = session.mode,
                    durationSeconds = session.durationSeconds,
                    completedAt = session.completedAt
                )
            },
            dailyCheckIns = checkIns.map { it.toDomain() },
            quickNotes = quickNotes.map { note ->
                BackupQuickNote(
                    content = note.content,
                    convertedToTask = note.convertedToTask,
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt
                )
            },
            countdownEvents = countdownEvents.map { event ->
                BackupCountdownEvent(
                    title = event.title,
                    targetEpochDay = event.targetEpochDay,
                    tag = event.tag,
                    isFocus = event.isFocus,
                    createdAt = event.createdAt,
                    updatedAt = event.updatedAt
                )
            },
            preferences = BackupCodec.toBackupPreferences(prefs)
        )
        return encodePayload(payload)
    }

    suspend fun importBackupJson(
        rawJson: String,
        mode: BackupRestoreMode
    ): Result<BackupRestoreResult> = importBackupJsonWithStore(
        rawJson = rawJson,
        mode = mode,
        store = RoomBackupStoreAdapter(
            database = database,
            userPreferencesRepository = userPreferencesRepository,
            replaceAll = ::restoreReplaceAll,
            mergeDeduplicate = ::restoreMergeDeduplicate
        )
    )

    private suspend fun restoreReplaceAll(payload: BackupPayload): RestoreCounts {
        val taskDao = database.taskDao()
        val sessionDao = database.focusSessionDao()
        val checkInDao = database.dailyCheckInDao()
        val quickNoteDao = database.quickNoteDao()
        val countdownEventDao = database.countdownEventDao()

        taskDao.deleteAllTasks()
        sessionDao.deleteAll()
        checkInDao.deleteAll()
        quickNoteDao.deleteAll()
        countdownEventDao.deleteAll()

        val taskIdMap = mutableMapOf<Long, Long>()
        var importedTasks = 0
        for (backupTask in payload.tasks) {
            val cleanTitle = backupTask.title.trim()
            if (cleanTitle.isEmpty()) continue
            val newId = taskDao.insertTask(backupTask.toNewEntity(cleanTitle))
            if (backupTask.id > 0L) {
                taskIdMap[backupTask.id] = newId
            }
            importedTasks++
        }

        val sessionsToInsert = payload.focusSessions.mapNotNull { session ->
            if (session.durationSeconds <= 0) return@mapNotNull null
            FocusSessionEntity(
                id = 0L,
                taskId = session.taskId?.let { taskIdMap[it] },
                mode = normalizeSessionMode(session.mode),
                durationSeconds = session.durationSeconds,
                completedAt = session.completedAt
            )
        }
        if (sessionsToInsert.isNotEmpty()) {
            sessionDao.insertAll(sessionsToInsert)
        }

        val (dedupedCheckIns, intraSkipped) = deduplicateCheckInsByLatest(payload.dailyCheckIns)
        if (dedupedCheckIns.isNotEmpty()) {
            checkInDao.upsertAll(dedupedCheckIns.values.map { it.toEntity() })
        }

        val notesToInsert = payload.quickNotes.mapNotNull { note ->
            val clean = note.content.trim()
            if (clean.isEmpty()) return@mapNotNull null
            QuickNoteEntity(
                id = 0L,
                content = clean,
                convertedToTask = note.convertedToTask,
                createdAt = note.createdAt,
                updatedAt = note.updatedAt
            )
        }
        if (notesToInsert.isNotEmpty()) {
            quickNoteDao.insertAll(notesToInsert)
        }

        var assignedFocus = false
        val countdownsToInsert = payload.countdownEvents.mapNotNull { event ->
            val cleanTitle = event.title.trim()
            if (cleanTitle.isEmpty()) return@mapNotNull null
            val isFocus = if (event.isFocus && !assignedFocus) {
                assignedFocus = true
                true
            } else {
                false
            }
            CountdownEventEntity(
                id = 0L,
                title = cleanTitle,
                targetEpochDay = event.targetEpochDay,
                tag = event.tag?.trim()?.takeIf { it.isNotEmpty() },
                isFocus = isFocus,
                createdAt = event.createdAt,
                updatedAt = event.updatedAt
            )
        }
        if (countdownsToInsert.isNotEmpty()) {
            countdownEventDao.insertAll(countdownsToInsert)
        }

        return RestoreCounts(
            importedTaskCount = importedTasks,
            importedSessionCount = sessionsToInsert.size,
            importedCheckInCount = dedupedCheckIns.size,
            importedQuickNoteCount = notesToInsert.size,
            importedCountdownCount = countdownsToInsert.size,
            skippedDuplicateCount = intraSkipped
        )
    }

    private suspend fun restoreMergeDeduplicate(payload: BackupPayload): RestoreCounts {
        val taskDao = database.taskDao()
        val sessionDao = database.focusSessionDao()
        val checkInDao = database.dailyCheckInDao()
        val quickNoteDao = database.quickNoteDao()
        val countdownEventDao = database.countdownEventDao()

        val existingTasks = taskDao.getAllTasksOnce()
        val existingSessions = sessionDao.getAllSessions()
        val existingCheckIns = checkInDao.getAllDesc()
        val existingNotes = quickNoteDao.getAllOnce()
        val existingCountdowns = countdownEventDao.getAllOnce()

        val existingTaskIdByKey = mutableMapOf<TaskDedupeKey, Long>()
        for (task in existingTasks) {
            existingTaskIdByKey.putIfAbsent(
                TaskDedupeKey(task.title.trim(), task.createdAt),
                task.id
            )
        }

        val backupTaskIdToLocalId = mutableMapOf<Long, Long>()
        var importedTasks = 0
        var skippedDuplicates = 0

        for (backupTask in payload.tasks) {
            val cleanTitle = backupTask.title.trim()
            if (cleanTitle.isEmpty()) continue
            val key = TaskDedupeKey(cleanTitle, backupTask.createdAt)
            val existingId = existingTaskIdByKey[key]
            if (existingId != null) {
                skippedDuplicates++
                if (backupTask.id > 0L) {
                    backupTaskIdToLocalId[backupTask.id] = existingId
                }
            } else {
                val newId = taskDao.insertTask(backupTask.toNewEntity(cleanTitle))
                existingTaskIdByKey[key] = newId
                if (backupTask.id > 0L) {
                    backupTaskIdToLocalId[backupTask.id] = newId
                }
                importedTasks++
            }
        }

        val seenSessionKeys = existingSessions
            .map { SessionDedupeKey(normalizeSessionMode(it.mode), it.durationSeconds, it.completedAt) }
            .toMutableSet()
        val sessionsToInsert = mutableListOf<FocusSessionEntity>()

        for (session in payload.focusSessions) {
            if (session.durationSeconds <= 0) continue
            val normalizedMode = normalizeSessionMode(session.mode)
            val key = SessionDedupeKey(normalizedMode, session.durationSeconds, session.completedAt)
            if (!seenSessionKeys.add(key)) {
                skippedDuplicates++
            } else {
                sessionsToInsert.add(
                    FocusSessionEntity(
                        id = 0L,
                        taskId = session.taskId?.let { backupTaskIdToLocalId[it] },
                        mode = normalizedMode,
                        durationSeconds = session.durationSeconds,
                        completedAt = session.completedAt
                    )
                )
            }
        }
        if (sessionsToInsert.isNotEmpty()) {
            sessionDao.insertAll(sessionsToInsert)
        }

        val (dedupedIncomingCheckIns, intraSkipped) = deduplicateCheckInsByLatest(payload.dailyCheckIns)
        skippedDuplicates += intraSkipped

        val existingCheckInMap = existingCheckIns.associateBy { it.dateEpochDay }
        val checkInsToUpsert = mutableListOf<DailyCheckInEntity>()
        var importedCheckIns = 0

        for ((epochDay, incoming) in dedupedIncomingCheckIns) {
            val existing = existingCheckInMap[epochDay]
            if (existing == null || incoming.updatedAt > existing.updatedAt) {
                checkInsToUpsert.add(incoming.toEntity())
                importedCheckIns++
            } else {
                skippedDuplicates++
            }
        }
        if (checkInsToUpsert.isNotEmpty()) {
            checkInDao.upsertAll(checkInsToUpsert)
        }

        val seenNoteKeys = existingNotes
            .map { NoteDedupeKey(it.content.trim(), it.createdAt) }
            .toMutableSet()
        val notesToInsert = mutableListOf<QuickNoteEntity>()
        for (note in payload.quickNotes) {
            val clean = note.content.trim()
            if (clean.isEmpty()) continue
            val key = NoteDedupeKey(clean, note.createdAt)
            if (!seenNoteKeys.add(key)) {
                skippedDuplicates++
            } else {
                notesToInsert.add(
                    QuickNoteEntity(
                        id = 0L,
                        content = clean,
                        convertedToTask = note.convertedToTask,
                        createdAt = note.createdAt,
                        updatedAt = note.updatedAt
                    )
                )
            }
        }
        if (notesToInsert.isNotEmpty()) {
            quickNoteDao.insertAll(notesToInsert)
        }

        val seenCountdownKeys = existingCountdowns
            .map { CountdownDedupeKey(it.title.trim(), it.targetEpochDay) }
            .toMutableSet()
        var hasExistingFocus = existingCountdowns.any { it.isFocus }
        val countdownsToInsert = mutableListOf<CountdownEventEntity>()
        for (event in payload.countdownEvents) {
            val cleanTitle = event.title.trim()
            if (cleanTitle.isEmpty()) continue
            val key = CountdownDedupeKey(cleanTitle, event.targetEpochDay)
            if (!seenCountdownKeys.add(key)) {
                skippedDuplicates++
            } else {
                val isFocus = if (event.isFocus && !hasExistingFocus) {
                    hasExistingFocus = true
                    true
                } else {
                    false
                }
                countdownsToInsert.add(
                    CountdownEventEntity(
                        id = 0L,
                        title = cleanTitle,
                        targetEpochDay = event.targetEpochDay,
                        tag = event.tag?.trim()?.takeIf { it.isNotEmpty() },
                        isFocus = isFocus,
                        createdAt = event.createdAt,
                        updatedAt = event.updatedAt
                    )
                )
            }
        }
        if (countdownsToInsert.isNotEmpty()) {
            countdownEventDao.insertAll(countdownsToInsert)
        }

        return RestoreCounts(
            importedTaskCount = importedTasks,
            importedSessionCount = sessionsToInsert.size,
            importedCheckInCount = importedCheckIns,
            importedQuickNoteCount = notesToInsert.size,
            importedCountdownCount = countdownsToInsert.size,
            skippedDuplicateCount = skippedDuplicates
        )
    }

    private fun BackupTask.toNewEntity(cleanTitle: String): TaskEntity = TaskEntity(
        id = 0L,
        title = cleanTitle,
        subjectTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() },
        estimatedPomodoros = estimatedPomodoros.coerceIn(1, 8),
        completedPomodoros = completedPomodoros.coerceAtLeast(0),
        isCompleted = isCompleted,
        createdAt = createdAt,
        completedAt = completedAt,
        repeatRule = TaskRepeatRule.fromName(repeatRule).name,
        repeatDaysMask = TaskRecurrencePolicy.sanitizeMask(repeatDaysMask),
        lastResetEpochDay = lastResetEpochDay,
        isPinned = isPinned,
        sortOrder = sortOrder
    )

    private fun normalizeSessionMode(rawMode: String): String =
        when (rawMode.trim().uppercase(Locale.ROOT)) {
            "STOPWATCH" -> "STOPWATCH"
            else -> "FOCUS"
        }

    private fun deduplicateCheckInsByLatest(
        checkIns: List<DailyCheckIn>
    ): Pair<Map<Long, DailyCheckIn>, Int> {
        val result = linkedMapOf<Long, DailyCheckIn>()
        var dropped = 0
        for (item in checkIns) {
            val existing = result[item.dateEpochDay]
            if (existing == null) {
                result[item.dateEpochDay] = item
            } else {
                dropped++
                if (item.updatedAt >= existing.updatedAt) {
                    result[item.dateEpochDay] = item
                }
            }
        }
        return result to dropped
    }

    private data class TaskDedupeKey(
        val title: String,
        val createdAt: Long
    )

    private data class SessionDedupeKey(
        val mode: String,
        val durationSeconds: Int,
        val completedAt: Long
    )

    private data class NoteDedupeKey(
        val content: String,
        val createdAt: Long
    )

    private data class CountdownDedupeKey(
        val title: String,
        val targetEpochDay: Long
    )

    internal data class RestoreCounts(
        val importedTaskCount: Int,
        val importedSessionCount: Int,
        val importedCheckInCount: Int,
        val importedQuickNoteCount: Int = 0,
        val importedCountdownCount: Int = 0,
        val skippedDuplicateCount: Int = 0
    )

    internal interface BackupStoreAdapter {
        suspend fun snapshotPreferences(): BackupPreferences
        suspend fun applyPreferences(preferences: BackupPreferences)
        suspend fun restoreDatabase(payload: BackupPayload, mode: BackupRestoreMode): RestoreCounts
    }

    private class RoomBackupStoreAdapter(
        private val database: CozyDeskDatabase,
        private val userPreferencesRepository: UserPreferencesRepository,
        private val replaceAll: suspend (BackupPayload) -> RestoreCounts,
        private val mergeDeduplicate: suspend (BackupPayload) -> RestoreCounts
    ) : BackupStoreAdapter {
        override suspend fun snapshotPreferences(): BackupPreferences =
            userPreferencesRepository.snapshotBackupPreferences()

        override suspend fun applyPreferences(preferences: BackupPreferences) {
            userPreferencesRepository.applyBackupPreferences(preferences)
        }

        override suspend fun restoreDatabase(
            payload: BackupPayload,
            mode: BackupRestoreMode
        ): RestoreCounts = database.withTransaction {
            when (mode) {
                BackupRestoreMode.REPLACE_ALL -> replaceAll(payload)
                BackupRestoreMode.MERGE_DEDUPLICATE -> mergeDeduplicate(payload)
            }
        }
    }

    companion object {
        /**
         * 跨存储原子恢复协议（纯 JVM 可测）：
         * 1. 先抓取当前非敏感偏好快照；
         * 2. 再原子写入清洗后的非敏感偏好（若失败则数据库完全未被修改）；
         * 3. 最后执行 Room 事务恢复；若失败或取消，在 `NonCancellable` 中回滚偏好快照并准确报告结果。
         */
        internal suspend fun importBackupJsonWithStore(
            rawJson: String,
            mode: BackupRestoreMode,
            store: BackupStoreAdapter
        ): Result<BackupRestoreResult> {
            val payload = BackupCodec.decodeAndValidatePayload(rawJson).getOrElse {
                return Result.failure(it)
            }
            val sanitizedPrefs = BackupCodec.sanitizeBackupPreferences(payload.preferences)

            val prefSnapshot = try {
                store.snapshotPreferences()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Result.failure(
                    IllegalStateException(
                        "读取当前偏好快照失败，数据库与偏好设置未被修改：${e.message ?: "未知错误"}",
                        e
                    )
                )
            }

            try {
                store.applyPreferences(sanitizedPrefs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Result.failure(
                    IllegalStateException(
                        "恢复偏好设置失败，数据库未被修改：${e.message ?: "未知错误"}",
                        e
                    )
                )
            }

            val stats = try {
                store.restoreDatabase(payload, mode)
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    runCatching { store.applyPreferences(prefSnapshot) }
                }
                throw e
            } catch (e: Exception) {
                val rollbackError = withContext(NonCancellable) {
                    runCatching { store.applyPreferences(prefSnapshot) }.exceptionOrNull()
                }
                return if (rollbackError == null) {
                    Result.failure(
                        IllegalStateException(
                            "恢复备份失败，数据库与偏好设置均已回滚：${e.message ?: "未知错误"}",
                            e
                        )
                    )
                } else {
                    e.addSuppressed(rollbackError)
                    Result.failure(
                        IllegalStateException(
                            "恢复备份失败，数据库已回滚，但偏好设置回滚失败（${rollbackError.message ?: "未知错误"}）：${e.message ?: "未知错误"}",
                            e
                        )
                    )
                }
            }

            val summary = buildString {
                append("已通过")
                append(mode.label)
                append("导入 ")
                append(stats.importedTaskCount)
                append(" 条任务、")
                append(stats.importedSessionCount)
                append(" 条专注记录、")
                append(stats.importedCheckInCount)
                append(" 条打卡记录")
                if (stats.importedQuickNoteCount > 0) {
                    append("、")
                    append(stats.importedQuickNoteCount)
                    append(" 条灵感便签")
                }
                if (stats.importedCountdownCount > 0) {
                    append("、")
                    append(stats.importedCountdownCount)
                    append(" 条倒数日")
                }
                if (stats.skippedDuplicateCount > 0) {
                    append("，跳过 ")
                    append(stats.skippedDuplicateCount)
                    append(" 条重复或较旧记录")
                }
                append("，并已恢复非敏感偏好设置。")
            }

            return Result.success(
                BackupRestoreResult(
                    mode = mode,
                    importedTaskCount = stats.importedTaskCount,
                    importedSessionCount = stats.importedSessionCount,
                    importedCheckInCount = stats.importedCheckInCount,
                    importedQuickNoteCount = stats.importedQuickNoteCount,
                    importedCountdownCount = stats.importedCountdownCount,
                    skippedDuplicateCount = stats.skippedDuplicateCount,
                    restoredPreferences = true,
                    summaryMessage = summary
                )
            )
        }
    }
}
