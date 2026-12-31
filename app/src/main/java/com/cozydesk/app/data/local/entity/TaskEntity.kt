package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TaskRecurrencePolicy
import com.cozydesk.app.domain.model.TaskRepeatRule

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val subjectTag: String? = null,
    val estimatedPomodoros: Int = 1,
    val completedPomodoros: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val repeatRule: String = TaskRepeatRule.NONE.name,
    val repeatDaysMask: Int = 0,
    val lastResetEpochDay: Long? = null,
    val isPinned: Boolean = false,
    val sortOrder: Int = 0
)

fun TaskEntity.toDomain(): StudyTask = StudyTask(
    id = id,
    title = title,
    subjectTag = subjectTag,
    estimatedPomodoros = estimatedPomodoros,
    completedPomodoros = completedPomodoros,
    isCompleted = isCompleted,
    createdAt = createdAt,
    completedAt = completedAt,
    repeatRule = TaskRepeatRule.fromName(repeatRule),
    repeatDaysMask = TaskRecurrencePolicy.sanitizeMask(repeatDaysMask),
    lastResetEpochDay = lastResetEpochDay,
    isPinned = isPinned,
    sortOrder = sortOrder
)

fun StudyTask.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    subjectTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() },
    estimatedPomodoros = estimatedPomodoros.coerceIn(1, 8),
    completedPomodoros = completedPomodoros.coerceAtLeast(0),
    isCompleted = isCompleted,
    createdAt = createdAt,
    completedAt = completedAt,
    repeatRule = repeatRule.name,
    repeatDaysMask = TaskRecurrencePolicy.sanitizeMask(repeatDaysMask),
    lastResetEpochDay = lastResetEpochDay,
    isPinned = isPinned,
    sortOrder = sortOrder
)
