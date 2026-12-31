package com.cozydesk.app.core.timer

import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroTimerEngineTest {

    private class EngineHarness(
        initialPrefs: UserPreferences = UserPreferences(
            focusMinutes = 25,
            shortBreakMinutes = 5,
            longBreakMinutes = 15
        )
    ) {
        var nowElapsedMs: Long = 10_000L
        val prefsFlow = MutableStateFlow(initialPrefs)
        val recordedSessions = mutableListOf<Triple<Long?, String, Int>>()
        val incrementedTaskIds = mutableListOf<Long>()
        val alertCalls = mutableListOf<Triple<Boolean, Boolean, Boolean>>()
        val serviceSignals = mutableListOf<Boolean>()
        val savedDefaults = mutableListOf<Pair<PomodoroMode, Int>>()

        val engine = PomodoroTimerEngine(
            preferencesFlow = prefsFlow,
            saveDefaultMinutes = { mode, mins -> savedDefaults.add(mode to mins) },
            recordFocusSession = { taskId, mode, seconds ->
                recordedSessions.add(Triple(taskId, mode, seconds))
            },
            incrementTaskPomodoro = { taskId -> incrementedTaskIds.add(taskId) },
            playCompletionAlert = { isBreakEnd, sound, vib ->
                alertCalls.add(Triple(isBreakEnd, sound, vib))
            },
            syncForegroundService = { keepRunning -> serviceSignals.add(keepRunning) },
            elapsedRealtimeProvider = { nowElapsedMs },
            dispatcher = Dispatchers.Unconfined,
            autoStartTickLoop = false
        )
    }

    @Test
    fun countdown_isDriftFreeAcrossLongScreenOffJump() {
        val harness = EngineHarness()
        harness.engine.start()
        assertTrue(harness.engine.state.value.isRunning)
        assertEquals(25 * 60, harness.engine.state.value.displaySeconds)

        // 模拟熄屏 Doze 一次性跳过 14 分 30 秒，防漂移计算应精准剩余 10 分 30 秒
        harness.nowElapsedMs += (14 * 60 + 30) * 1_000L
        val completed = harness.engine.evaluateTickAtCurrentClock()
        assertFalse(completed)
        assertEquals(10 * 60 + 30, harness.engine.state.value.displaySeconds)

        // 暂停后经过 5 分钟再恢复，剩余时间不因暂停流逝而减少
        harness.engine.pause()
        assertFalse(harness.engine.state.value.isRunning)
        harness.nowElapsedMs += 5 * 60 * 1_000L
        harness.engine.start()
        harness.nowElapsedMs += 30 * 1_000L
        harness.engine.evaluateTickAtCurrentClock()
        assertEquals(10 * 60, harness.engine.state.value.displaySeconds)
    }

    @Test
    fun focusCompletion_recordsSessionIncrementsTaskAndCyclesToLongBreakOnFourthRound() {
        val harness = EngineHarness()
        harness.engine.setActiveTask(taskId = 42L, taskTitle = "高数微积分")

        for (round in 1..4) {
            assertEquals(PomodoroMode.FOCUS, harness.engine.state.value.mode)
            harness.engine.start()
            harness.nowElapsedMs += 25 * 60 * 1_000L
            val completed = harness.engine.evaluateTickAtCurrentClock()
            assertTrue("Round $round should complete", completed)

            val expectedNextMode = if (round == 4) PomodoroMode.LONG_BREAK else PomodoroMode.SHORT_BREAK
            assertEquals(expectedNextMode, harness.engine.state.value.mode)
            assertEquals(round.toLong(), harness.engine.state.value.completionPulseId)

            if (round < 4) {
                // 跳过短休回到下一轮专注
                harness.engine.skipPhase()
            }
        }

        assertEquals(4, harness.recordedSessions.size)
        assertTrue(harness.recordedSessions.all { it.first == 42L && it.second == "FOCUS" && it.third == 1500 })
        assertEquals(listOf(42L, 42L, 42L, 42L), harness.incrementedTaskIds)
        assertEquals(4, harness.alertCalls.size)
        assertTrue(harness.alertCalls.all { !it.first })
    }

    @Test
    fun stopwatch_accumulatesWithoutDriftAndRecordsSessionAndTaskPomodoro() {
        val harness = EngineHarness()
        harness.engine.setActiveTask(taskId = 7L, taskTitle = "刷题")
        harness.engine.selectMode(PomodoroMode.STOPWATCH)

        harness.engine.start()
        harness.nowElapsedMs += 1_000L * 1_000L // 1000s
        harness.engine.pause()
        assertEquals(1_000, harness.engine.state.value.displaySeconds)

        // 暂停期间经过 600s 不应计入正计时
        harness.nowElapsedMs += 600_000L
        harness.engine.start()
        harness.nowElapsedMs += 600_000L // 再专注 600s，总计 1600s (>= 25min)
        harness.engine.evaluateTickAtCurrentClock()
        assertEquals(1_600, harness.engine.state.value.displaySeconds)

        harness.engine.finishStopwatchAndRecord()

        assertEquals(0, harness.engine.state.value.displaySeconds)
        assertFalse(harness.engine.state.value.isRunning)
        assertEquals(listOf(Triple(7L, "STOPWATCH", 1_600)), harness.recordedSessions)
        assertEquals(listOf(7L), harness.incrementedTaskIds)
    }

    @Test
    fun customDurationMinutes_supportsFineStepUpTo180MinutesAndClampsBounds() {
        val harness = EngineHarness()

        harness.engine.setCustomDurationMinutes(minutes = 180, saveAsDefault = true)
        assertEquals(180 * 60, harness.engine.state.value.totalSeconds)
        assertEquals(listOf(PomodoroMode.FOCUS to 180), harness.savedDefaults)

        // 超出上限自动钳位到 180，低于下限钳位到 1
        harness.engine.setCustomDurationMinutes(minutes = 240, saveAsDefault = false)
        assertEquals(180 * 60, harness.engine.state.value.totalSeconds)

        harness.engine.setCustomDurationMinutes(minutes = 0, saveAsDefault = false)
        assertEquals(60, harness.engine.state.value.totalSeconds)

        // 1 分钟精细步进（例如 26 分钟）
        harness.engine.setCustomDurationMinutes(minutes = 26, saveAsDefault = false)
        assertEquals(26 * 60, harness.engine.state.value.displaySeconds)
    }

    @Test
    fun autoAdvanceFlags_startBreakAndNextFocusAutomaticallyWhenEnabled() {
        val harness = EngineHarness(
            initialPrefs = UserPreferences(
                focusMinutes = 25,
                shortBreakMinutes = 5,
                longBreakMinutes = 15,
                autoStartBreakAfterFocus = true,
                autoStartNextFocusAfterBreak = true
            )
        )

        harness.engine.start()
        harness.nowElapsedMs += 25 * 60 * 1_000L
        assertTrue(harness.engine.evaluateTickAtCurrentClock())
        assertEquals(PomodoroMode.SHORT_BREAK, harness.engine.state.value.mode)
        assertTrue("Break should auto-start", harness.engine.state.value.isRunning)

        harness.nowElapsedMs += 5 * 60 * 1_000L
        assertTrue(harness.engine.evaluateTickAtCurrentClock())
        assertEquals(PomodoroMode.FOCUS, harness.engine.state.value.mode)
        assertTrue("Next focus should auto-start", harness.engine.state.value.isRunning)
    }
}
