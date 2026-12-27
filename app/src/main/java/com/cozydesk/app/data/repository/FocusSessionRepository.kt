package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.FocusSessionDao
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.domain.model.TodayFocusStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import java.time.ZoneId

/**
 * 每日专注记录与统计仓库（Room `focus_sessions` 表封装）。
 * 按本地自然日 00:00 起始响应式汇总今日番茄数与专注总时长，并支持跨零点自动刷新。
 */
class FocusSessionRepository(
    private val focusSessionDao: FocusSessionDao
) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayStats(): Flow<TodayFocusStats> {
        return localStartOfDayFlow().flatMapLatest { startOfDayMillis ->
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

    suspend fun recordSession(
        taskId: Long?,
        mode: String,
        durationSeconds: Int,
        completedAt: Long = System.currentTimeMillis()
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

    /**
     * 发射当前本地自然日 00:00 时间戳，并在次日零点到来时自动发射新一天起始时间戳。
     */
    private fun localStartOfDayFlow(): Flow<Long> = flow {
        while (true) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val startOfToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            emit(startOfToday)
            val delayMs = (startOfTomorrow - System.currentTimeMillis() + 500L).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }
}
