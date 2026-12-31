package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.entity.QuickNoteEntity
import com.cozydesk.app.data.local.entity.TaskEntity
import com.cozydesk.app.domain.model.BackupQuickNote
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupTask
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.TaskRecurrencePolicy
import com.cozydesk.app.domain.model.TaskRepeatRule

/**
 * 合并恢复时检测到的单条灵感便签冲突（本地记录 vs 备份记录）。
 */
data class QuickNoteConflict(
    val conflictKey: String,
    val localNoteId: Long,
    val localContent: String,
    val localConvertedToTask: Boolean,
    val localCreatedAt: Long,
    val localUpdatedAt: Long,
    val backupContent: String,
    val backupConvertedToTask: Boolean,
    val backupCreatedAt: Long,
    val backupUpdatedAt: Long
) {
    val defaultChoice: NoteConflictChoice
        get() = if (backupUpdatedAt > localUpdatedAt) {
            NoteConflictChoice.KEEP_BACKUP
        } else {
            NoteConflictChoice.KEEP_LOCAL
        }
}

enum class NoteConflictChoice {
    KEEP_LOCAL,
    KEEP_BACKUP,
    CUSTOM_EDITED
}

/**
 * 用户在冲突解决弹窗中对单条冲突便签确认的最终裁决（支持直接行内编辑内容）。
 */
data class QuickNoteConflictResolution(
    val conflictKey: String,
    val localNoteId: Long,
    val choice: NoteConflictChoice,
    val resolvedContent: String,
    val resolvedConvertedToTask: Boolean,
    val resolvedUpdatedAt: Long
)

/**
 * 待用户解决的便签冲突合并会话。
 */
data class PendingNoteConflictMerge(
    val rawJson: String,
    val mode: BackupRestoreMode,
    val conflicts: List<QuickNoteConflict>
)

/**
 * 备份合并策略纯 Kotlin 解析器（PRD Decision #9，零 Android 依赖）：
 * - 任务合并：取较新记录，且已完成状态绝不回退（`isCompleted = existing || incoming`，保留更大进度）；
 * - 签到合并：同一自然日（`dateEpochDay`）保留 `updatedAt` 更新的一方；
 * - 灵感便签合并：按 `id` 或 `createdAt` 匹配同源便签；若内容或转任务状态存在分歧，产出 [QuickNoteConflict] 列表交由用户裁决或即时编辑。
 */
object BackupMergeResolver {

    data class TaskMergePlan(
        val tasksToInsert: List<TaskInsertCandidate>,
        val tasksToUpdate: List<TaskEntity>,
        val matchedBackupIdToLocalId: Map<Long, Long>,
        val skippedDuplicateCount: Int
    )

    data class TaskInsertCandidate(
        val backupId: Long,
        val entity: TaskEntity
    )

    data class CheckInMergePlan(
        val checkInsToUpsert: List<DailyCheckIn>,
        val skippedDuplicateCount: Int
    )

    data class QuickNoteMergePlan(
        val notesToInsert: List<QuickNoteEntity>,
        val notesToUpdate: List<QuickNoteEntity>,
        val conflicts: List<QuickNoteConflict>,
        val skippedDuplicateCount: Int
    )

    /**
     * 合并本地与备份任务列表。
     * 匹配规则：优先匹配 `(id == incoming.id && createdAt == incoming.createdAt)`（当 `incoming.id > 0`），
     * 其次匹配 `(title.trim() == incoming.title.trim() && createdAt == incoming.createdAt)`。
     * 合并规则：以较新记录的元信息为准，但 `isCompleted` 绝不回退且 `completedPomodoros` 取较大值。
     */
    fun planTaskMerge(
        existingTasks: List<TaskEntity>,
        incomingTasks: List<BackupTask>
    ): TaskMergePlan {
        val workingById = existingTasks.associateBy { it.id }.toMutableMap()
        val idByTitleCreated = mutableMapOf<Pair<String, Long>, Long>()
        for (task in existingTasks) {
            idByTitleCreated.putIfAbsent(task.title.trim() to task.createdAt, task.id)
        }

        val tasksToInsert = mutableListOf<TaskInsertCandidate>()
        val updatedById = linkedMapOf<Long, TaskEntity>()
        val matchedBackupIdToLocalId = mutableMapOf<Long, Long>()
        val seenNewKeys = mutableSetOf<Pair<String, Long>>()
        var skippedDuplicates = 0

        for (incoming in incomingTasks) {
            val cleanTitle = incoming.title.trim()
            if (cleanTitle.isEmpty()) continue

            val matchedLocalId = findMatchingLocalTaskId(
                incoming = incoming,
                cleanTitle = cleanTitle,
                workingById = workingById,
                idByTitleCreated = idByTitleCreated
            )

            if (matchedLocalId != null) {
                val existing = workingById.getValue(matchedLocalId)
                val merged = mergeTaskRecord(existing = existing, incoming = incoming, cleanTitle = cleanTitle)
                if (incoming.id > 0L) {
                    matchedBackupIdToLocalId[incoming.id] = existing.id
                }
                if (merged != existing) {
                    workingById[existing.id] = merged
                    updatedById[existing.id] = merged
                    idByTitleCreated[merged.title.trim() to merged.createdAt] = existing.id
                } else {
                    skippedDuplicates++
                }
            } else {
                val newKey = cleanTitle to incoming.createdAt
                if (!seenNewKeys.add(newKey)) {
                    skippedDuplicates++
                } else {
                    tasksToInsert.add(
                        TaskInsertCandidate(
                            backupId = incoming.id,
                            entity = incoming.toNewTaskEntity(cleanTitle)
                        )
                    )
                }
            }
        }

        return TaskMergePlan(
            tasksToInsert = tasksToInsert,
            tasksToUpdate = updatedById.values.toList(),
            matchedBackupIdToLocalId = matchedBackupIdToLocalId,
            skippedDuplicateCount = skippedDuplicates
        )
    }

    /**
     * 合并单条本地任务与备份任务：
     * - 比较较新时间戳（`max(completedAt ?: 0, createdAt)`），以较新记录的标题/标签/重复/排序字段为准；
     * - 完成状态永不回退：`isCompleted = existing.isCompleted || incoming.isCompleted`；
     * - 番茄进度永不回退：`completedPomodoros = max(existing, incoming)`；
     * - 若最终为已完成，保留两者中较新的 `completedAt`。
     */
    fun mergeTaskRecord(
        existing: TaskEntity,
        incoming: BackupTask,
        cleanTitle: String = incoming.title.trim()
    ): TaskEntity {
        val existingFreshness = maxOf(existing.completedAt ?: 0L, existing.createdAt)
        val incomingFreshness = maxOf(incoming.completedAt ?: 0L, incoming.createdAt)
        val incomingIsNewer = incomingFreshness > existingFreshness

        val mergedIsCompleted = existing.isCompleted || incoming.isCompleted
        val mergedCompletedPomodoros = maxOf(
            existing.completedPomodoros.coerceAtLeast(0),
            incoming.completedPomodoros.coerceAtLeast(0)
        )
        val mergedCompletedAt = if (mergedIsCompleted) {
            listOfNotNull(existing.completedAt, incoming.completedAt).maxOrNull()
        } else {
            null
        }
        val mergedLastReset = listOfNotNull(existing.lastResetEpochDay, incoming.lastResetEpochDay).maxOrNull()

        return if (incomingIsNewer) {
            existing.copy(
                title = cleanTitle.ifEmpty { existing.title },
                subjectTag = incoming.subjectTag?.trim()?.takeIf { it.isNotEmpty() },
                estimatedPomodoros = incoming.estimatedPomodoros.coerceIn(1, 8),
                completedPomodoros = mergedCompletedPomodoros,
                isCompleted = mergedIsCompleted,
                completedAt = mergedCompletedAt,
                repeatRule = TaskRepeatRule.fromName(incoming.repeatRule).name,
                repeatDaysMask = TaskRecurrencePolicy.sanitizeMask(incoming.repeatDaysMask),
                lastResetEpochDay = mergedLastReset,
                isPinned = incoming.isPinned,
                sortOrder = incoming.sortOrder
            )
        } else {
            existing.copy(
                completedPomodoros = mergedCompletedPomodoros,
                isCompleted = mergedIsCompleted,
                completedAt = mergedCompletedAt,
                lastResetEpochDay = mergedLastReset
            )
        }
    }

    /**
     * 合并本地与备份每日签到记录：同一 `dateEpochDay` 严格保留 `updatedAt` 更新的一方。
     */
    fun planCheckInMerge(
        existingCheckIns: List<DailyCheckIn>,
        incomingCheckIns: List<DailyCheckIn>
    ): CheckInMergePlan {
        val dedupedIncoming = linkedMapOf<Long, DailyCheckIn>()
        var skipped = 0
        for (item in incomingCheckIns) {
            val prev = dedupedIncoming[item.dateEpochDay]
            if (prev == null) {
                dedupedIncoming[item.dateEpochDay] = item
            } else {
                skipped++
                if (item.updatedAt >= prev.updatedAt) {
                    dedupedIncoming[item.dateEpochDay] = item
                }
            }
        }

        val existingByDay = existingCheckIns.associateBy { it.dateEpochDay }
        val toUpsert = mutableListOf<DailyCheckIn>()
        for ((epochDay, incoming) in dedupedIncoming) {
            val existing = existingByDay[epochDay]
            if (existing == null || incoming.updatedAt > existing.updatedAt) {
                toUpsert.add(incoming)
            } else {
                skipped++
            }
        }

        return CheckInMergePlan(
            checkInsToUpsert = toUpsert,
            skippedDuplicateCount = skipped
        )
    }

    /**
     * 检测并规划灵感便签合并：
     * - 同源匹配：优先按 `id > 0 && existing.id == incoming.id`，其次按 `createdAt > 0 && existing.createdAt == incoming.createdAt`；
     * - 内容与 `convertedToTask` 完全一致 -> 跳过重复；
     * - 存在分歧：
     *   - 若未提供对应 `resolution` -> 输出至 `conflicts`；
     *   - 若已提供 `resolution` -> 生成更新后的 [QuickNoteEntity] 写入 `notesToUpdate`。
     */
    fun planQuickNoteMerge(
        existingNotes: List<QuickNoteEntity>,
        incomingNotes: List<BackupQuickNote>,
        resolutions: Map<String, QuickNoteConflictResolution> = emptyMap()
    ): QuickNoteMergePlan {
        val existingById = existingNotes.associateBy { it.id }
        val existingByCreatedAt = existingNotes
            .filter { it.createdAt > 0L }
            .groupBy { it.createdAt }
        val matchedLocalIds = mutableSetOf<Long>()
        val seenExactKeys = existingNotes
            .map { it.content.trim() to it.createdAt }
            .toMutableSet()

        val notesToInsert = mutableListOf<QuickNoteEntity>()
        val notesToUpdate = mutableListOf<QuickNoteEntity>()
        val conflicts = mutableListOf<QuickNoteConflict>()
        var skippedDuplicates = 0

        incomingNotes.forEachIndexed { index, incoming ->
            val cleanBackupContent = incoming.content.trim()
            if (cleanBackupContent.isEmpty()) return@forEachIndexed

            val matchedLocal = findMatchingLocalNote(
                incoming = incoming,
                existingById = existingById,
                existingByCreatedAt = existingByCreatedAt,
                matchedLocalIds = matchedLocalIds
            )

            if (matchedLocal != null) {
                matchedLocalIds.add(matchedLocal.id)
                val localClean = matchedLocal.content.trim()
                val isIdentical = localClean == cleanBackupContent &&
                    matchedLocal.convertedToTask == incoming.convertedToTask
                if (isIdentical) {
                    skippedDuplicates++
                    return@forEachIndexed
                }

                val conflictKey = buildNoteConflictKey(matchedLocal.id, incoming, index)
                val resolution = resolutions[conflictKey]
                if (resolution == null) {
                    conflicts.add(
                        QuickNoteConflict(
                            conflictKey = conflictKey,
                            localNoteId = matchedLocal.id,
                            localContent = localClean,
                            localConvertedToTask = matchedLocal.convertedToTask,
                            localCreatedAt = matchedLocal.createdAt,
                            localUpdatedAt = matchedLocal.updatedAt,
                            backupContent = cleanBackupContent,
                            backupConvertedToTask = incoming.convertedToTask,
                            backupCreatedAt = incoming.createdAt,
                            backupUpdatedAt = incoming.updatedAt
                        )
                    )
                } else {
                    val finalContent = resolution.resolvedContent.trim().ifEmpty { localClean }
                    val finalConverted = resolution.resolvedConvertedToTask
                    val finalUpdatedAt = maxOf(
                        matchedLocal.updatedAt,
                        incoming.updatedAt,
                        resolution.resolvedUpdatedAt
                    )
                    if (finalContent == localClean && finalConverted == matchedLocal.convertedToTask) {
                        skippedDuplicates++
                    } else {
                        notesToUpdate.add(
                            matchedLocal.copy(
                                content = finalContent,
                                convertedToTask = finalConverted,
                                updatedAt = finalUpdatedAt
                            )
                        )
                    }
                }
            } else {
                val exactKey = cleanBackupContent to incoming.createdAt
                if (!seenExactKeys.add(exactKey)) {
                    skippedDuplicates++
                } else {
                    notesToInsert.add(
                        QuickNoteEntity(
                            id = 0L,
                            content = cleanBackupContent,
                            convertedToTask = incoming.convertedToTask,
                            createdAt = incoming.createdAt,
                            updatedAt = incoming.updatedAt
                        )
                    )
                }
            }
        }

        return QuickNoteMergePlan(
            notesToInsert = notesToInsert,
            notesToUpdate = notesToUpdate,
            conflicts = conflicts,
            skippedDuplicateCount = skippedDuplicates
        )
    }

    private fun findMatchingLocalTaskId(
        incoming: BackupTask,
        cleanTitle: String,
        workingById: Map<Long, TaskEntity>,
        idByTitleCreated: Map<Pair<String, Long>, Long>
    ): Long? {
        if (incoming.id > 0L) {
            val byId = workingById[incoming.id]
            if (byId != null && (byId.createdAt == incoming.createdAt || byId.title.trim() == cleanTitle)) {
                return byId.id
            }
        }
        return idByTitleCreated[cleanTitle to incoming.createdAt]
    }

    private fun findMatchingLocalNote(
        incoming: BackupQuickNote,
        existingById: Map<Long, QuickNoteEntity>,
        existingByCreatedAt: Map<Long, List<QuickNoteEntity>>,
        matchedLocalIds: Set<Long>
    ): QuickNoteEntity? {
        if (incoming.id > 0L) {
            val byId = existingById[incoming.id]
            if (byId != null && byId.id !in matchedLocalIds) {
                return byId
            }
        }
        if (incoming.createdAt > 0L) {
            val candidates = existingByCreatedAt[incoming.createdAt].orEmpty()
                .filter { it.id !in matchedLocalIds }
            if (candidates.isNotEmpty()) {
                val cleanIncoming = incoming.content.trim()
                return candidates.firstOrNull { it.content.trim() == cleanIncoming }
                    ?: candidates.first()
            }
        }
        return null
    }

    private fun buildNoteConflictKey(
        localNoteId: Long,
        incoming: BackupQuickNote,
        index: Int
    ): String = "note-$localNoteId-${incoming.id}-${incoming.createdAt}-$index"

    private fun BackupTask.toNewTaskEntity(cleanTitle: String): TaskEntity = TaskEntity(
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
}
