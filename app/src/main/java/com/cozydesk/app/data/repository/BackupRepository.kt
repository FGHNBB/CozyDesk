package com.cozydesk.app.data.repository

import androidx.room.withTransaction
import com.cozydesk.app.data.local.CozyDeskDatabase
import com.cozydesk.app.data.local.entity.DailyCheckInEntity
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.data.local.entity.TaskEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.data.local.entity.toEntity
import com.cozydesk.app.domain.model.BackupFocusSession
import com.cozydesk.app.domain.model.BackupPayload
import com.cozydesk.app.domain.model.BackupPreferences
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupRestoreResult
import com.cozydesk.app.domain.model.BackupTask
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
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
     * 仅提取 15 个非敏感用户偏好字段，严格排除 Cookie、账号信息、壁纸路径与 SAF 目录凭证。
     */
    fun toBackupPreferences(prefs: UserPreferences): BackupPreferences {
        val effectiveNight = prefs.themeMode == ThemeMode.NIGHT
        val safeSceneId = sanitizeBuiltInSceneId(prefs.selectedSceneId, effectiveNight)
        val safeScene = DeskScene.fromId(safeSceneId, fallbackIsNight = effectiveNight)
        return BackupPreferences(
            isNightMode = safeScene.defaultIsNight,
            selectedSceneId = safeScene.id,
            keepScreenOn = prefs.keepScreenOn,
            staticBackgroundPowerSave = prefs.staticBackgroundPowerSave,
            focusMinutes = prefs.focusMinutes.coerceIn(1, 180),
            shortBreakMinutes = prefs.shortBreakMinutes.coerceIn(1, 60),
            longBreakMinutes = prefs.longBreakMinutes.coerceIn(1, 90),
            enableSoundAlert = prefs.enableSoundAlert,
            enableVibration = prefs.enableVibration,
            isNavRailCollapsed = prefs.isNavRailCollapsed,
            isMusicDrawerOpen = prefs.isMusicDrawerOpen,
            musicVolume = sanitizeUnitFloat(prefs.musicVolume, fallback = 0.8f),
            whiteNoiseMasterVolume = sanitizeUnitFloat(prefs.whiteNoiseMasterVolume, fallback = 0.7f),
            enabledWhiteNoises = sanitizeWhiteNoiseIds(prefs.enabledWhiteNoises),
            whiteNoiseVolumes = sanitizeWhiteNoiseVolumes(prefs.whiteNoiseVolumes)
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
                    completedAt = task.completedAt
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
            preferences = BackupCodec.toBackupPreferences(prefs)
        )
        return encodePayload(payload)
    }

    suspend fun importBackupJson(
        rawJson: String,
        mode: BackupRestoreMode
    ): Result<BackupRestoreResult> {
        val payload = decodeAndValidatePayload(rawJson).getOrElse { return Result.failure(it) }

        return try {
            val stats = database.withTransaction {
                when (mode) {
                    BackupRestoreMode.REPLACE_ALL -> restoreReplaceAll(payload)
                    BackupRestoreMode.MERGE_DEDUPLICATE -> restoreMergeDeduplicate(payload)
                }
            }

            userPreferencesRepository.applyBackupPreferences(payload.preferences)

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
                if (stats.skippedDuplicateCount > 0) {
                    append("，跳过 ")
                    append(stats.skippedDuplicateCount)
                    append(" 条重复或较旧记录")
                }
                append("，并已恢复非敏感偏好设置。")
            }

            Result.success(
                BackupRestoreResult(
                    mode = mode,
                    importedTaskCount = stats.importedTaskCount,
                    importedSessionCount = stats.importedSessionCount,
                    importedCheckInCount = stats.importedCheckInCount,
                    skippedDuplicateCount = stats.skippedDuplicateCount,
                    restoredPreferences = true,
                    summaryMessage = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("恢复备份失败，数据库已回滚：${e.message ?: "未知错误"}", e)
            )
        }
    }

    private suspend fun restoreReplaceAll(payload: BackupPayload): RestoreCounts {
        val taskDao = database.taskDao()
        val sessionDao = database.focusSessionDao()
        val checkInDao = database.dailyCheckInDao()

        taskDao.deleteAllTasks()
        sessionDao.deleteAll()
        checkInDao.deleteAll()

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

        return RestoreCounts(
            importedTaskCount = importedTasks,
            importedSessionCount = sessionsToInsert.size,
            importedCheckInCount = dedupedCheckIns.size,
            skippedDuplicateCount = intraSkipped
        )
    }

    private suspend fun restoreMergeDeduplicate(payload: BackupPayload): RestoreCounts {
        val taskDao = database.taskDao()
        val sessionDao = database.focusSessionDao()
        val checkInDao = database.dailyCheckInDao()

        val existingTasks = taskDao.getAllTasksOnce()
        val existingSessions = sessionDao.getAllSessions()
        val existingCheckIns = checkInDao.getAllDesc()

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

        return RestoreCounts(
            importedTaskCount = importedTasks,
            importedSessionCount = sessionsToInsert.size,
            importedCheckInCount = importedCheckIns,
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
        completedAt = completedAt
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

    private data class RestoreCounts(
        val importedTaskCount: Int,
        val importedSessionCount: Int,
        val importedCheckInCount: Int,
        val skippedDuplicateCount: Int
    )
}
