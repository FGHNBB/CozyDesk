package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.TaskDao
import com.cozydesk.app.data.local.entity.TaskEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.data.local.entity.toEntity
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TaskRecurrencePolicy
import com.cozydesk.app.domain.model.TaskRepeatRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * 学习任务数据仓库（Room `tasks` 表封装）。
 * 负责重复规则位掩码归一化、跨天/跨周自动清爽重置、置顶切换与同组手动排序持久化。
 */
class TaskRepository(
    private val taskDao: TaskDao,
    private val calendarClock: LocalCalendarClock = LocalCalendarClock()
) {
    fun observeAllTasks(): Flow<List<StudyTask>> =
        taskDao.observeAllTasks().map { list ->
            TaskRecurrencePolicy.sortTasks(list.map { it.toDomain() })
        }

    suspend fun getTaskById(taskId: Long): StudyTask? =
        taskDao.getTaskById(taskId)?.toDomain()

    suspend fun addTask(
        title: String,
        subjectTag: String?,
        estimatedPomodoros: Int,
        repeatRule: TaskRepeatRule = TaskRepeatRule.NONE,
        repeatDaysMask: Int = 0,
        isPinned: Boolean = false
    ): Long {
        val cleanedTitle = title.trim()
        if (cleanedTitle.isEmpty()) return -1L
        val today = calendarClock.currentDate()
        val normalizedMask = TaskRecurrencePolicy.normalizeMaskForRule(
            rule = repeatRule,
            mask = repeatDaysMask,
            anchorDayOfWeek = today.dayOfWeek
        )
        val existingInGroup = taskDao.getAllTasksOnce()
            .filter { !it.isCompleted && it.isPinned == isPinned }
        val nextSortOrder = (existingInGroup.minOfOrNull { it.sortOrder } ?: 0) - 1

        val entity = TaskEntity(
            title = cleanedTitle,
            subjectTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() },
            estimatedPomodoros = estimatedPomodoros.coerceIn(1, 8),
            completedPomodoros = 0,
            isCompleted = false,
            createdAt = calendarClock.nowMillis(),
            completedAt = null,
            repeatRule = repeatRule.name,
            repeatDaysMask = normalizedMask,
            lastResetEpochDay = null,
            isPinned = isPinned,
            sortOrder = nextSortOrder
        )
        return taskDao.insertTask(entity)
    }

    suspend fun updateTask(task: StudyTask) {
        val cleanedTitle = task.title.trim()
        if (cleanedTitle.isEmpty()) return
        val normalizedMask = TaskRecurrencePolicy.normalizeMaskForRule(
            rule = task.repeatRule,
            mask = task.repeatDaysMask,
            anchorDayOfWeek = calendarClock.currentDate().dayOfWeek
        )
        taskDao.updateTask(
            task.copy(
                title = cleanedTitle,
                repeatDaysMask = normalizedMask
            ).toEntity()
        )
    }

    suspend fun toggleTaskCompleted(task: StudyTask) {
        val nextCompleted = !task.isCompleted
        val completedAt = if (nextCompleted) calendarClock.nowMillis() else null
        taskDao.setTaskCompleted(
            taskId = task.id,
            isCompleted = nextCompleted,
            completedAt = completedAt
        )
    }

    suspend fun toggleTaskPinned(task: StudyTask) {
        taskDao.setTaskPinned(taskId = task.id, isPinned = !task.isPinned)
    }

    suspend fun updateTasksSortOrder(tasks: List<StudyTask>) {
        if (tasks.isEmpty()) return
        taskDao.updateTasks(tasks.map { it.toEntity() })
    }

    /**
     * 检查并在进入新触发周期（次日 / 命中自定义星期 / 下周）时清爽重置已完成的重复任务。
     * 绝不删除或修改 `focus_sessions` 历史专注统计；同日内反复勾选安全不会误重置。
     *
     * @return 本次实际重置的重复任务数量
     */
    suspend fun resetDueRecurringTasks(
        todayEpochDay: Long = calendarClock.currentEpochDay(),
        todayDayOfWeek: DayOfWeek = LocalDate.ofEpochDay(todayEpochDay).dayOfWeek,
        zoneId: ZoneId = calendarClock.zoneId()
    ): Int {
        val tasks = taskDao.getAllTasksOnce().map { it.toDomain() }
        var resetCount = 0
        for (task in tasks) {
            if (TaskRecurrencePolicy.shouldResetOn(task, todayEpochDay, todayDayOfWeek, zoneId)) {
                taskDao.resetRecurringTask(taskId = task.id, todayEpochDay = todayEpochDay)
                resetCount++
            }
        }
        return resetCount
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
