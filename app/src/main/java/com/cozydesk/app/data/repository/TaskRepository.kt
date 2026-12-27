package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.TaskDao
import com.cozydesk.app.data.local.entity.TaskEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.data.local.entity.toEntity
import com.cozydesk.app.domain.model.StudyTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 学习任务数据仓库（Room `tasks` 表封装）。
 */
class TaskRepository(
    private val taskDao: TaskDao
) {
    fun observeAllTasks(): Flow<List<StudyTask>> =
        taskDao.observeAllTasks().map { list -> list.map { it.toDomain() } }

    suspend fun getTaskById(taskId: Long): StudyTask? =
        taskDao.getTaskById(taskId)?.toDomain()

    suspend fun addTask(
        title: String,
        subjectTag: String?,
        estimatedPomodoros: Int
    ): Long {
        val cleanedTitle = title.trim()
        if (cleanedTitle.isEmpty()) return -1L
        val entity = TaskEntity(
            title = cleanedTitle,
            subjectTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() },
            estimatedPomodoros = estimatedPomodoros.coerceIn(1, 8),
            completedPomodoros = 0,
            isCompleted = false,
            createdAt = System.currentTimeMillis(),
            completedAt = null
        )
        return taskDao.insertTask(entity)
    }

    suspend fun updateTask(task: StudyTask) {
        val cleanedTitle = task.title.trim()
        if (cleanedTitle.isEmpty()) return
        taskDao.updateTask(task.copy(title = cleanedTitle).toEntity())
    }

    suspend fun toggleTaskCompleted(task: StudyTask) {
        val nextCompleted = !task.isCompleted
        val completedAt = if (nextCompleted) System.currentTimeMillis() else null
        taskDao.setTaskCompleted(
            taskId = task.id,
            isCompleted = nextCompleted,
            completedAt = completedAt
        )
    }

    suspend fun deleteTask(taskId: Long) {
        taskDao.deleteTaskById(taskId)
    }

    suspend fun clearCompletedTasks() {
        taskDao.deleteCompletedTasks()
    }

    suspend fun incrementCompletedPomodoros(taskId: Long) {
        taskDao.incrementCompletedPomodoros(taskId)
    }
}
