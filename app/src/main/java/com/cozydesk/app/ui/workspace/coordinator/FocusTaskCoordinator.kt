package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.StudyTask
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
    val onSetEnableVibration: (Boolean) -> Unit
)

/**
 * 待办任务 CRUD 与当前专注任务联动的窄动作接口。
 */
@Immutable
data class TaskActions(
    val onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    val onUpdateTask: (StudyTask) -> Unit,
    val onToggleTaskCompleted: (StudyTask) -> Unit,
    val onDeleteTask: (Long) -> Unit,
    val onClearCompletedTasks: () -> Unit,
    val onSelectActiveTask: (Long?) -> Unit,
    val onFocusTaskAndOpenSpace: (Long) -> Unit
)

/**
 * 专注计时与今日待办/统计聚合状态切片。
 */
data class FocusTaskSlice(
    val tasks: List<StudyTask> = emptyList(),
    val todayStats: TodayFocusStats = TodayFocusStats(),
    val pomodoro: PomodoroTimerState = PomodoroTimerState()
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
    suspend fun updateTask(task: StudyTask)
    suspend fun toggleTaskCompleted(task: StudyTask)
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
}

/**
 * 番茄专注与待办任务深模块协调器：
 * - 维护当前专注任务在任务列表、偏好持久化与计时引擎（含通知栏）三端同步；
 * - 转发计时器完成与正计时入账轻提示；
 * - 封装待办 CRUD、已完成清理与专注时长/提醒参数钳位。
 */
class FocusTaskCoordinator(
    private val scope: CoroutineScope,
    private val pomodoroPort: PomodoroPort,
    private val taskStorePort: TaskStorePort,
    private val preferencesPort: FocusPreferencesPort,
    private val onNotice: (String) -> Unit,
    private val onOpenFocusSpace: () -> Unit
) {

    val initialSlice: FocusTaskSlice
        get() = FocusTaskSlice(
            tasks = emptyList(),
            todayStats = TodayFocusStats(),
            pomodoro = pomodoroPort.state.value
        )

    val slice: Flow<FocusTaskSlice> = combine(
        taskStorePort.observeAllTasks(),
        taskStorePort.observeTodayStats(),
        pomodoroPort.state
    ) { tasks, stats, timerState ->
        FocusTaskSlice(
            tasks = tasks,
            todayStats = stats,
            pomodoro = timerState
        )
    }

    private val activeTaskSyncJob: Job
    private val pomodoroEventsJob: Job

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
        onSetEnableVibration = ::setEnableVibration
    )

    fun createTaskActions(): TaskActions = TaskActions(
        onAddTask = ::addTask,
        onUpdateTask = ::updateTask,
        onToggleTaskCompleted = ::toggleTaskCompleted,
        onDeleteTask = ::deleteTask,
        onClearCompletedTasks = ::clearCompletedTasks,
        onSelectActiveTask = ::setActiveFocusTask,
        onFocusTaskAndOpenSpace = ::focusTaskAndOpenSpace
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

    // === 待办计划 CRUD 与专注联动 ===

    fun addTask(title: String, subjectTag: String?, estimatedPomodoros: Int) {
        val cleanedTitle = title.trim()
        if (cleanedTitle.isEmpty()) return
        val cleanedTag = subjectTag?.trim()?.takeIf { it.isNotEmpty() }
        val clampedEstimate = estimatedPomodoros.coerceIn(MIN_ESTIMATED_POMODOROS, MAX_ESTIMATED_POMODOROS)
        scope.launch {
            taskStorePort.addTask(cleanedTitle, cleanedTag, clampedEstimate)
        }
    }

    fun updateTask(task: StudyTask) {
        val cleanedTitle = task.title.trim()
        if (cleanedTitle.isEmpty()) return
        scope.launch {
            taskStorePort.updateTask(task.copy(title = cleanedTitle))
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
