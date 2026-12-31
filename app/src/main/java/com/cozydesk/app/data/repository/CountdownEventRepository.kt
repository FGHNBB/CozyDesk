package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.CountdownEventDao
import com.cozydesk.app.data.local.entity.CountdownEventEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.domain.model.CountdownEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 备考 / 重要节点倒数日仓库（Room `countdown_events` 表 + [LocalCalendarClock] 跨零点刷新）。
 * 严格维护「单焦点不变式」：任意时刻至多 1 个事件 `isFocus = true`。
 */
class CountdownEventRepository(
    private val countdownEventDao: CountdownEventDao,
    private val calendarClock: LocalCalendarClock = LocalCalendarClock()
) {
    fun observeAllEvents(): Flow<List<CountdownEvent>> =
        countdownEventDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    fun observeTodayEpochDay(): Flow<Long> = calendarClock.observeEpochDay()

    fun currentEpochDay(): Long = calendarClock.currentEpochDay()

    suspend fun addEvent(
        title: String,
        targetEpochDay: Long,
        tag: String?,
        isFocus: Boolean
    ): Long {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return -1L
        val now = calendarClock.nowMillis()
        val entity = CountdownEventEntity(
            id = 0L,
            title = cleanTitle,
            targetEpochDay = targetEpochDay,
            tag = tag?.trim()?.takeIf { it.isNotEmpty() },
            isFocus = isFocus,
            createdAt = now,
            updatedAt = now
        )
        return countdownEventDao.upsertWithSingleFocus(entity)
    }

    suspend fun updateEvent(event: CountdownEvent) {
        val cleanTitle = event.title.trim()
        if (event.id <= 0L || cleanTitle.isEmpty()) return
        val now = calendarClock.nowMillis()
        countdownEventDao.upsertWithSingleFocus(
            CountdownEventEntity(
                id = event.id,
                title = cleanTitle,
                targetEpochDay = event.targetEpochDay,
                tag = event.tag?.trim()?.takeIf { it.isNotEmpty() },
                isFocus = event.isFocus,
                createdAt = event.createdAt,
                updatedAt = now
            )
        )
    }

    suspend fun setFocusEvent(eventId: Long) {
        if (eventId <= 0L) return
        countdownEventDao.setSingleFocus(id = eventId, updatedAt = calendarClock.nowMillis())
    }

    suspend fun clearFocusEvent() {
        countdownEventDao.clearAllFocus(updatedAt = calendarClock.nowMillis())
    }

    suspend fun deleteEvent(eventId: Long) {
        if (eventId <= 0L) return
        countdownEventDao.deleteById(eventId)
    }
}
