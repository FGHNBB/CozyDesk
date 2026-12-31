package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.FocusSessionDao
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.domain.model.TodayFocusStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/**
 * 每日专注记录与统计仓库（Room `focus_sessions` 表封装）。
 * 按本地自然日 00:00 起始响应式汇总今日番茄数与专注总时长，并复用 [LocalCalendarClock] 跨零点/跨周自动刷新。
 */
class FocusSessionRepository(
    private val focusSessionDao: FocusSessionDao,
    private val calendarClock: LocalCalendarClock = LocalCalendarClock()
) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayStats(): Flow<TodayFocusStats> {
        return calendarClock.observeStartOfDayMillis().flatMapLatest { startOfDayMillis ->
            combine(
                focusSessionDao.observeTodayCompletedPomodoroCount(startOfDayMillis),
                focusSessionDao.observeTodayFocusTotalSeconds(startOfDayMillis)
            ) { pomodoroCount, totalSeconds ->
                TodayFocusStats(
                    completedPomodoros = pomodoroCount,
                    totalFocusSeconds = totalSeconds
                )
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeWeeklyFocusMinutes(): Flow<Int> {
        return calendarClock.observeStartOfWeekMillis().flatMapLatest { startOfWeekMillis ->
            focusSessionDao.observeFocusTotalSecondsSince(startOfWeekMillis)
                .map { totalSeconds -> totalSeconds.coerceAtLeast(0) / 60 }
        }
    }

    fun observeAllSessions(): Flow<List<FocusSessionEntity>> =
        focusSessionDao.observeAllSessions()

    suspend fun getAllSessions(): List<FocusSessionEntity> =
        focusSessionDao.getAllSessions()

    suspend fun insertAll(sessions: List<FocusSessionEntity>) {
        if (sessions.isNotEmpty()) {
            focusSessionDao.insertAll(sessions)
        }
    }

    suspend fun deleteAll() {
        focusSessionDao.deleteAll()
    }

    suspend fun recordSession(
        taskId: Long?,
        mode: String,
        durationSeconds: Int,
        completedAt: Long = calendarClock.nowMillis()
    ) {
        if (durationSeconds <= 0) return
        focusSessionDao.insertSession(
            FocusSessionEntity(
                taskId = taskId,
                mode = mode,
                durationSeconds = durationSeconds,
                completedAt = completedAt
            )
        )
    }

    companion object {
        fun startOfWeekMillis(
            date: LocalDate,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long = LocalCalendarClock.startOfWeekMillis(date, zoneId)
    }
}
