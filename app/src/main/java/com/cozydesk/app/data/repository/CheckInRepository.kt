package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.DailyCheckInDao
import com.cozydesk.app.data.local.dao.FocusSessionDao
import com.cozydesk.app.data.local.entity.DailyCheckInEntity
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.RecentCheckInRecord
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 签到统计与 365 天热力图纯 JVM 算法集合。
 */
object CheckInAnalytics {

    const val HEATMAP_DAY_COUNT: Int = 365
    private const val FOCUS_MODE_NAME: String = "FOCUS"

    data class DailyFocusAggregate(
        val totalSeconds: Int = 0,
        val focusRounds: Int = 0
    ) {
        val focusMinutes: Int
            get() = totalSeconds.coerceAtLeast(0) / 60
    }

    /**
     * 计算连续打卡、历史最长连续与累计打卡统计。
     * - 当前连续：今日已打卡从今日向前累计；今日未打卡但昨日已打卡则从昨日向前累计；否则为 0。
     * - 历史最长：按去重升序 `epochDay` 精准计算（跨月/跨年/闰年无误）。
     */
    fun calculateStats(
        checkInEpochDays: Collection<Long>,
        todayEpochDay: Long
    ): CheckInStats {
        if (checkInEpochDays.isEmpty()) return CheckInStats()
        val daySet = checkInEpochDays.toSet()
        val isCheckedInToday = todayEpochDay in daySet

        var currentStreak = 0
        var cursor = if (isCheckedInToday) todayEpochDay else todayEpochDay - 1L
        while (cursor in daySet) {
            currentStreak++
            cursor--
        }

        val sortedDays = daySet.sorted()
        var longestStreak = 0
        var activeRun = 0
        var previousDay: Long? = null
        for (day in sortedDays) {
            activeRun = if (previousDay != null && day == previousDay + 1L) {
                activeRun + 1
            } else {
                1
            }
            if (activeRun > longestStreak) {
                longestStreak = activeRun
            }
            previousDay = day
        }

        return CheckInStats(
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            totalDays = daySet.size,
            isCheckedInToday = isCheckedInToday
        )
    }

    /**
     * 将当日签到状态与专注分钟数映射到 `0..4` 热力图分档。
     */
    fun computeHeatmapLevel(checkedIn: Boolean, focusMinutes: Int): Int {
        val safeMinutes = focusMinutes.coerceAtLeast(0)
        return when {
            safeMinutes >= 120 -> 4
            safeMinutes >= 60 -> 3
            safeMinutes >= 25 -> 2
            safeMinutes >= 1 || checkedIn -> 1
            else -> 0
        }
    }

    /**
     * 按本地自然日聚合专注时长（秒）与番茄完成轮数（`mode == "FOCUS"`）。
     */
    fun aggregateDailyFocus(
        sessions: List<FocusSessionEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<Long, DailyFocusAggregate> {
        if (sessions.isEmpty()) return emptyMap()
        val result = mutableMapOf<Long, DailyFocusAggregate>()
        for (session in sessions) {
            if (session.durationSeconds <= 0) continue
            val epochDay = Instant.ofEpochMilli(session.completedAt)
                .atZone(zoneId)
                .toLocalDate()
                .toEpochDay()
            val current = result[epochDay] ?: DailyFocusAggregate()
            val addedRounds = if (session.mode == FOCUS_MODE_NAME) 1 else 0
            result[epochDay] = DailyFocusAggregate(
                totalSeconds = current.totalSeconds + session.durationSeconds,
                focusRounds = current.focusRounds + addedRounds
            )
        }
        return result
    }

    /**
     * 构建从 `todayEpochDay - 364` 到 `todayEpochDay` 的 365 天升序热力图单元格列表。
     */
    fun build365DayHeatmap(
        checkIns: List<DailyCheckIn>,
        sessions: List<FocusSessionEntity>,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<HeatmapCell> {
        val checkInByDay = deduplicateLatestByDay(checkIns)
        val focusByDay = aggregateDailyFocus(sessions, zoneId)
        val startEpochDay = todayEpochDay - (HEATMAP_DAY_COUNT - 1).toLong()

        return List(HEATMAP_DAY_COUNT) { offset ->
            val day = startEpochDay + offset.toLong()
            val checkIn = checkInByDay[day]
            val focus = focusByDay[day]
            val focusMinutes = focus?.focusMinutes ?: 0
            val focusRounds = focus?.focusRounds ?: 0
            val checkedIn = checkIn != null
            HeatmapCell(
                dateEpochDay = day,
                focusMinutes = focusMinutes,
                focusRounds = focusRounds,
                checkedIn = checkedIn,
                mood = checkIn?.mood,
                note = checkIn?.note.orEmpty(),
                level = computeHeatmapLevel(checkedIn = checkedIn, focusMinutes = focusMinutes)
            )
        }
    }

    /**
     * 构建倒序最近签到记录列表，并关联当日专注分钟数与番茄轮数。
     */
    fun buildRecentRecords(
        checkIns: List<DailyCheckIn>,
        sessions: List<FocusSessionEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 10
    ): List<RecentCheckInRecord> {
        if (limit <= 0 || checkIns.isEmpty()) return emptyList()
        val deduped = deduplicateLatestByDay(checkIns)
            .values
            .sortedByDescending { it.dateEpochDay }
            .take(limit)
        val focusByDay = aggregateDailyFocus(sessions, zoneId)

        return deduped.map { checkIn ->
            val focus = focusByDay[checkIn.dateEpochDay]
            RecentCheckInRecord(
                checkIn = checkIn,
                focusMinutes = focus?.focusMinutes ?: 0,
                focusRounds = focus?.focusRounds ?: 0
            )
        }
    }

    private fun deduplicateLatestByDay(checkIns: List<DailyCheckIn>): Map<Long, DailyCheckIn> {
        val byDay = mutableMapOf<Long, DailyCheckIn>()
        for (checkIn in checkIns) {
            val existing = byDay[checkIn.dateEpochDay]
            if (existing == null || checkIn.updatedAt >= existing.updatedAt) {
                byDay[checkIn.dateEpochDay] = checkIn
            }
        }
        return byDay
    }
}

/**
 * 每日签到打卡与热力图统计仓库（Room `daily_check_ins` + `focus_sessions`）。
 */
class CheckInRepository(
    private val dailyCheckInDao: DailyCheckInDao,
    private val focusSessionDao: FocusSessionDao,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() }
) {

    fun observeAllCheckIns(): Flow<List<DailyCheckIn>> =
        dailyCheckInDao.observeAllDesc().map { list -> list.map { it.toDomain() } }

    suspend fun getAllCheckIns(): List<DailyCheckIn> =
        dailyCheckInDao.getAllDesc().map { it.toDomain() }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayCheckIn(): Flow<DailyCheckIn?> =
        localEpochDayFlow().flatMapLatest { todayEpochDay ->
            dailyCheckInDao.observeByDate(todayEpochDay).map { it?.toDomain() }
        }

    fun observeStats(): Flow<CheckInStats> =
        combine(
            dailyCheckInDao.observeAllDesc(),
            localEpochDayFlow()
        ) { entities, todayEpochDay ->
            CheckInAnalytics.calculateStats(
                checkInEpochDays = entities.map { it.dateEpochDay },
                todayEpochDay = todayEpochDay
            )
        }

    fun observeHeatmap365(): Flow<List<HeatmapCell>> =
        combine(
            observeAllCheckIns(),
            focusSessionDao.observeAllSessions(),
            localEpochDayFlow()
        ) { checkIns, sessions, todayEpochDay ->
            CheckInAnalytics.build365DayHeatmap(
                checkIns = checkIns,
                sessions = sessions,
                todayEpochDay = todayEpochDay,
                zoneId = zoneIdProvider()
            )
        }

    fun observeRecentRecords(limit: Int = 10): Flow<List<RecentCheckInRecord>> =
        combine(
            observeAllCheckIns(),
            focusSessionDao.observeAllSessions()
        ) { checkIns, sessions ->
            CheckInAnalytics.buildRecentRecords(
                checkIns = checkIns,
                sessions = sessions,
                zoneId = zoneIdProvider(),
                limit = limit
            )
        }

    suspend fun saveCheckIn(
        mood: CheckInMood,
        note: String,
        dateEpochDay: Long = currentEpochDay()
    ) {
        dailyCheckInDao.upsert(
            DailyCheckInEntity(
                dateEpochDay = dateEpochDay,
                mood = mood.name,
                note = note.trim(),
                updatedAt = clockMillisProvider()
            )
        )
    }

    private fun currentEpochDay(): Long {
        val zone = zoneIdProvider()
        return Instant.ofEpochMilli(clockMillisProvider()).atZone(zone).toLocalDate().toEpochDay()
    }

    /**
     * 发射当前本地自然日 `epochDay`，并在次日零点自动刷新。
     */
    private fun localEpochDayFlow(): Flow<Long> = flow {
        while (true) {
            val zone = zoneIdProvider()
            val nowMs = clockMillisProvider()
            val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            emit(today.toEpochDay())
            val startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val delayMs = (startOfTomorrow - nowMs + 500L).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }
}
