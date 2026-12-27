package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cozydesk.app.domain.model.StudyTask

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
    val completedAt: Long? = null
)

fun TaskEntity.toDomain(): StudyTask = StudyTask(
    id = id,
    title = title,
    subjectTag = subjectTag,
    estimatedPomodoros = estimatedPomodoros,
    completedPomodoros = completedPomodoros,
    isCompleted = isCompleted,
    createdAt = createdAt,
    completedAt = completedAt
)

fun StudyTask.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    subjectTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() },
    estimatedPomodoros = estimatedPomodoros.coerceIn(1, 8),
    completedPomodoros = completedPomodoros.coerceAtLeast(0),
    isCompleted = isCompleted,
    createdAt = createdAt,
    completedAt = completedAt
)
