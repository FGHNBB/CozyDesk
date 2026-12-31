package com.cozydesk.app.data.repository

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class LocalCalendarClockTest {

    @Test
    fun observeStartOfDayMillis_readsClockOncePerTickAndRollsOverAtMidnight() = runBlocking {
        val utc = ZoneOffset.UTC
        val day1Start = LocalDate.of(2026, 4, 10).atStartOfDay(utc).toInstant().toEpochMilli()
        val day2Start = LocalDate.of(2026, 4, 11).atStartOfDay(utc).toInstant().toEpochMilli()

        var nowMs = day2Start - 10_000L // 23:59:50 UTC
        var clockReads = 0
        val recordedDelays = mutableListOf<Long>()

        val clock = LocalCalendarClock(
            clockMillisProvider = {
                clockReads++
                nowMs
            },
            zoneIdProvider = { utc },
            delayFn = { ms ->
                recordedDelays.add(ms)
                nowMs += ms
            }
        )

        val emitted = clock.observeStartOfDayMillis().take(2).toList()

        assertEquals(listOf(day1Start, day2Start), emitted)
        assertEquals(listOf(10_500L), recordedDelays)
        // 每次循环仅读取一次时钟，彻底消除跨零点双次读表竞态
        assertEquals(2, clockReads)
    }

    @Test
    fun observeStartOfWeekMillis_sleepsDirectlyToNextMondayWithoutDailyWakeups() = runBlocking {
        val utc = ZoneOffset.UTC
        val monday1 = LocalDate.of(2026, 4, 6) // 周一
        val wednesday = LocalDate.of(2026, 4, 8) // 周三 12:00
        val monday2 = LocalDate.of(2026, 4, 13) // 下周一

        var nowMs = ZonedDateTime.of(wednesday.atTime(12, 0), utc).toInstant().toEpochMilli()
        val expectedMonday1Ms = monday1.atStartOfDay(utc).toInstant().toEpochMilli()
        val expectedMonday2Ms = monday2.atStartOfDay(utc).toInstant().toEpochMilli()
        val expectedDelayMs = (expectedMonday2Ms - nowMs) + LocalCalendarClock.ROLLOVER_SAFETY_BUFFER_MS
        val recordedDelays = mutableListOf<Long>()

        val clock = LocalCalendarClock(
            clockMillisProvider = { nowMs },
            zoneIdProvider = { utc },
            delayFn = { ms ->
                recordedDelays.add(ms)
                nowMs += ms
            }
        )

        val emitted = clock.observeStartOfWeekMillis().take(2).toList()

        assertEquals(listOf(expectedMonday1Ms, expectedMonday2Ms), emitted)
        // 周三中午 -> 下周一 00:00:00.500 = 4.5 天 + 500ms（绝不会每日唤醒）
        assertEquals(listOf(expectedDelayMs), recordedDelays)
    }

    @Test
    fun observeEpochDay_handlesSpringForward23HourDstDay() = runBlocking {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08 美国夏令时拨快：当日仅 23 小时
        val springDay = LocalDate.of(2026, 3, 8)
        val nextDay = springDay.plusDays(1)
        var nowMs = springDay.atStartOfDay(newYork).toInstant().toEpochMilli()
        val recordedDelays = mutableListOf<Long>()

        val clock = LocalCalendarClock(
            clockMillisProvider = { nowMs },
            zoneIdProvider = { newYork },
            delayFn = { ms ->
                recordedDelays.add(ms)
                nowMs += ms
            }
        )

        val emitted = clock.observeEpochDay().take(2).toList()

        assertEquals(listOf(springDay.toEpochDay(), nextDay.toEpochDay()), emitted)
        assertEquals(listOf(23L * 3_600_000L + 500L), recordedDelays)
    }

    @Test
    fun observeEpochDay_handlesFallBack25HourDstDay() = runBlocking {
        val newYork = ZoneId.of("America/New_York")
        // 2026-11-01 美国夏令时拨慢：当日共 25 小时
        val fallDay = LocalDate.of(2026, 11, 1)
        val nextDay = fallDay.plusDays(1)
        var nowMs = fallDay.atStartOfDay(newYork).toInstant().toEpochMilli()
        val recordedDelays = mutableListOf<Long>()

        val clock = LocalCalendarClock(
            clockMillisProvider = { nowMs },
            zoneIdProvider = { newYork },
            delayFn = { ms ->
                recordedDelays.add(ms)
                nowMs += ms
            }
        )

        val emitted = clock.observeEpochDay().take(2).toList()

        assertEquals(listOf(fallDay.toEpochDay(), nextDay.toEpochDay()), emitted)
        assertEquals(listOf(25L * 3_600_000L + 500L), recordedDelays)
    }

    @Test
    fun observeEpochDay_adaptsWhenZoneIdChangesAtRuntime() = runBlocking {
        val utc = ZoneOffset.UTC
        val tokyo = ZoneId.of("Asia/Tokyo") // UTC+9
        // 2026-04-10T20:00:00Z -> UTC 为 4/10，东京已进入 4/11 05:00
        val fixedInstantMs = Instant.parse("2026-04-10T20:00:00Z").toEpochMilli()
        var currentZone: ZoneId = utc
        val recordedDelays = mutableListOf<Long>()

        val clock = LocalCalendarClock(
            clockMillisProvider = { fixedInstantMs },
            zoneIdProvider = { currentZone },
            delayFn = { ms ->
                recordedDelays.add(ms)
                // 模拟用户在等待期间切换系统时区至东京
                currentZone = tokyo
            }
        )

        val emitted = clock.observeEpochDay().take(2).toList()

        assertEquals(
            listOf(
                LocalDate.of(2026, 4, 10).toEpochDay(),
                LocalDate.of(2026, 4, 11).toEpochDay()
            ),
            emitted
        )
        assertEquals(listOf(4L * 3_600_000L + 500L), recordedDelays)
    }

    @Test
    fun observeStartOfDayMillis_clampsMinimumDelayTo1000ms() = runBlocking {
        val utc = ZoneOffset.UTC
        val day2Start = LocalDate.of(2026, 4, 11).atStartOfDay(utc).toInstant().toEpochMilli()
        var nowMs = day2Start - 100L // 100ms + 500ms buffer = 600ms < 1000ms 下限
        val recordedDelays = mutableListOf<Long>()

        val clock = LocalCalendarClock(
            clockMillisProvider = { nowMs },
            zoneIdProvider = { utc },
            delayFn = { ms ->
                recordedDelays.add(ms)
                nowMs += ms
            }
        )

        val emitted = clock.observeStartOfDayMillis().take(2).toList()

        assertEquals(listOf(LocalCalendarClock.MIN_ROLLOVER_DELAY_MS), recordedDelays)
        assertEquals(day2Start, emitted[1])
    }

    @Test
    fun pureQueries_computeMondayStartAcrossSundayBoundaryAndMatchRepositoryCompanion() {
        val utc = ZoneOffset.UTC
        val monday = LocalDate.of(2026, 4, 6)
        val sunday = LocalDate.of(2026, 4, 12)
        val nextMonday = LocalDate.of(2026, 4, 13)

        val clock = LocalCalendarClock(
            clockMillisProvider = { ZonedDateTime.of(sunday.atTime(23, 59), utc).toInstant().toEpochMilli() },
            zoneIdProvider = { utc }
        )

        val expectedMondayMs = monday.atStartOfDay(utc).toInstant().toEpochMilli()
        assertEquals(sunday, clock.currentDate())
        assertEquals(sunday.toEpochDay(), clock.currentEpochDay())
        assertEquals(expectedMondayMs, clock.startOfWeekMillis(sunday))
        assertEquals(expectedMondayMs, clock.startOfWeekMillis(monday))
        assertEquals(nextMonday.atStartOfDay(utc).toInstant().toEpochMilli(), clock.startOfWeekMillis(nextMonday))
        assertEquals(
            FocusSessionRepository.startOfWeekMillis(sunday, utc),
            LocalCalendarClock.startOfWeekMillis(sunday, utc)
        )
    }
}
