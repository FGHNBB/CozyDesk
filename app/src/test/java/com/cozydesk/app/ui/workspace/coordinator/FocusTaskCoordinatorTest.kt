package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.data.repository.LocalCalendarClock
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TaskRecurrencePolicy
import com.cozydesk.app.domain.model.TaskRepeatRule
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CompletableDeferred
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTaskCoordinatorTest {

    private class FakePomodoroPort : PomodoroPort {
        override val state: MutableStateFlow<PomodoroTimerState> = MutableStateFlow(PomodoroTimerState())
        val eventFlow = MutableSharedFlow<String>(extraBufferCapacity = 8)
        override val events: Flow<String> = eventFlow

        val activeTaskCalls = mutableListOf<Pair<Long?, String?>>()
        val modeCalls = mutableListOf<PomodoroMode>()
        var toggleCount = 0
        var resetCount = 0
        var skipCount = 0
        var finishStopwatchCount = 0
        val quickDurationCalls = mutableListOf<Pair<Int, Boolean>>()

        override fun setActiveTask(taskId: Long?, taskTitle: String?) {
            activeTaskCalls.add(taskId to taskTitle)
            state.update { it.copy(activeTaskId = taskId, activeTaskTitle = taskTitle) }
        }

        override fun selectMode(mode: PomodoroMode) {
            modeCalls.add(mode)
        }

        override fun toggleStartPause() {
            toggleCount++
        }

        override fun reset() {
            resetCount++
        }

        override fun skipPhase() {
            skipCount++
        }

        override fun finishStopwatchAndRecord() {
            finishStopwatchCount++
        }

        override fun setCustomDurationMinutes(minutes: Int, saveAsDefault: Boolean) {
            quickDurationCalls.add(minutes to saveAsDefault)
        }
    }

    private class FakeTaskStorePort(
        initialTasks: List<StudyTask> = emptyList(),
        initialStats: TodayFocusStats = TodayFocusStats()
    ) : TaskStorePort {
        val tasks = MutableStateFlow(initialTasks)
        val stats = MutableStateFlow(initialStats)
        private var nextId = (initialTasks.maxOfOrNull { it.id } ?: 0L) + 1L
        var clearCompletedCalled = 0

        override fun observeAllTasks(): Flow<List<StudyTask>> = tasks
        override fun observeTodayStats(): Flow<TodayFocusStats> = stats

        override suspend fun addTask(title: String, subjectTag: String?, estimatedPomodoros: Int): Long {
            val id = nextId++
            tasks.update {
                it + StudyTask(
                    id = id,
                    title = title,
                    subjectTag = subjectTag,
                    estimatedPomodoros = estimatedPomodoros
                )
            }
            return id
        }

        override suspend fun addRecurringTask(
            title: String,
            subjectTag: String?,
            estimatedPomodoros: Int,
            repeatRule: TaskRepeatRule,
            repeatDaysMask: Int,
            isPinned: Boolean
        ): Long {
            val id = nextId++
            tasks.update {
                it + StudyTask(
                    id = id,
                    title = title,
                    subjectTag = subjectTag,
                    estimatedPomodoros = estimatedPomodoros,
                    repeatRule = repeatRule,
                    repeatDaysMask = repeatDaysMask,
                    isPinned = isPinned
                )
            }
            return id
        }

        override suspend fun updateTask(task: StudyTask) {
            tasks.update { list -> list.map { if (it.id == task.id) task else it } }
        }

        override suspend fun toggleTaskCompleted(task: StudyTask) {
            tasks.update { list ->
                list.map { if (it.id == task.id) it.copy(isCompleted = !it.isCompleted) else it }
            }
        }

        override suspend fun toggleTaskPinned(task: StudyTask) {
            tasks.update { list ->
                list.map { if (it.id == task.id) it.copy(isPinned = !it.isPinned) else it }
            }
        }

        override suspend fun updateTasksSortOrder(tasks: List<StudyTask>) {
            val updatedById = tasks.associateBy { it.id }
            this.tasks.update { list ->
                list.map { updatedById[it.id] ?: it }
            }
        }

        var resetCalls = mutableListOf<Long>()

        override suspend fun resetDueRecurringTasks(todayEpochDay: Long): Int {
            resetCalls.add(todayEpochDay)
            var count = 0
            tasks.update { list ->
                list.map { task ->
                    if (TaskRecurrencePolicy.shouldResetOn(task, todayEpochDay, zoneId = ZoneId.of("UTC"))) {
                        count++
                        task.copy(
                            isCompleted = false,
                            completedPomodoros = 0,
                            completedAt = null,
                            lastResetEpochDay = todayEpochDay
                        )
                    } else {
                        task
                    }
                }
            }
            return count
        }

        override suspend fun deleteTask(taskId: Long) {
            tasks.update { list -> list.filterNot { it.id == taskId } }
        }

        override suspend fun clearCompletedTasks() {
            clearCompletedCalled++
            tasks.update { list -> list.filterNot { it.isCompleted } }
        }
    }

    private class FakeFocusPreferencesPort(
        initial: UserPreferences = UserPreferences()
    ) : FocusPreferencesPort {
        val prefs = MutableStateFlow(initial)
        override val preferencesFlow: Flow<UserPreferences> = prefs

        override suspend fun setActiveFocusTaskId(taskId: Long?) {
            prefs.update { it.copy(activeFocusTaskId = taskId) }
        }

        override suspend fun setFocusMinutes(minutes: Int) {
            prefs.update { it.copy(focusMinutes = minutes) }
        }

        override suspend fun setShortBreakMinutes(minutes: Int) {
            prefs.update { it.copy(shortBreakMinutes = minutes) }
        }

        override suspend fun setLongBreakMinutes(minutes: Int) {
            prefs.update { it.copy(longBreakMinutes = minutes) }
        }

        override suspend fun setEnableSoundAlert(enabled: Boolean) {
            prefs.update { it.copy(enableSoundAlert = enabled) }
        }

        override suspend fun setEnableVibration(enabled: Boolean) {
            prefs.update { it.copy(enableVibration = enabled) }
        }
    }

    private fun newScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun completingActiveTask_clearsActiveFocusTaskIdAndNotifiesPomodoroPort() {
        val scope = newScope()
        try {
            val task = StudyTask(id = 10L, title = "线性代数", isCompleted = false)
            val pomodoro = FakePomodoroPort()
            val store = FakeTaskStorePort(initialTasks = listOf(task))
            val prefs = FakeFocusPreferencesPort(UserPreferences(activeFocusTaskId = 10L))
            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = pomodoro,
                taskStorePort = store,
                preferencesPort = prefs,
                onNotice = {},
                onOpenFocusSpace = {}
            )

            assertEquals(10L, pomodoro.state.value.activeTaskId)
            assertEquals("线性代数", pomodoro.state.value.activeTaskTitle)

            coordinator.toggleTaskCompleted(task)

            assertNull(prefs.prefs.value.activeFocusTaskId)
            assertNull(pomodoro.state.value.activeTaskId)
            assertNull(pomodoro.state.value.activeTaskTitle)
            assertTrue(pomodoro.activeTaskCalls.contains(null to null))
            assertTrue(store.tasks.value.single().isCompleted)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun deletingActiveTask_clearsActiveFocusTaskIdAndNotifiesPomodoroPort() {
        val scope = newScope()
        try {
            val task = StudyTask(id = 21L, title = "概率论")
            val other = StudyTask(id = 22L, title = "英语阅读")
            val pomodoro = FakePomodoroPort()
            val store = FakeTaskStorePort(initialTasks = listOf(task, other))
            val prefs = FakeFocusPreferencesPort(UserPreferences(activeFocusTaskId = 21L))
            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = pomodoro,
                taskStorePort = store,
                preferencesPort = prefs,
                onNotice = {},
                onOpenFocusSpace = {}
            )

            coordinator.deleteTask(21L)

            assertNull(prefs.prefs.value.activeFocusTaskId)
            assertNull(pomodoro.state.value.activeTaskId)
            assertTrue(pomodoro.activeTaskCalls.contains(null to null))
            assertEquals(listOf(other), store.tasks.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun focusTaskAndOpenSpace_updatesActiveTaskAndTriggersOpenCallback() {
        val scope = newScope()
        try {
            val task = StudyTask(id = 7L, title = "操作系统复习")
            val pomodoro = FakePomodoroPort()
            val store = FakeTaskStorePort(initialTasks = listOf(task))
            val prefs = FakeFocusPreferencesPort()
            var openFocusSpaceCount = 0

            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = pomodoro,
                taskStorePort = store,
                preferencesPort = prefs,
                onNotice = {},
                onOpenFocusSpace = { openFocusSpaceCount++ }
            )

            coordinator.focusTaskAndOpenSpace(7L)

            assertEquals(1, openFocusSpaceCount)
            assertEquals(7L, prefs.prefs.value.activeFocusTaskId)
            assertEquals(7L, pomodoro.state.value.activeTaskId)
            assertEquals("操作系统复习", pomodoro.state.value.activeTaskTitle)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun pomodoroEvents_forwardToOnNotice() {
        val scope = newScope()
        try {
            val notices = mutableListOf<String>()
            val pomodoro = FakePomodoroPort()
            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = pomodoro,
                taskStorePort = FakeTaskStorePort(),
                preferencesPort = FakeFocusPreferencesPort(),
                onNotice = { notices.add(it) },
                onOpenFocusSpace = {}
            )

            pomodoro.eventFlow.tryEmit("专注完成！已记录 25 分钟")
            pomodoro.eventFlow.tryEmit("休息结束，准备好开始下一轮专注啦")

            assertEquals(
                listOf("专注完成！已记录 25 分钟", "休息结束，准备好开始下一轮专注啦"),
                notices
            )

            coordinator.clearCompletedTasks()
            assertEquals(FocusTaskCoordinator.NOTICE_CLEARED_COMPLETED_TASKS, notices.last())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun taskCrudValidation_settingsClamping_andSliceFlowWork() = runBlocking {
        val scope = newScope()
        try {
            val notices = mutableListOf<String>()
            val pomodoro = FakePomodoroPort()
            val store = FakeTaskStorePort(
                initialStats = TodayFocusStats(completedPomodoros = 3, totalFocusSeconds = 4500)
            )
            val prefs = FakeFocusPreferencesPort()
            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = pomodoro,
                taskStorePort = store,
                preferencesPort = prefs,
                onNotice = { notices.add(it) },
                onOpenFocusSpace = {}
            )

            val taskActions = coordinator.createTaskActions()
            val pomodoroActions = coordinator.createPomodoroActions()

            // 空白标题被忽略，有效任务会 trim 且钳位番茄数 1..8
            taskActions.onAddTask("   ", "数学", 3)
            assertTrue(store.tasks.value.isEmpty())

            taskActions.onAddTask("  编译原理  ", "  CS  ", 99)
            val added = store.tasks.value.single()
            assertEquals("编译原理", added.title)
            assertEquals("CS", added.subjectTag)
            assertEquals(8, added.estimatedPomodoros)

            taskActions.onUpdateTask(added.copy(title = "  编译原理实验  "))
            assertEquals("编译原理实验", store.tasks.value.single().title)
            taskActions.onUpdateTask(added.copy(title = "   "))
            assertEquals("编译原理实验", store.tasks.value.single().title)

            // 时长设置钳位
            pomodoroActions.onUpdateFocusMinutes(300)
            assertEquals(180, prefs.prefs.value.focusMinutes)
            pomodoroActions.onUpdateShortBreakMinutes(0)
            assertEquals(1, prefs.prefs.value.shortBreakMinutes)
            pomodoroActions.onUpdateLongBreakMinutes(120)
            assertEquals(90, prefs.prefs.value.longBreakMinutes)
            pomodoroActions.onSetEnableSoundAlert(false)
            assertEquals(false, prefs.prefs.value.enableSoundAlert)
            pomodoroActions.onSetEnableVibration(false)
            assertEquals(false, prefs.prefs.value.enableVibration)

            // slice 正确聚合任务、今日统计与计时器状态
            val snapshot = coordinator.slice.first()
            assertEquals(1, snapshot.tasks.size)
            assertEquals(3, snapshot.todayStats.completedPomodoros)
            assertEquals(4500, snapshot.todayStats.totalFocusSeconds)

            // 动作透传到 PomodoroPort
            pomodoroActions.onSelectPomodoroMode(PomodoroMode.STOPWATCH)
            pomodoroActions.onTogglePomodoroStartPause()
            pomodoroActions.onResetPomodoro()
            pomodoroActions.onSkipPomodoroPhase()
            pomodoroActions.onFinishStopwatchAndRecord()
            pomodoroActions.onSetQuickTimerDuration(45, true)
            assertEquals(listOf(PomodoroMode.STOPWATCH), pomodoro.modeCalls)
            assertEquals(1, pomodoro.toggleCount)
            assertEquals(1, pomodoro.resetCount)
            assertEquals(1, pomodoro.skipCount)
            assertEquals(1, pomodoro.finishStopwatchCount)
            assertEquals(listOf(45 to true), pomodoro.quickDurationCalls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun recurringRollover_runsOnStartupAndMidnightWithoutTouchingFocusStats() {
        val scope = newScope()
        try {
            val zone = ZoneId.of("UTC")
            val monday = LocalDate.of(2026, 1, 5)
            val tuesday = monday.plusDays(1)
            val wednesday = monday.plusDays(2)

            var nowMs = tuesday.atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            val tickGate = CompletableDeferred<Unit>()
            var tickCount = 0
            val fakeClock = LocalCalendarClock(
                clockMillisProvider = { nowMs },
                zoneIdProvider = { zone },
                delayFn = {
                    if (tickCount++ == 0) {
                        tickGate.await()
                    } else {
                        CompletableDeferred<Unit>().await()
                    }
                }
            )

            val dailyCompletedMonday = StudyTask(
                id = 1L,
                title = "每日精读",
                repeatRule = TaskRepeatRule.DAILY,
                isCompleted = true,
                completedPomodoros = 2,
                completedAt = monday.atTime(10, 0).atZone(zone).toInstant().toEpochMilli(),
                lastResetEpochDay = monday.toEpochDay()
            )
            val dailyCompletedTuesday = StudyTask(
                id = 2L,
                title = "今日已完成单词",
                repeatRule = TaskRepeatRule.DAILY,
                isCompleted = true,
                completedPomodoros = 1,
                completedAt = tuesday.atTime(18, 0).atZone(zone).toInstant().toEpochMilli(),
                lastResetEpochDay = tuesday.toEpochDay()
            )
            val focusStatsBefore = TodayFocusStats(completedPomodoros = 5, totalFocusSeconds = 7500)
            val store = FakeTaskStorePort(
                initialTasks = listOf(dailyCompletedMonday, dailyCompletedTuesday),
                initialStats = focusStatsBefore
            )
            val notices = mutableListOf<String>()

            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = FakePomodoroPort(),
                taskStorePort = store,
                preferencesPort = FakeFocusPreferencesPort(),
                onNotice = { notices.add(it) },
                onOpenFocusSpace = {},
                calendarClock = fakeClock
            )

            // Startup on Tuesday: Monday-completed resets, Tuesday-completed stays intact (same-day safety)
            val afterStartup = store.tasks.value.associateBy { it.id }
            assertEquals(false, afterStartup.getValue(1L).isCompleted)
            assertEquals(0, afterStartup.getValue(1L).completedPomodoros)
            assertEquals(tuesday.toEpochDay(), afterStartup.getValue(1L).lastResetEpochDay)
            assertEquals(true, afterStartup.getValue(2L).isCompleted)
            assertEquals(1, afterStartup.getValue(2L).completedPomodoros)
            // Focus stats MUST never be reduced or deleted
            assertEquals(focusStatsBefore, store.stats.value)

            // Advance past midnight to Wednesday
            nowMs = wednesday.atTime(0, 1).atZone(zone).toInstant().toEpochMilli()
            tickGate.complete(Unit)

            val afterMidnight = store.tasks.value.associateBy { it.id }
            assertEquals(false, afterMidnight.getValue(2L).isCompleted)
            assertEquals(0, afterMidnight.getValue(2L).completedPomodoros)
            assertNull(afterMidnight.getValue(2L).completedAt)
            assertEquals(wednesday.toEpochDay(), afterMidnight.getValue(2L).lastResetEpochDay)
            assertEquals(focusStatsBefore, store.stats.value)

            coordinator.cancel()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun pinAndMoveUpDown_persistSortOrderAndRespectPinnedBoundary() = runBlocking {
        val scope = newScope()
        try {
            val t1 = StudyTask(id = 1L, title = "任务A", isPinned = false, sortOrder = 0, createdAt = 200)
            val t2 = StudyTask(id = 2L, title = "任务B", isPinned = false, sortOrder = 0, createdAt = 100)
            val store = FakeTaskStorePort(initialTasks = listOf(t1, t2))
            val coordinator = FocusTaskCoordinator(
                scope = scope,
                pomodoroPort = FakePomodoroPort(),
                taskStorePort = store,
                preferencesPort = FakeFocusPreferencesPort(),
                onNotice = {},
                onOpenFocusSpace = {}
            )
            val actions = coordinator.createTaskActions()

            // Add custom recurring task pinned
            actions.onAddRecurringTask(
                "每周三复盘",
                "复盘",
                2,
                TaskRepeatRule.CUSTOM_WEEKDAYS,
                TaskRecurrencePolicy.dayBit(DayOfWeek.WEDNESDAY),
                true
            )
            val added = store.tasks.value.first { it.title == "每周三复盘" }
            assertTrue(added.isPinned)
            assertEquals(TaskRepeatRule.CUSTOM_WEEKDAYS, added.repeatRule)
            assertEquals(TaskRecurrencePolicy.dayBit(DayOfWeek.WEDNESDAY), added.repeatDaysMask)

            // Toggle pin on t2 -> moves to pinned group
            actions.onToggleTaskPinned(t2)
            assertTrue(store.tasks.value.first { it.id == 2L }.isPinned)

            // Move unpinned task cannot jump above pinned group
            val visible = TaskRecurrencePolicy.sortTasks(store.tasks.value)
            val unpinnedTask = visible.first { it.id == 1L }
            val pinnedCountBefore = visible.count { it.isPinned }
            assertEquals(2, pinnedCountBefore)
            actions.onMoveTaskUp(unpinnedTask, visible)
            assertEquals(false, store.tasks.value.first { it.id == 1L }.isPinned)

            // Move pinned task down swaps cleanly inside pinned group
            val firstPinned = visible.first { it.isPinned }
            actions.onMoveTaskDown(firstPinned, visible)
            val reSorted = TaskRecurrencePolicy.sortTasks(store.tasks.value)
            assertEquals(visible[1].id, reSorted[0].id)
            assertEquals(visible[0].id, reSorted[1].id)

            coordinator.cancel()
        } finally {
            scope.cancel()
        }
    }
}
