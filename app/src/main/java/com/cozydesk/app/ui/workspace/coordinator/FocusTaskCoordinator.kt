package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.data.repository.LocalCalendarClock
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TaskRecurrencePolicy
import com.cozydesk.app.domain.model.TaskRepeatRule
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 番茄钟控制与时长/提醒设置的窄动作接口。
 */
@Immutable
data class PomodoroActions(
    val onSelectPomodoroMode: (PomodoroMode) -> Unit,
    val onTogglePomodoroStartPause: () -> Unit,
    val onResetPomodoro: () -> Unit,
    val onSkipPomodoroPhase: () -> Unit,
    val onFinishStopwatchAndRecord: () -> Unit,
    val onSetQuickTimerDuration: (minutes: Int, saveAsDefault: Boolean) -> Unit,
    val onUpdateFocusMinutes: (Int) -> Unit,
    val onUpdateShortBreakMinutes: (Int) -> Unit,
    val onUpdateLongBreakMinutes: (Int) -> Unit,
    val onSetEnableSoundAlert: (Boolean) -> Unit,
    val onSetEnableVibration: (Boolean) -> Unit,
    val onUpdateDailyFocusGoalMinutes: (Int) -> Unit = {},
    val onUpdateWeeklyFocusGoalMinutes: (Int) -> Unit = {}
)

/**
 * 待办任务 CRUD、重复规则、置顶排序与当前专注任务联动的窄动作接口。
 */
@Immutable
data class TaskActions(
    val onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    val onUpdateTask: (StudyTask) -> Unit,
    val onToggleTaskCompleted: (StudyTask) -> Unit,
    val onDeleteTask: (Long) -> Unit,
    val onClearCompletedTasks: () -> Unit,
    val onSelectActiveTask: (Long?) -> Unit,
    val onFocusTaskAndOpenSpace: (Long) -> Unit,
    val onAddRecurringTask: (
        title: String,
        subjectTag: String?,
        estimatedPomodoros: Int,
        repeatRule: TaskRepeatRule,
        repeatDaysMask: Int,
        isPinned: Boolean
    ) -> Unit = { title, tag, est, _, _, _ -> onAddTask(title, tag, est) },
    val onToggleTaskPinned: (StudyTask) -> Unit = {},
    val onMoveTaskUp: (task: StudyTask, group: List<StudyTask>) -> Unit = { _, _ -> },
    val onMoveTaskDown: (task: StudyTask, group: List<StudyTask>) -> Unit = { _, _ -> }
)

/**
 * 专注计时与今日待办/统计聚合状态切片。
 */
data class FocusTaskSlice(
    val tasks: List<StudyTask> = emptyList(),
    val todayStats: TodayFocusStats = TodayFocusStats(),
    val pomodoro: PomodoroTimerState = PomodoroTimerState(),
    val todayEpochDay: Long = 0L
)

/**
 * 纯 Kotlin 番茄钟引擎端口，由 `WorkspaceViewModel` 以 `PomodoroTimerEngine` 适配。
 */
interface PomodoroPort {
    val state: StateFlow<PomodoroTimerState>
    val events: Flow<String>
    fun setActiveTask(taskId: Long?, taskTitle: String?)
    fun selectMode(mode: PomodoroMode)
    fun toggleStartPause()
    fun reset()
    fun skipPhase()
    fun finishStopwatchAndRecord()
    fun setCustomDurationMinutes(minutes: Int, saveAsDefault: Boolean)
}

/**
 * 纯 Kotlin 待办任务与今日统计端口，由 `WorkspaceViewModel` 以 `TaskRepository` / `FocusSessionRepository` 适配。
 */
interface TaskStorePort {
    fun observeAllTasks(): Flow<List<StudyTask>>
    fun observeTodayStats(): Flow<TodayFocusStats>
    suspend fun addTask(title: String, subjectTag: String?, estimatedPomodoros: Int): Long
    suspend fun addRecurringTask(
        title: String,
        subjectTag: String?,
        estimatedPomodoros: Int,
        repeatRule: TaskRepeatRule,
        repeatDaysMask: Int,
        isPinned: Boolean
    ): Long = addTask(title, subjectTag, estimatedPomodoros)
    suspend fun updateTask(task: StudyTask)
    suspend fun toggleTaskCompleted(task: StudyTask)
    suspend fun toggleTaskPinned(task: StudyTask) {}
    suspend fun updateTasksSortOrder(tasks: List<StudyTask>) {}
    suspend fun resetDueRecurringTasks(todayEpochDay: Long): Int = 0
    suspend fun deleteTask(taskId: Long)
    suspend fun clearCompletedTasks()
}

/**
 * 纯 Kotlin 专注偏好端口，由 `WorkspaceViewModel` 以 `UserPreferencesRepository` 适配。
 */
interface FocusPreferencesPort {
    val preferencesFlow: Flow<UserPreferences>
    suspend fun setActiveFocusTaskId(taskId: Long?)
    suspend fun setFocusMinutes(minutes: Int)
    suspend fun setShortBreakMinutes(minutes: Int)
    suspend fun setLongBreakMinutes(minutes: Int)
    suspend fun setEnableSoundAlert(enabled: Boolean)
    suspend fun setEnableVibration(enabled: Boolean)
    suspend fun setDailyFocusGoalMinutes(minutes: Int) {}
    suspend fun setWeeklyFocusGoalMinutes(minutes: Int) {}
}

/**
 * 番茄专注与待办任务深模块协调器：
 * - 维护当前专注任务在任务列表、偏好持久化与计时引擎（含通知栏）三端同步；
 * - 监听 `LocalCalendarClock.observeEpochDay()` 在启动与跨零点时自动刷新到期重复待办；
 * - 转发计时器完成与正计时入账轻提示；
 * - 封装待办 CRUD、置顶、同组上移/下移排序、已完成清理与专注时长/提醒参数钳位。
 */
class FocusTaskCoordinator(
    private val scope: CoroutineScope,
    private val pomodoroPort: PomodoroPort,
    private val taskStorePort: TaskStorePort,
    private val preferencesPort: FocusPreferencesPort,
    private val onNotice: (String) -> Unit,
    private val onOpenFocusSpace: () -> Unit,
    private val calendarClock: LocalCalendarClock = LocalCalendarClock()
) {

    val initialSlice: FocusTaskSlice
        get() = FocusTaskSlice(
            tasks = emptyList(),
            todayStats = TodayFocusStats(),
            pomodoro = pomodoroPort.state.value,
            todayEpochDay = calendarClock.currentEpochDay()
        )

    private val epochDayFlow: Flow<Long> = calendarClock.observeEpochDay().distinctUntilChanged()

    val slice: Flow<FocusTaskSlice> = combine(
        taskStorePort.observeAllTasks(),
        taskStorePort.observeTodayStats(),
        pomodoroPort.state,
        epochDayFlow
    ) { tasks, stats, timerState, todayEpochDay ->
        FocusTaskSlice(
            tasks = TaskRecurrencePolicy.sortTasks(tasks),
            todayStats = stats,
            pomodoro = timerState,
            todayEpochDay = todayEpochDay
        )
    }

    private val activeTaskSyncJob: Job
    private val pomodoroEventsJob: Job
    private val recurringRolloverJob: Job

    init {
        activeTaskSyncJob = scope.launch {
            combine(
                preferencesPort.preferencesFlow
                    .map { it.activeFocusTaskId }
                    .distinctUntilChanged(),
                taskStorePort.observeAllTasks()
            ) { activeId, tasks ->
                val activeTask = tasks.firstOrNull { it.id == activeId && !it.isCompleted }
                activeId to activeTask
            }.collect { (persistedId, activeTask) ->
                pomodoroPort.setActiveTask(activeTask?.id, activeTask?.title)
                if (persistedId != null && activeTask == null) {
                    preferencesPort.setActiveFocusTaskId(null)
                }
            }
        }

        pomodoroEventsJob = scope.launch {
            pomodoroPort.events.collect { message ->
                onNotice(message)
            }
        }

        recurringRolloverJob = scope.launch {
            epochDayFlow.collect { todayEpochDay ->
                val resetCount = taskStorePort.resetDueRecurringTasks(todayEpochDay)
                if (resetCount > 0) {
                    onNotice("已刷新 $resetCount 项今日重复待办")
                }
            }
        }
    }

    fun createPomodoroActions(
        onTogglePomodoroStartPause: () -> Unit = ::togglePomodoroStartPause
    ): PomodoroActions = PomodoroActions(
        onSelectPomodoroMode = ::selectPomodoroMode,
        onTogglePomodoroStartPause = onTogglePomodoroStartPause,
        onResetPomodoro = ::resetPomodoro,
        onSkipPomodoroPhase = ::skipPomodoroPhase,
        onFinishStopwatchAndRecord = ::finishStopwatchAndRecord,
        onSetQuickTimerDuration = ::setQuickTimerDuration,
        onUpdateFocusMinutes = ::updateFocusMinutes,
        onUpdateShortBreakMinutes = ::updateShortBreakMinutes,
        onUpdateLongBreakMinutes = ::updateLongBreakMinutes,
        onSetEnableSoundAlert = ::setEnableSoundAlert,
        onSetEnableVibration = ::setEnableVibration,
        onUpdateDailyFocusGoalMinutes = ::updateDailyFocusGoalMinutes,
        onUpdateWeeklyFocusGoalMinutes = ::updateWeeklyFocusGoalMinutes
    )

    fun createTaskActions(): TaskActions = TaskActions(
        onAddTask = ::addTask,
        onUpdateTask = ::updateTask,
        onToggleTaskCompleted = ::toggleTaskCompleted,
        onDeleteTask = ::deleteTask,
        onClearCompletedTasks = ::clearCompletedTasks,
        onSelectActiveTask = ::setActiveFocusTask,
        onFocusTaskAndOpenSpace = ::focusTaskAndOpenSpace,
        onAddRecurringTask = ::addRecurringTask,
        onToggleTaskPinned = ::toggleTaskPinned,
        onMoveTaskUp = ::moveTaskUp,
        onMoveTaskDown = ::moveTaskDown
    )

    // === 番茄钟与正计时控制 ===

    fun selectPomodoroMode(mode: PomodoroMode) {
        pomodoroPort.selectMode(mode)
    }

    fun togglePomodoroStartPause() {
        pomodoroPort.toggleStartPause()
    }

    fun resetPomodoro() {
        pomodoroPort.reset()
    }

    fun skipPomodoroPhase() {
        pomodoroPort.skipPhase()
    }

    fun finishStopwatchAndRecord() {
        pomodoroPort.finishStopwatchAndRecord()
    }

    fun setQuickTimerDuration(minutes: Int, saveAsDefault: Boolean) {
        pomodoroPort.setCustomDurationMinutes(minutes, saveAsDefault)
    }

    // === 计时与提醒设置 ===

    fun updateFocusMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES)
        scope.launch {
            preferencesPort.setFocusMinutes(clamped)
        }
    }

    fun updateShortBreakMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_SHORT_BREAK_MINUTES, MAX_SHORT_BREAK_MINUTES)
        scope.launch {
            preferencesPort.setShortBreakMinutes(clamped)
        }
    }

    fun updateLongBreakMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_LONG_BREAK_MINUTES, MAX_LONG_BREAK_MINUTES)
        scope.launch {
            preferencesPort.setLongBreakMinutes(clamped)
        }
    }

    fun setEnableSoundAlert(enabled: Boolean) {
        scope.launch {
            preferencesPort.setEnableSoundAlert(enabled)
        }
    }

    fun setEnableVibration(enabled: Boolean) {
        scope.launch {
            preferencesPort.setEnableVibration(enabled)
        }
    }

    fun updateDailyFocusGoalMinutes(minutes: Int) {
        val clamped = FocusGoalPolicy.clampDailyGoalMinutes(minutes)
        scope.launch {
            preferencesPort.setDailyFocusGoalMinutes(clamped)
        }
    }

    fun updateWeeklyFocusGoalMinutes(minutes: Int) {
        val clamped = FocusGoalPolicy.clampWeeklyGoalMinutes(minutes)
        scope.launch {
            preferencesPort.setWeeklyFocusGoalMinutes(clamped)
        }
    }

    // === 待办计划 CRUD、重复规则、置顶排序与专注联动 ===

    fun addTask(title: String, subjectTag: String?, estimatedPomodoros: Int) {
        val cleanedTitle = title.trim()
        if (cleanedTitle.isEmpty()) return
        val cleanedTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() }
        val clampedEstimate = estimatedPomodoros.coerceIn(MIN_ESTIMATED_POMODOROS, MAX_ESTIMATED_POMODOROS)
        scope.launch {
            taskStorePort.addTask(cleanedTitle, cleanedTag, clampedEstimate)
        }
    }

    fun addRecurringTask(
        title: String,
        subjectTag: String?,
        estimatedPomodoros: Int,
        repeatRule: TaskRepeatRule,
        repeatDaysMask: Int,
        isPinned: Boolean
    ) {
        val cleanedTitle = title.trim()
        if (cleanedTitle.isEmpty()) return
        val cleanedTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() }
        val clampedEstimate = estimatedPomodoros.coerceIn(MIN_ESTIMATED_POMODOROS, MAX_ESTIMATED_POMODOROS)
        val normalizedMask = TaskRecurrencePolicy.normalizeMaskForRule(
            rule = repeatRule,
            mask = repeatDaysMask,
            anchorDayOfWeek = calendarClock.currentDate().dayOfWeek
        )
        scope.launch {
            taskStorePort.addRecurringTask(
                title = cleanedTitle,
                subjectTag = cleanedTag,
                estimatedPomodoros = clampedEstimate,
                repeatRule = repeatRule,
                repeatDaysMask = normalizedMask,
                isPinned = isPinned
            )
        }
    }

    fun updateTask(task: StudyTask) {
        val cleanedTitle = task.title.trim()
        if (cleanedTitle.isEmpty()) return
        val normalizedMask = TaskRecurrencePolicy.normalizeMaskForRule(
            rule = task.repeatRule,
            mask = task.repeatDaysMask,
            anchorDayOfWeek = calendarClock.currentDate().dayOfWeek
        )
        scope.launch {
            taskStorePort.updateTask(
                task.copy(
                    title = cleanedTitle,
                    repeatDaysMask = normalizedMask
                )
            )
        }
    }

    fun toggleTaskCompleted(task: StudyTask) {
        scope.launch {
            taskStorePort.toggleTaskCompleted(task)
            val activeTaskId = preferencesPort.preferencesFlow.first().activeFocusTaskId
            if (!task.isCompleted && activeTaskId == task.id) {
                preferencesPort.setActiveFocusTaskId(null)
                pomodoroPort.setActiveTask(null, null)
            }
        }
    }

    fun toggleTaskPinned(task: StudyTask) {
        scope.launch {
            taskStorePort.toggleTaskPinned(task)
        }
    }

    fun moveTaskUp(task: StudyTask, group: List<StudyTask>) {
        moveTask(task = task, group = group, delta = -1)
    }

    fun moveTaskDown(task: StudyTask, group: List<StudyTask>) {
        moveTask(task = task, group = group, delta = +1)
    }

    private fun moveTask(task: StudyTask, group: List<StudyTask>, delta: Int) {
        val updated = TaskRecurrencePolicy.computeReorderedGroup(
            visibleList = group,
            taskId = task.id,
            delta = delta
        )
        if (updated.isEmpty()) return
        scope.launch {
            taskStorePort.updateTasksSortOrder(updated)
        }
    }

    fun deleteTask(taskId: Long) {
        scope.launch {
            val activeTaskId = preferencesPort.preferencesFlow.first().activeFocusTaskId
            if (activeTaskId == taskId) {
                preferencesPort.setActiveFocusTaskId(null)
                pomodoroPort.setActiveTask(null, null)
            }
            taskStorePort.deleteTask(taskId)
        }
    }

    fun clearCompletedTasks() {
        scope.launch {
            taskStorePort.clearCompletedTasks()
            onNotice(NOTICE_CLEARED_COMPLETED_TASKS)
        }
    }

    fun setActiveFocusTask(taskId: Long?) {
        scope.launch {
            preferencesPort.setActiveFocusTaskId(taskId)
        }
    }

    fun focusTaskAndOpenSpace(taskId: Long) {
        onOpenFocusSpace()
        scope.launch {
            preferencesPort.setActiveFocusTaskId(taskId)
        }
    }

    fun cancel() {
        activeTaskSyncJob.cancel()
        pomodoroEventsJob.cancel()
        recurringRolloverJob.cancel()
    }

    companion object {
        const val MIN_FOCUS_MINUTES = 1
        const val MAX_FOCUS_MINUTES = 180
        const val MIN_SHORT_BREAK_MINUTES = 1
        const val MAX_SHORT_BREAK_MINUTES = 60
        const val MIN_LONG_BREAK_MINUTES = 1
        const val MAX_LONG_BREAK_MINUTES = 90
        const val MIN_ESTIMATED_POMODOROS = 1
        const val MAX_ESTIMATED_POMODOROS = 8

        internal const val NOTICE_CLEARED_COMPLETED_TASKS = "已清空全部已完成任务"
    }
}
