package com.cozydesk.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class TaskRecurrencePolicyTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    // 2026-01-05 is Monday
    private val monday: LocalDate = LocalDate.of(2026, 1, 5)
    private val tuesday: LocalDate = monday.plusDays(1)
    private val wednesday: LocalDate = monday.plusDays(2)
    private val thursday: LocalDate = monday.plusDays(3)
    private val friday: LocalDate = monday.plusDays(4)
    private val saturday: LocalDate = monday.plusDays(5)
    private val sunday: LocalDate = monday.plusDays(6)
    private val nextMonday: LocalDate = monday.plusDays(7)

    private fun noonMillis(date: LocalDate): Long =
        date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun isDueOn_supportsAllFiveRepeatRulesAndCustomWeekdayCombinations() {
        val noneTask = StudyTask(id = 1, title = "一次性任务", repeatRule = TaskRepeatRule.NONE)
        val dailyTask = StudyTask(id = 2, title = "每日背单词", repeatRule = TaskRepeatRule.DAILY)
        val weekdaysTask = StudyTask(id = 3, title = "工作日算法", repeatRule = TaskRepeatRule.WEEKDAYS)
        val weeklyWedTask = StudyTask(
            id = 4,
            title = "每周三复盘",
            repeatRule = TaskRepeatRule.WEEKLY,
            repeatDaysMask = TaskRecurrencePolicy.dayBit(DayOfWeek.WEDNESDAY)
        )
        val weeklyAnchorFallback = StudyTask(
            id = 5,
            title = "每周锚点回退",
            repeatRule = TaskRepeatRule.WEEKLY,
            repeatDaysMask = 0,
            createdAt = noonMillis(friday)
        )
        val customMonWedFri = StudyTask(
            id = 6,
            title = "一三五练听力",
            repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS,
            repeatDaysMask = TaskRecurrencePolicy.dayBit(DayOfWeek.MONDAY) or
                TaskRecurrencePolicy.dayBit(DayOfWeek.WEDNESDAY) or
                TaskRecurrencePolicy.dayBit(DayOfWeek.FRIDAY)
        )
        val customEmpty = StudyTask(
            id = 7,
            title = "空自定义",
            repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS,
            repeatDaysMask = 0
        )

        val week = listOf(monday, tuesday, wednesday, thursday, friday, saturday, sunday)
        week.forEach { day ->
            assertTrue(TaskRecurrencePolicy.isDueOn(noneTask, day.toEpochDay(), day.dayOfWeek, zone))
            assertTrue(TaskRecurrencePolicy.isDueOn(dailyTask, day.toEpochDay(), day.dayOfWeek, zone))
        }

        // WEEKDAYS: Mon..Fri true, Sat..Sun false
        assertTrue(TaskRecurrencePolicy.isDueOn(weekdaysTask, monday.toEpochDay(), monday.dayOfWeek, zone))
        assertTrue(TaskRecurrencePolicy.isDueOn(weekdaysTask, friday.toEpochDay(), friday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(weekdaysTask, saturday.toEpochDay(), saturday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(weekdaysTask, sunday.toEpochDay(), sunday.dayOfWeek, zone))

        // WEEKLY explicit mask
        assertTrue(TaskRecurrencePolicy.isDueOn(weeklyWedTask, wednesday.toEpochDay(), wednesday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(weeklyWedTask, thursday.toEpochDay(), thursday.dayOfWeek, zone))

        // WEEKLY fallback to createdAt weekday (Friday)
        assertTrue(TaskRecurrencePolicy.isDueOn(weeklyAnchorFallback, friday.toEpochDay(), friday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(weeklyAnchorFallback, monday.toEpochDay(), monday.dayOfWeek, zone))

        // CUSTOM_WEEKDAYS Mon/Wed/Fri
        assertTrue(TaskRecurrencePolicy.isDueOn(customMonWedFri, monday.toEpochDay(), monday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(customMonWedFri, tuesday.toEpochDay(), tuesday.dayOfWeek, zone))
        assertTrue(TaskRecurrencePolicy.isDueOn(customMonWedFri, wednesday.toEpochDay(), wednesday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(customMonWedFri, thursday.toEpochDay(), thursday.dayOfWeek, zone))
        assertTrue(TaskRecurrencePolicy.isDueOn(customMonWedFri, friday.toEpochDay(), friday.dayOfWeek, zone))
        assertFalse(TaskRecurrencePolicy.isDueOn(customMonWedFri, saturday.toEpochDay(), saturday.dayOfWeek, zone))

        // Empty custom mask is never due
        assertFalse(TaskRecurrencePolicy.isDueOn(customEmpty, monday.toEpochDay(), monday.dayOfWeek, zone))
    }

    @Test
    fun shouldResetOn_handlesMidnightWeeklyRolloverAndSameDayToggleSafety() {
        val dailyCompletedYesterday = StudyTask(
            id = 1,
            title = "每日阅读",
            repeatRule = TaskRepeatRule.DAILY,
            isCompleted = true,
            completedPomodoros = 2,
            completedAt = noonMillis(monday),
            lastResetEpochDay = monday.toEpochDay()
        )
        // Same day: MUST NOT reset
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(dailyCompletedYesterday, monday.toEpochDay(), monday.dayOfWeek, zone)
        )
        // Next day: MUST reset
        assertTrue(
            TaskRecurrencePolicy.shouldResetOn(dailyCompletedYesterday, tuesday.toEpochDay(), tuesday.dayOfWeek, zone)
        )
        // Already reset today (even if user toggles complete again today): MUST NOT reset
        val completedAndResetToday = dailyCompletedYesterday.copy(
            completedAt = noonMillis(tuesday),
            lastResetEpochDay = tuesday.toEpochDay()
        )
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(completedAndResetToday, tuesday.toEpochDay(), tuesday.dayOfWeek, zone)
        )
        // Completed today without prior reset record: MUST NOT reset today
        val completedTodayNoReset = dailyCompletedYesterday.copy(
            completedAt = noonMillis(tuesday),
            lastResetEpochDay = null
        )
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(completedTodayNoReset, tuesday.toEpochDay(), tuesday.dayOfWeek, zone)
        )
        // Clock stepped backward: MUST NOT reset
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(dailyCompletedYesterday, monday.minusDays(1).toEpochDay(), DayOfWeek.SUNDAY, zone)
        )

        // Incomplete recurring task with partial progress: MUST NOT reset
        val partialDaily = dailyCompletedYesterday.copy(isCompleted = false, completedAt = null)
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(partialDaily, tuesday.toEpochDay(), tuesday.dayOfWeek, zone)
        )

        // Non-recurring completed task: NEVER resets
        val oneOff = dailyCompletedYesterday.copy(repeatRule = TaskRepeatRule.NONE)
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(oneOff, tuesday.toEpochDay(), tuesday.dayOfWeek, zone)
        )

        // Weekly Monday task: does NOT reset Tue..Sun, DOES reset next Monday
        val weeklyMon = StudyTask(
            id = 2,
            title = "周会总结",
            repeatRule = TaskRepeatRule.WEEKLY,
            repeatDaysMask = TaskRecurrencePolicy.dayBit(DayOfWeek.MONDAY),
            isCompleted = true,
            completedPomodoros = 3,
            completedAt = noonMillis(monday)
        )
        for (offset in 1L..6L) {
            val d = monday.plusDays(offset)
            assertFalse(TaskRecurrencePolicy.shouldResetOn(weeklyMon, d.toEpochDay(), d.dayOfWeek, zone))
        }
        assertTrue(
            TaskRecurrencePolicy.shouldResetOn(weeklyMon, nextMonday.toEpochDay(), nextMonday.dayOfWeek, zone)
        )

        // Custom Tue/Thu task completed Tuesday: does NOT reset Wed, DOES reset Thu
        val customTueThu = StudyTask(
            id = 3,
            title = "周二四口语",
            repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS,
            repeatDaysMask = TaskRecurrencePolicy.dayBit(DayOfWeek.TUESDAY) or
                TaskRecurrencePolicy.dayBit(DayOfWeek.THURSDAY),
            isCompleted = true,
            completedAt = noonMillis(tuesday)
        )
        assertFalse(
            TaskRecurrencePolicy.shouldResetOn(customTueThu, wednesday.toEpochDay(), wednesday.dayOfWeek, zone)
        )
        assertTrue(
            TaskRecurrencePolicy.shouldResetOn(customTueThu, thursday.toEpochDay(), thursday.dayOfWeek, zone)
        )
    }

    @Test
    fun nextTriggerLabelAndRepeatBadge_formatAccurately() {
        val daily = StudyTask(id = 1, title = "Daily", repeatRule = TaskRepeatRule.DAILY)
        assertEquals("下次：明天", TaskRecurrencePolicy.nextTriggerLabel(daily, monday.toEpochDay(), zone))
        assertEquals("每天", TaskRecurrencePolicy.repeatRuleBadge(daily, zone))

        val weekdays = StudyTask(id = 2, title = "Workdays", repeatRule = TaskRepeatRule.WEEKDAYS)
        assertEquals("下次：明天", TaskRecurrencePolicy.nextTriggerLabel(weekdays, monday.toEpochDay(), zone))
        assertEquals("下次：下周一", TaskRecurrencePolicy.nextTriggerLabel(weekdays, friday.toEpochDay(), zone))
        assertEquals("下次：下周一", TaskRecurrencePolicy.nextTriggerLabel(weekdays, saturday.toEpochDay(), zone))
        assertEquals("工作日", TaskRecurrencePolicy.repeatRuleBadge(weekdays, zone))

        val customWed = StudyTask(
            id = 3,
            title = "Wed",
            repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS,
            repeatDaysMask = TaskRecurrencePolicy.dayBit(DayOfWeek.WEDNESDAY)
        )
        assertEquals("下次：周三", TaskRecurrencePolicy.nextTriggerLabel(customWed, monday.toEpochDay(), zone))
        assertEquals("下次：明天", TaskRecurrencePolicy.nextTriggerLabel(customWed, tuesday.toEpochDay(), zone))
        assertEquals("下次：下周三", TaskRecurrencePolicy.nextTriggerLabel(customWed, thursday.toEpochDay(), zone))

        val customMWF = StudyTask(
            id = 4,
            title = "MWF",
            repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS,
            repeatDaysMask = TaskRecurrencePolicy.dayBit(DayOfWeek.MONDAY) or
                TaskRecurrencePolicy.dayBit(DayOfWeek.WEDNESDAY) or
                TaskRecurrencePolicy.dayBit(DayOfWeek.FRIDAY)
        )
        assertEquals("每周一/三/五", TaskRecurrencePolicy.repeatRuleBadge(customMWF, zone))

        val none = StudyTask(id = 5, title = "Once", repeatRule = TaskRepeatRule.NONE)
        assertNull(TaskRecurrencePolicy.nextTriggerLabel(none, monday.toEpochDay(), zone))
        assertNull(TaskRecurrencePolicy.repeatRuleBadge(none, zone))

        val customEmpty = StudyTask(
            id = 6,
            title = "Empty",
            repeatRule = TaskRepeatRule.CUSTOM_WEEKDAYS,
            repeatDaysMask = 0
        )
        assertEquals("下次：未设定", TaskRecurrencePolicy.nextTriggerLabel(customEmpty, monday.toEpochDay(), zone))
    }

    @Test
    fun sortTasksAndReorderGroup_keepPinnedOnTopAndNormalizeSortOrder() {
        val p1 = StudyTask(id = 1, title = "置顶A", isPinned = true, sortOrder = 0, createdAt = 100)
        val p2 = StudyTask(id = 2, title = "置顶B", isPinned = true, sortOrder = 0, createdAt = 200)
        val n1 = StudyTask(id = 3, title = "普通1", isPinned = false, sortOrder = 0, createdAt = 300)
        val n2 = StudyTask(id = 4, title = "普通2", isPinned = false, sortOrder = 0, createdAt = 400)
        val done = StudyTask(id = 5, title = "已完成", isPinned = true, isCompleted = true, sortOrder = 0, createdAt = 500)

        val sorted = TaskRecurrencePolicy.sortTasks(listOf(done, n1, p1, n2, p2))
        assertEquals(listOf(2L, 1L, 4L, 3L, 5L), sorted.map { it.id })

        val activeVisible = sorted.filterNot { it.isCompleted }

        // Cannot move pinned task above index 0 or across boundary into unpinned
        assertFalse(TaskRecurrencePolicy.canMoveWithinGroup(activeVisible, p2, -1))
        assertTrue(TaskRecurrencePolicy.canMoveWithinGroup(activeVisible, p2, +1))
        assertFalse(TaskRecurrencePolicy.canMoveWithinGroup(activeVisible, p1, +1))
        assertFalse(TaskRecurrencePolicy.canMoveWithinGroup(activeVisible, n2, -1))
        assertTrue(TaskRecurrencePolicy.canMoveWithinGroup(activeVisible, n2, +1))
        assertTrue(TaskRecurrencePolicy.computeReorderedGroup(activeVisible, p1.id, +1).isEmpty())
        assertTrue(TaskRecurrencePolicy.computeReorderedGroup(activeVisible, n2.id, -1).isEmpty())

        // Swap unpinned n2 down past n1 -> contiguous sortOrder 0, 1
        val movedUnpinned = TaskRecurrencePolicy.computeReorderedGroup(activeVisible, n2.id, +1)
        assertEquals(listOf(3L to 0, 4L to 1), movedUnpinned.map { it.id to it.sortOrder })

        // Swap pinned p2 down past p1 -> contiguous sortOrder 0, 1
        val movedPinned = TaskRecurrencePolicy.computeReorderedGroup(activeVisible, p2.id, +1)
        assertEquals(listOf(1L to 0, 2L to 1), movedPinned.map { it.id to it.sortOrder })

        // Re-sorting after persisted sortOrder keeps new order deterministically
        val merged = (movedPinned + movedUnpinned + done)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), TaskRecurrencePolicy.sortTasks(merged).map { it.id })
    }

    @Test
    fun maskHelpers_toggleAndSanitizeBitsSafely() {
        var mask = 0
        mask = TaskRecurrencePolicy.toggleDay(mask, DayOfWeek.MONDAY)
        mask = TaskRecurrencePolicy.toggleDay(mask, DayOfWeek.SUNDAY)
        assertTrue(TaskRecurrencePolicy.isDaySelected(mask, DayOfWeek.MONDAY))
        assertTrue(TaskRecurrencePolicy.isDaySelected(mask, DayOfWeek.SUNDAY))
        assertFalse(TaskRecurrencePolicy.isDaySelected(mask, DayOfWeek.WEDNESDAY))
        assertEquals(65, mask) // bit0 (1) + bit6 (64)

        mask = TaskRecurrencePolicy.toggleDay(mask, DayOfWeek.MONDAY)
        assertEquals(64, mask)

        // Extra high bits are masked out
        assertEquals(
            TaskRecurrencePolicy.ALL_DAYS_MASK,
            TaskRecurrencePolicy.sanitizeMask(0xFFFF)
        )
        assertEquals(
            TaskRecurrencePolicy.WEEKDAYS_MASK,
            TaskRecurrencePolicy.normalizeMaskForRule(TaskRepeatRule.WEEKDAYS, 0, DayOfWeek.SUNDAY)
        )
    }
}
