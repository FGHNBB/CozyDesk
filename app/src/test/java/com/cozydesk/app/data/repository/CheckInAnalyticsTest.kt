package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.DailyCheckIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class CheckInAnalyticsTest {

    private val utcZone = ZoneOffset.UTC

    @Test
    fun calculateStats_emptyInput_returnsAllZeros() {
        val today = LocalDate.of(2026, 4, 10).toEpochDay()
        val stats = CheckInAnalytics.calculateStats(emptyList(), today)

        assertEquals(0, stats.currentStreak)
        assertEquals(0, stats.longestStreak)
        assertEquals(0, stats.totalDays)
        assertFalse(stats.isCheckedInToday)
    }

    @Test
    fun calculateStats_checkedInToday_countsConsecutiveDaysIncludingToday() {
        val today = LocalDate.of(2026, 4, 10).toEpochDay()
        val days = listOf(today - 2, today - 1, today)

        val stats = CheckInAnalytics.calculateStats(days, today)

        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.longestStreak)
        assertEquals(3, stats.totalDays)
        assertTrue(stats.isCheckedInToday)
    }

    @Test
    fun calculateStats_notCheckedInTodayButCheckedInYesterday_keepsStreakAlive() {
        val today = LocalDate.of(2026, 4, 10).toEpochDay()
        val days = listOf(today - 3, today - 2, today - 1)

        val stats = CheckInAnalytics.calculateStats(days, today)

        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.longestStreak)
        assertEquals(3, stats.totalDays)
        assertFalse(stats.isCheckedInToday)
    }

    @Test
    fun calculateStats_missedYesterdayAndToday_resetsCurrentStreakButPreservesLongest() {
        val today = LocalDate.of(2026, 4, 10).toEpochDay()
        val days = listOf(today - 5, today - 4, today - 3, today - 2)

        val stats = CheckInAnalytics.calculateStats(days, today)

        assertEquals(0, stats.currentStreak)
        assertEquals(4, stats.longestStreak)
        assertEquals(4, stats.totalDays)
        assertFalse(stats.isCheckedInToday)
    }

    @Test
    fun calculateStats_crossYearBoundary_countsContinuousStreakAccurately() {
        val d1 = LocalDate.of(2025, 12, 30).toEpochDay()
        val d2 = LocalDate.of(2025, 12, 31).toEpochDay()
        val d3 = LocalDate.of(2026, 1, 1).toEpochDay()
        val d4 = LocalDate.of(2026, 1, 2).toEpochDay()

        val stats = CheckInAnalytics.calculateStats(listOf(d4, d1, d3, d2), todayEpochDay = d4)

        assertEquals(4, stats.currentStreak)
        assertEquals(4, stats.longestStreak)
        assertEquals(4, stats.totalDays)
        assertTrue(stats.isCheckedInToday)
    }

    @Test
    fun calculateStats_leapYearBoundary_handlesFeb29Correctly() {
        val d1 = LocalDate.of(2024, 2, 28).toEpochDay()
        val d2 = LocalDate.of(2024, 2, 29).toEpochDay()
        val d3 = LocalDate.of(2024, 3, 1).toEpochDay()

        val stats = CheckInAnalytics.calculateStats(listOf(d1, d2, d3), todayEpochDay = d3)

        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.longestStreak)
        assertEquals(3, stats.totalDays)
        assertTrue(stats.isCheckedInToday)
    }

    @Test
    fun calculateStats_deduplicatesDaysAndComputesHistoricalLongestStreak() {
        val today = LocalDate.of(2026, 5, 20).toEpochDay()
        val days = listOf(
            // 历史最长 5 天连续
            today - 20, today - 19, today - 18, today - 17, today - 16,
            // 重复日期
            today - 18, today - 1, today,
            // 当前连续 2 天
            today - 1, today
        )

        val stats = CheckInAnalytics.calculateStats(days, today)

        assertEquals(2, stats.currentStreak)
        assertEquals(5, stats.longestStreak)
        assertEquals(7, stats.totalDays)
        assertTrue(stats.isCheckedInToday)
    }

    @Test
    fun computeHeatmapLevel_coversAllFiveLevelsAndBoundaryValues() {
        assertEquals(0, CheckInAnalytics.computeHeatmapLevel(checkedIn = false, focusMinutes = 0))
        assertEquals(0, CheckInAnalytics.computeHeatmapLevel(checkedIn = false, focusMinutes = -15))
        assertEquals(1, CheckInAnalytics.computeHeatmapLevel(checkedIn = true, focusMinutes = 0))
        assertEquals(1, CheckInAnalytics.computeHeatmapLevel(checkedIn = false, focusMinutes = 1))
        assertEquals(1, CheckInAnalytics.computeHeatmapLevel(checkedIn = true, focusMinutes = 24))
        assertEquals(2, CheckInAnalytics.computeHeatmapLevel(checkedIn = false, focusMinutes = 25))
        assertEquals(2, CheckInAnalytics.computeHeatmapLevel(checkedIn = true, focusMinutes = 59))
        assertEquals(3, CheckInAnalytics.computeHeatmapLevel(checkedIn = false, focusMinutes = 60))
        assertEquals(3, CheckInAnalytics.computeHeatmapLevel(checkedIn = true, focusMinutes = 119))
        assertEquals(4, CheckInAnalytics.computeHeatmapLevel(checkedIn = false, focusMinutes = 120))
        assertEquals(4, CheckInAnalytics.computeHeatmapLevel(checkedIn = true, focusMinutes = 240))
    }

    @Test
    fun build365DayHeatmap_generates365ContiguousDaysCombiningCheckInsAndFocusSessions() {
        val todayDate = LocalDate.of(2026, 6, 15)
        val today = todayDate.toEpochDay()
        val yesterday = today - 1
        val twoDaysAgo = today - 2
        val threeDaysAgo = today - 3

        val checkIns = listOf(
            DailyCheckIn(dateEpochDay = today, mood = CheckInMood.FOCUSED, note = "旧心得", updatedAt = 100L),
            DailyCheckIn(dateEpochDay = today, mood = CheckInMood.CALM, note = "更新后的心得", updatedAt = 200L),
            DailyCheckIn(dateEpochDay = threeDaysAgo, mood = CheckInMood.TIRED, note = "仅签到未专注", updatedAt = 150L)
        )
        val sessions = listOf(
            // today: 2 FOCUS (25m + 35m = 60m) + 1 STOPWATCH (60m) = 120m => level 4, 2 rounds
            FocusSessionEntity(
                taskId = 1L,
                mode = "FOCUS",
                durationSeconds = 25 * 60,
                completedAt = epochMillisAtNoon(todayDate)
            ),
            FocusSessionEntity(
                taskId = 1L,
                mode = "FOCUS",
                durationSeconds = 35 * 60,
                completedAt = epochMillisAtNoon(todayDate) + 3_600_000L
            ),
            FocusSessionEntity(
                taskId = null,
                mode = "STOPWATCH",
                durationSeconds = 60 * 60,
                completedAt = epochMillisAtNoon(todayDate) + 7_200_000L
            ),
            // yesterday: 75m => level 3, 1 round
            FocusSessionEntity(
                taskId = 2L,
                mode = "FOCUS",
                durationSeconds = 75 * 60,
                completedAt = epochMillisAtNoon(todayDate.minusDays(1))
            ),
            // twoDaysAgo: 30m => level 2, 1 round
            FocusSessionEntity(
                taskId = 2L,
                mode = "FOCUS",
                durationSeconds = 30 * 60,
                completedAt = epochMillisAtNoon(todayDate.minusDays(2))
            ),
            // invalid duration should be ignored
            FocusSessionEntity(
                taskId = null,
                mode = "FOCUS",
                durationSeconds = 0,
                completedAt = epochMillisAtNoon(todayDate.minusDays(4))
            )
        )

        val cells = CheckInAnalytics.build365DayHeatmap(
            checkIns = checkIns,
            sessions = sessions,
            todayEpochDay = today,
            zoneId = utcZone
        )

        assertEquals(CheckInAnalytics.HEATMAP_DAY_COUNT, cells.size)
        assertEquals(today - 364, cells.first().dateEpochDay)
        assertEquals(today, cells.last().dateEpochDay)
        for (i in 1 until cells.size) {
            assertEquals(cells[i - 1].dateEpochDay + 1L, cells[i].dateEpochDay)
        }

        val cellByDay = cells.associateBy { it.dateEpochDay }

        val todayCell = cellByDay.getValue(today)
        assertTrue(todayCell.checkedIn)
        assertEquals(CheckInMood.CALM, todayCell.mood)
        assertEquals("更新后的心得", todayCell.note)
        assertEquals(120, todayCell.focusMinutes)
        assertEquals(2, todayCell.focusRounds)
        assertEquals(4, todayCell.level)

        val yesterdayCell = cellByDay.getValue(yesterday)
        assertFalse(yesterdayCell.checkedIn)
        assertNull(yesterdayCell.mood)
        assertEquals(75, yesterdayCell.focusMinutes)
        assertEquals(1, yesterdayCell.focusRounds)
        assertEquals(3, yesterdayCell.level)

        val twoDaysAgoCell = cellByDay.getValue(twoDaysAgo)
        assertEquals(30, twoDaysAgoCell.focusMinutes)
        assertEquals(2, twoDaysAgoCell.level)

        val threeDaysAgoCell = cellByDay.getValue(threeDaysAgo)
        assertTrue(threeDaysAgoCell.checkedIn)
        assertEquals(0, threeDaysAgoCell.focusMinutes)
        assertEquals(1, threeDaysAgoCell.level)

        val fourDaysAgoCell = cellByDay.getValue(today - 4)
        assertFalse(fourDaysAgoCell.checkedIn)
        assertEquals(0, fourDaysAgoCell.focusMinutes)
        assertEquals(0, fourDaysAgoCell.level)
    }

    @Test
    fun buildRecentRecords_sortsDescendingJoinsFocusStatsAndRespectsLimit() {
        val baseDate = LocalDate.of(2026, 7, 1)
        val checkIns = (0..14).map { offset ->
            DailyCheckIn(
                dateEpochDay = baseDate.plusDays(offset.toLong()).toEpochDay(),
                mood = CheckInMood.entries[offset % CheckInMood.entries.size],
                note = "Day $offset note",
                updatedAt = 1000L + offset
            )
        } + DailyCheckIn(
            // 同日更新记录应覆盖旧版本
            dateEpochDay = baseDate.plusDays(14).toEpochDay(),
            mood = CheckInMood.FOCUSED,
            note = "Latest Day 14 note",
            updatedAt = 9999L
        )
        val sessions = listOf(
            FocusSessionEntity(
                taskId = 1L,
                mode = "FOCUS",
                durationSeconds = 50 * 60,
                completedAt = epochMillisAtNoon(baseDate.plusDays(14))
            ),
            FocusSessionEntity(
                taskId = 1L,
                mode = "FOCUS",
                durationSeconds = 25 * 60,
                completedAt = epochMillisAtNoon(baseDate.plusDays(14)) + 3_600_000L
            )
        )

        val recent = CheckInAnalytics.buildRecentRecords(
            checkIns = checkIns,
            sessions = sessions,
            zoneId = utcZone,
            limit = 5
        )

        assertEquals(5, recent.size)
        assertEquals(baseDate.plusDays(14).toEpochDay(), recent.first().checkIn.dateEpochDay)
        assertEquals("Latest Day 14 note", recent.first().checkIn.note)
        assertEquals(75, recent.first().focusMinutes)
        assertEquals(2, recent.first().focusRounds)
        assertEquals(baseDate.plusDays(10).toEpochDay(), recent.last().checkIn.dateEpochDay)
        for (i in 1 until recent.size) {
            assertTrue(recent[i - 1].checkIn.dateEpochDay > recent[i].checkIn.dateEpochDay)
        }
        assertTrue(CheckInAnalytics.buildRecentRecords(checkIns, sessions, utcZone, limit = 0).isEmpty())
    }

    private fun epochMillisAtNoon(date: LocalDate): Long =
        date.atTime(12, 0).toInstant(utcZone).toEpochMilli()
}
