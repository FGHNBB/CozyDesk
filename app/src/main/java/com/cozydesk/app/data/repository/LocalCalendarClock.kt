package com.cozydesk.app.data.repository

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * 纯 JVM 本地日历时钟与跨零点/跨周边界刷新源：
 * - 统一注入 `clockMillisProvider`、`zoneIdProvider` 与 `delayFn`，便于纯单测验证午夜、周一、DST（23h/25h）及切时区；
 * - 每次刷新循环仅读取一次 `nowMs` 与 `zone`，彻底消除跨零点双次读表竞态；
 * - 周起始流直接休眠至下周一零点，避免每日无谓唤醒。
 */
class LocalCalendarClock(
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {
    fun nowMillis(): Long = clockMillisProvider()

    fun zoneId(): ZoneId = zoneIdProvider()

    fun currentDate(): LocalDate =
        Instant.ofEpochMilli(nowMillis()).atZone(zoneId()).toLocalDate()

    fun currentEpochDay(): Long = currentDate().toEpochDay()

    fun startOfDayMillis(
        date: LocalDate,
        zoneId: ZoneId = this.zoneId()
    ): Long = COMPANION_START_OF_DAY(date, zoneId)

    fun startOfWeekMillis(
        date: LocalDate,
        zoneId: ZoneId = this.zoneId()
    ): Long = COMPANION_START_OF_WEEK(date, zoneId)

    /**
     * 发射当前本地自然日 00:00 时间戳，并在次日零点到来时自动刷新。
     */
    fun observeStartOfDayMillis(): Flow<Long> = observeRollover(
        computeValue = { today, zone -> Companion.startOfDayMillis(today, zone) },
        computeNextBoundaryMs = { today, zone -> Companion.startOfDayMillis(today.plusDays(1), zone) }
    )

    /**
     * 发射当前本地自然周（周一 00:00）起始时间戳，并在下周一零点到来时自动刷新。
     */
    fun observeStartOfWeekMillis(): Flow<Long> = observeRollover(
        computeValue = { today, zone -> Companion.startOfWeekMillis(today, zone) },
        computeNextBoundaryMs = { today, zone ->
            val nextMonday = today
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .plusWeeks(1)
            Companion.startOfDayMillis(nextMonday, zone)
        }
    )

    /**
     * 发射当前本地自然日 `epochDay`，并在次日零点到来时自动刷新。
     */
    fun observeEpochDay(): Flow<Long> = observeRollover(
        computeValue = { today, _ -> today.toEpochDay() },
        computeNextBoundaryMs = { today, zone -> Companion.startOfDayMillis(today.plusDays(1), zone) }
    )

    private fun <T> observeRollover(
        computeValue: (LocalDate, ZoneId) -> T,
        computeNextBoundaryMs: (LocalDate, ZoneId) -> Long
    ): Flow<T> = flow {
        while (true) {
            val zone = zoneIdProvider()
            val nowMs = clockMillisProvider()
            val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            emit(computeValue(today, zone))
            val nextBoundaryMs = computeNextBoundaryMs(today, zone)
            val delayMs = (nextBoundaryMs - nowMs + ROLLOVER_SAFETY_BUFFER_MS)
                .coerceAtLeast(MIN_ROLLOVER_DELAY_MS)
            delayFn(delayMs)
        }
    }

    companion object {
        const val ROLLOVER_SAFETY_BUFFER_MS: Long = 500L
        const val MIN_ROLLOVER_DELAY_MS: Long = 1_000L

        private val COMPANION_START_OF_DAY: (LocalDate, ZoneId) -> Long = { date, zone ->
            date.atStartOfDay(zone).toInstant().toEpochMilli()
        }

        private val COMPANION_START_OF_WEEK: (LocalDate, ZoneId) -> Long = { date, zone ->
            date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
        }

        fun startOfDayMillis(
            date: LocalDate,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long = COMPANION_START_OF_DAY(date, zoneId)

        fun startOfWeekMillis(
            date: LocalDate,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long = COMPANION_START_OF_WEEK(date, zoneId)
    }
}
