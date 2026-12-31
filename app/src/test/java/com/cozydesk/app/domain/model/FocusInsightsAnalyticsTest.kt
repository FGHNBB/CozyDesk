package com.cozydesk.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FocusInsightsAnalyticsTest {

    private val zone: ZoneId = ZoneId.of("UTC")
    private val today: LocalDate = LocalDate.of(2026, 5, 10)
    private val todayEpochDay: Long = today.toEpochDay()

    private fun epochMillis(daysAgo: Long, hour: Int, minute: Int = 15): Long =
        LocalDateTime.of(today.minusDays(daysAgo), java.time.LocalTime.of(hour, minute))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    @Test
    fun emptySessions_producesCleanEmptySnapshotAcrossAllRanges() {
        InsightsTimeRange.entries.forEach { range ->
            val snapshot = FocusInsightsAnalytics.buildSnapshot(
                sessions = emptyList(),
                tasksById = emptyMap(),
                todayEpochDay = todayEpochDay,
                range = range,
                filter = InsightsSessionFilter.ALL,
                zoneId = zone
            )

            assertTrue(snapshot.isEmpty)
            assertEquals(0, snapshot.totalSeconds)
            assertEquals(0, snapshot.totalMinutes)
            assertEquals(0, snapshot.totalRounds)
            assertEquals(0, snapshot.activeDays)
            assertEquals(range.days, snapshot.dailyBars.size)
            assertTrue(snapshot.subjectSlices.isEmpty())
            assertEquals(24, snapshot.hourlyBuckets.size)
            assertTrue(snapshot.hourlyBuckets.all { it.sessionCount == 0 && it.totalSeconds == 0 })
            assertNull(snapshot.peakHour)
        }
    }

    @Test
    fun timeRangeFiltering_includesExactBoundariesFor7_30_90Days() {
        val sessions = listOf(
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(0, 9)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(6, 10)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(7, 10)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(29, 10)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(30, 10)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(89, 10)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(90, 10))
        )

        val snap7 = FocusInsightsAnalytics.buildSnapshot(sessions, emptyMap(), todayEpochDay, InsightsTimeRange.LAST_7_DAYS, zoneId = zone)
        val snap30 = FocusInsightsAnalytics.buildSnapshot(sessions, emptyMap(), todayEpochDay, InsightsTimeRange.LAST_30_DAYS, zoneId = zone)
        val snap90 = FocusInsightsAnalytics.buildSnapshot(sessions, emptyMap(), todayEpochDay, InsightsTimeRange.LAST_90_DAYS, zoneId = zone)

        assertEquals(2, snap7.totalSessions)
        assertEquals(7, snap7.dailyBars.size)
        assertEquals(todayEpochDay - 6, snap7.dailyBars.first().dateEpochDay)
        assertEquals(todayEpochDay, snap7.dailyBars.last().dateEpochDay)

        assertEquals(4, snap30.totalSessions)
        assertEquals(30, snap30.dailyBars.size)

        assertEquals(6, snap90.totalSessions)
        assertEquals(90, snap90.dailyBars.size)
    }

    @Test
    fun sessionFilter_allIncludesStopwatchWhileFocusOnlyExcludesStopwatch() {
        val sessions = listOf(
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(0, 14)),
            FocusSessionRecord(taskId = 1L, mode = "STOPWATCH", durationSeconds = 2400, completedAt = epochMillis(0, 16)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 0, completedAt = epochMillis(0, 18)),
            FocusSessionRecord(taskId = 1L, mode = "STOPWATCH", durationSeconds = -60, completedAt = epochMillis(0, 19))
        )

        val allSnap = FocusInsightsAnalytics.buildSnapshot(
            sessions = sessions,
            tasksById = emptyMap(),
            todayEpochDay = todayEpochDay,
            range = InsightsTimeRange.LAST_7_DAYS,
            filter = InsightsSessionFilter.ALL,
            zoneId = zone
        )
        assertEquals(3900, allSnap.totalSeconds)
        assertEquals(65, allSnap.totalMinutes)
        assertEquals(1, allSnap.totalRounds)
        assertEquals(1, allSnap.totalStopwatchSessions)
        assertEquals(2, allSnap.totalSessions)

        val todayBarAll = allSnap.dailyBars.last()
        assertEquals(3900, todayBarAll.totalSeconds)
        assertEquals(1, todayBarAll.focusRounds)
        assertEquals(1, todayBarAll.stopwatchCount)

        val focusOnlySnap = FocusInsightsAnalytics.buildSnapshot(
            sessions = sessions,
            tasksById = emptyMap(),
            todayEpochDay = todayEpochDay,
            range = InsightsTimeRange.LAST_7_DAYS,
            filter = InsightsSessionFilter.FOCUS_ONLY,
            zoneId = zone
        )
        assertEquals(1500, focusOnlySnap.totalSeconds)
        assertEquals(25, focusOnlySnap.totalMinutes)
        assertEquals(1, focusOnlySnap.totalRounds)
        assertEquals(0, focusOnlySnap.totalStopwatchSessions)
        assertEquals(1, focusOnlySnap.totalSessions)

        val todayBarFocusOnly = focusOnlySnap.dailyBars.last()
        assertEquals(1500, todayBarFocusOnly.totalSeconds)
        assertEquals(1, todayBarFocusOnly.focusRounds)
        assertEquals(0, todayBarFocusOnly.stopwatchCount)
    }

    @Test
    fun subjectDistribution_groupsTagsAndMapsDeletedAndBlankToUncategorized() {
        val tasksById = mapOf(
            1L to StudyTask(id = 1L, title = "高数刷题", subjectTag = "数学"),
            2L to StudyTask(id = 2L, title = "数学真题", subjectTag = " 数学 "),
            3L to StudyTask(id = 3L, title = "听力练习", subjectTag = "英语"),
            4L to StudyTask(id = 4L, title = "自由阅读", subjectTag = "   "),
            5L to StudyTask(id = 5L, title = "无标签任务", subjectTag = null)
        )
        val sessions = listOf(
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1800, completedAt = epochMillis(0, 9)),
            FocusSessionRecord(taskId = 2L, mode = "STOPWATCH", durationSeconds = 1800, completedAt = epochMillis(1, 9)),
            FocusSessionRecord(taskId = 3L, mode = "FOCUS", durationSeconds = 2400, completedAt = epochMillis(0, 11)),
            FocusSessionRecord(taskId = 4L, mode = "FOCUS", durationSeconds = 600, completedAt = epochMillis(0, 14)),
            FocusSessionRecord(taskId = 5L, mode = "FOCUS", durationSeconds = 600, completedAt = epochMillis(0, 15)),
            FocusSessionRecord(taskId = 999L, mode = "FOCUS", durationSeconds = 600, completedAt = epochMillis(0, 16)), // 已删除任务
            FocusSessionRecord(taskId = null, mode = "STOPWATCH", durationSeconds = 600, completedAt = epochMillis(0, 17)) // 无关联任务
        )

        val snapshot = FocusInsightsAnalytics.buildSnapshot(
            sessions = sessions,
            tasksById = tasksById,
            todayEpochDay = todayEpochDay,
            range = InsightsTimeRange.LAST_7_DAYS,
            filter = InsightsSessionFilter.ALL,
            zoneId = zone
        )

        assertEquals(3, snapshot.subjectSlices.size)
        // 总时长 8400s: 数学 3600s, 英语 2400s, 未分类 2400s（英语按字典序先于未分类）
        assertEquals("数学", snapshot.subjectSlices[0].subjectTag)
        assertEquals(3600, snapshot.subjectSlices[0].totalSeconds)
        assertEquals(2, snapshot.subjectSlices[0].sessionCount)

        assertEquals("英语", snapshot.subjectSlices[1].subjectTag)
        assertEquals(2400, snapshot.subjectSlices[1].totalSeconds)

        assertEquals(FocusInsightsAnalytics.UNCATEGORIZED_TAG, snapshot.subjectSlices[2].subjectTag)
        assertEquals(2400, snapshot.subjectSlices[2].totalSeconds)
        assertEquals(4, snapshot.subjectSlices[2].sessionCount)

        val totalShare = snapshot.subjectSlices.sumOf { it.share.toDouble() }
        assertEquals(1.0, totalShare, 0.001)
    }

    @Test
    fun hourlyBucketing_counts24HoursAndBreaksTiesByDurationThenEarliestHour() {
        val sessions = listOf(
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(0, 8)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(1, 20)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1800, completedAt = epochMillis(0, 20)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(0, 14)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1800, completedAt = epochMillis(1, 14)),
            FocusSessionRecord(taskId = 1L, mode = "FOCUS", durationSeconds = 1500, completedAt = epochMillis(0, 23))
        )

        val snapshot = FocusInsightsAnalytics.buildSnapshot(
            sessions = sessions,
            tasksById = emptyMap(),
            todayEpochDay = todayEpochDay,
            range = InsightsTimeRange.LAST_7_DAYS,
            zoneId = zone
        )

        assertEquals(24, snapshot.hourlyBuckets.size)
        assertEquals(1, snapshot.hourlyBuckets[8].sessionCount)
        assertEquals(2, snapshot.hourlyBuckets[14].sessionCount)
        assertEquals(2, snapshot.hourlyBuckets[20].sessionCount)
        assertEquals(1, snapshot.hourlyBuckets[23].sessionCount)
        // 14 时与 20 时同为 2 次且同为 3300s，优先取更早的 14 时
        assertEquals(14, snapshot.peakHour)
        assertEquals("14:00–14:59", FocusInsightsAnalytics.formatHourRange(14))
    }

    @Test
    fun focusGoalPolicy_clampsBoundsAndComputesProgressAndOverachievement() {
        assertEquals(15, FocusGoalPolicy.clampDailyGoalMinutes(1))
        assertEquals(720, FocusGoalPolicy.clampDailyGoalMinutes(9999))
        assertEquals(120, FocusGoalPolicy.clampDailyGoalMinutes(120))

        assertEquals(60, FocusGoalPolicy.clampWeeklyGoalMinutes(10))
        assertEquals(5040, FocusGoalPolicy.clampWeeklyGoalMinutes(99999))
        assertEquals(600, FocusGoalPolicy.clampWeeklyGoalMinutes(600))

        val partial = FocusGoalPolicy.computeProgress(currentMinutes = 60, goalMinutes = 120, isDaily = true)
        assertEquals(0.5f, partial.progressRatio, 0.0001f)
        assertEquals(50, partial.percent)
        assertFalse(partial.isReached)
        assertEquals(60, partial.remainingMinutes)

        val exceeded = FocusGoalPolicy.computeProgress(currentMinutes = 150, goalMinutes = 120, isDaily = true)
        assertEquals(1.0f, exceeded.progressRatio, 0.0001f)
        assertEquals(125, exceeded.percent)
        assertTrue(exceeded.isReached)
        assertEquals(0, exceeded.remainingMinutes)

        val clampedGoal = FocusGoalPolicy.computeProgress(currentMinutes = 30, goalMinutes = 0, isDaily = false)
        assertEquals(FocusGoalPolicy.MIN_WEEKLY_GOAL_MINUTES, clampedGoal.goalMinutes)
        assertEquals(50, clampedGoal.percent)
    }
}
