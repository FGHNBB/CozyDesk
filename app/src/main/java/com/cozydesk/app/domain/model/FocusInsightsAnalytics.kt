package com.cozydesk.app.domain.model

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * 专注洞察时间范围筛选（PRD #3）。
 */
enum class InsightsTimeRange(
    val days: Int,
    val label: String
) {
    LAST_7_DAYS(7, "近 7 天"),
    LAST_30_DAYS(30, "近 30 天"),
    LAST_90_DAYS(90, "近 90 天")
}

/**
 * 专注时长趋势统计口径（PRD #3）。
 * 默认包含「全部专注 + 正计时」；可切换为「仅番茄专注」。
 */
enum class InsightsSessionFilter(
    val label: String,
    val shortLabel: String
) {
    ALL("全部专注 + 正计时", "全部"),
    FOCUS_ONLY("仅番茄专注", "仅番茄")
}

/**
 * 纯领域层的专注会话快照（与 Room Entity 解耦，便于纯 JVM 单测）。
 */
data class FocusSessionRecord(
    val taskId: Long? = null,
    val mode: String,
    val durationSeconds: Int,
    val completedAt: Long
)

/**
 * 每日专注与每周专注目标的范围钳位策略（PRD #3）。
 */
object FocusGoalPolicy {
    const val DEFAULT_DAILY_GOAL_MINUTES: Int = 120
    const val MIN_DAILY_GOAL_MINUTES: Int = 15
    const val MAX_DAILY_GOAL_MINUTES: Int = 720
    const val DAILY_STEP_MINUTES: Int = 15

    const val DEFAULT_WEEKLY_GOAL_MINUTES: Int = 600
    const val MIN_WEEKLY_GOAL_MINUTES: Int = 60
    const val MAX_WEEKLY_GOAL_MINUTES: Int = 5040
    const val WEEKLY_STEP_MINUTES: Int = 30

    fun clampDailyGoalMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_DAILY_GOAL_MINUTES, MAX_DAILY_GOAL_MINUTES)

    fun clampWeeklyGoalMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_WEEKLY_GOAL_MINUTES, MAX_WEEKLY_GOAL_MINUTES)

    fun computeProgress(currentMinutes: Int, goalMinutes: Int, isDaily: Boolean): FocusGoalProgress {
        val safeCurrent = currentMinutes.coerceAtLeast(0)
        val safeGoal = if (isDaily) clampDailyGoalMinutes(goalMinutes) else clampWeeklyGoalMinutes(goalMinutes)
        return FocusGoalProgress(
            currentMinutes = safeCurrent,
            goalMinutes = safeGoal
        )
    }
}

/**
 * 目标达成进度（每日/每周共用）。
 */
data class FocusGoalProgress(
    val currentMinutes: Int,
    val goalMinutes: Int
) {
    val safeGoalMinutes: Int
        get() = goalMinutes.coerceAtLeast(1)

    /** 0f..1f 钳位比例，供进度条/环形图渲染。 */
    val progressRatio: Float
        get() = (currentMinutes.coerceAtLeast(0).toFloat() / safeGoalMinutes.toFloat()).coerceIn(0f, 1f)

    /** 真实完成百分比（可超过 100%）。 */
    val percent: Int
        get() = ((currentMinutes.coerceAtLeast(0).toFloat() / safeGoalMinutes.toFloat()) * 100f).roundToInt()

    val isReached: Boolean
        get() = currentMinutes >= safeGoalMinutes

    val remainingMinutes: Int
        get() = (safeGoalMinutes - currentMinutes.coerceAtLeast(0)).coerceAtLeast(0)
}

/**
 * 趋势柱状图单日聚合明细。
 */
data class DailyFocusBar(
    val dateEpochDay: Long,
    val totalSeconds: Int = 0,
    val focusRounds: Int = 0,
    val stopwatchCount: Int = 0
) {
    val totalMinutes: Int
        get() = totalSeconds.coerceAtLeast(0) / 60

    val sessionCount: Int
        get() = focusRounds + stopwatchCount

    val hasActivity: Boolean
        get() = totalSeconds > 0
}

/**
 * 学科/标签分布切片（空标签或已删除任务统一归入「未分类」）。
 */
data class SubjectDistributionSlice(
    val subjectTag: String,
    val totalSeconds: Int,
    val sessionCount: Int,
    val share: Float
) {
    val totalMinutes: Int
        get() = totalSeconds.coerceAtLeast(0) / 60

    val percent: Int
        get() = (share.coerceIn(0f, 1f) * 100f).roundToInt()
}

/**
 * 24 小时高效时段分桶（0..23 时）。
 */
data class HourlyProductivityBucket(
    val hour: Int,
    val sessionCount: Int = 0,
    val totalSeconds: Int = 0
) {
    val totalMinutes: Int
        get() = totalSeconds.coerceAtLeast(0) / 60
}

/**
 * 专注洞察页完整聚合快照。
 */
data class FocusInsightsSnapshot(
    val range: InsightsTimeRange,
    val filter: InsightsSessionFilter,
    val totalSeconds: Int = 0,
    val totalRounds: Int = 0,
    val totalStopwatchSessions: Int = 0,
    val totalSessions: Int = 0,
    val activeDays: Int = 0,
    val dailyBars: List<DailyFocusBar> = emptyList(),
    val subjectSlices: List<SubjectDistributionSlice> = emptyList(),
    val hourlyBuckets: List<HourlyProductivityBucket> = emptyList(),
    val peakHour: Int? = null
) {
    val totalMinutes: Int
        get() = totalSeconds.coerceAtLeast(0) / 60

    val avgDailyMinutes: Int
        get() = if (range.days <= 0) 0 else (totalSeconds.coerceAtLeast(0) / 60f / range.days).roundToInt()

    val avgActiveDayMinutes: Int
        get() = if (activeDays <= 0) 0 else (totalSeconds.coerceAtLeast(0) / 60f / activeDays).roundToInt()

    val isEmpty: Boolean
        get() = totalSessions == 0 || totalSeconds <= 0

    val peakBucket: HourlyProductivityBucket?
        get() = peakHour?.let { target -> hourlyBuckets.firstOrNull { it.hour == target } }
}

/**
 * CozyDesk Insights 2.0 纯 JVM 统计引擎（PRD #3）。
 */
object FocusInsightsAnalytics {

    const val UNCATEGORIZED_TAG: String = "未分类"
    private const val MODE_FOCUS: String = "FOCUS"
    private const val MODE_STOPWATCH: String = "STOPWATCH"
    private const val HOURS_PER_DAY: Int = 24

    /**
     * 判断单条会话是否属于当前统计口径。
     */
    fun matchesFilter(session: FocusSessionRecord, filter: InsightsSessionFilter): Boolean {
        if (session.durationSeconds <= 0) return false
        val normalized = normalizeMode(session.mode)
        return when (filter) {
            InsightsSessionFilter.ALL -> normalized == MODE_FOCUS || normalized == MODE_STOPWATCH
            InsightsSessionFilter.FOCUS_ONLY -> normalized == MODE_FOCUS
        }
    }

    /**
     * 构建指定时间范围与口径下的全部专注洞察指标与图表数据。
     */
    fun buildSnapshot(
        sessions: List<FocusSessionRecord>,
        tasksById: Map<Long, StudyTask>,
        todayEpochDay: Long,
        range: InsightsTimeRange = InsightsTimeRange.LAST_7_DAYS,
        filter: InsightsSessionFilter = InsightsSessionFilter.ALL,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FocusInsightsSnapshot {
        val startEpochDay = todayEpochDay - (range.days - 1).toLong()
        val dailyAccumulators = mutableMapOf<Long, MutableDailyAccumulator>()
        val subjectAccumulators = mutableMapOf<String, MutableSubjectAccumulator>()
        val hourlyCounts = IntArray(HOURS_PER_DAY)
        val hourlySeconds = IntArray(HOURS_PER_DAY)

        var totalSeconds = 0
        var totalRounds = 0
        var totalStopwatchSessions = 0
        var totalSessions = 0

        for (session in sessions) {
            if (!matchesFilter(session, filter)) continue
            val zoned = Instant.ofEpochMilli(session.completedAt).atZone(zoneId)
            val epochDay = zoned.toLocalDate().toEpochDay()
            if (epochDay < startEpochDay || epochDay > todayEpochDay) continue

            val mode = normalizeMode(session.mode)
            val isFocus = mode == MODE_FOCUS
            val isStopwatch = mode == MODE_STOPWATCH

            totalSeconds += session.durationSeconds
            totalSessions++
            if (isFocus) totalRounds++
            if (isStopwatch) totalStopwatchSessions++

            // 1. 按日聚合
            val dayAcc = dailyAccumulators.getOrPut(epochDay) { MutableDailyAccumulator() }
            dayAcc.totalSeconds += session.durationSeconds
            if (isFocus) dayAcc.focusRounds++
            if (isStopwatch) dayAcc.stopwatchCount++

            // 2. 按学科/标签聚合（已删除任务或空标签均归入「未分类」）
            val resolvedTag = resolveSubjectTag(session.taskId, tasksById)
            val tagAcc = subjectAccumulators.getOrPut(resolvedTag) { MutableSubjectAccumulator() }
            tagAcc.totalSeconds += session.durationSeconds
            tagAcc.sessionCount++

            // 3. 按 24 小时分桶
            val hour = zoned.hour.coerceIn(0, HOURS_PER_DAY - 1)
            hourlyCounts[hour]++
            hourlySeconds[hour] += session.durationSeconds
        }

        val dailyBars = List(range.days) { offset ->
            val day = startEpochDay + offset.toLong()
            val acc = dailyAccumulators[day]
            DailyFocusBar(
                dateEpochDay = day,
                totalSeconds = acc?.totalSeconds ?: 0,
                focusRounds = acc?.focusRounds ?: 0,
                stopwatchCount = acc?.stopwatchCount ?: 0
            )
        }

        val activeDays = dailyBars.count { it.hasActivity }

        val subjectSlices = if (totalSeconds <= 0) {
            emptyList()
        } else {
            subjectAccumulators.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, MutableSubjectAccumulator>> { it.value.totalSeconds }
                        .thenBy { it.key == UNCATEGORIZED_TAG }
                        .thenBy { it.key }
                )
                .map { (tag, acc) ->
                    SubjectDistributionSlice(
                        subjectTag = tag,
                        totalSeconds = acc.totalSeconds,
                        sessionCount = acc.sessionCount,
                        share = (acc.totalSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
                    )
                }
        }

        val hourlyBuckets = List(HOURS_PER_DAY) { hour ->
            HourlyProductivityBucket(
                hour = hour,
                sessionCount = hourlyCounts[hour],
                totalSeconds = hourlySeconds[hour]
            )
        }

        val peakHour = hourlyBuckets
            .filter { it.sessionCount > 0 || it.totalSeconds > 0 }
            .maxWithOrNull(
                compareBy<HourlyProductivityBucket> { it.sessionCount }
                    .thenBy { it.totalSeconds }
                    .thenByDescending { it.hour } // 同次数同时长取更早小时
            )
            ?.hour

        return FocusInsightsSnapshot(
            range = range,
            filter = filter,
            totalSeconds = totalSeconds,
            totalRounds = totalRounds,
            totalStopwatchSessions = totalStopwatchSessions,
            totalSessions = totalSessions,
            activeDays = activeDays,
            dailyBars = dailyBars,
            subjectSlices = subjectSlices,
            hourlyBuckets = hourlyBuckets,
            peakHour = peakHour
        )
    }

    /**
     * 解析专注会话所属学科标签：
     * - `taskId == null` -> 「未分类」
     * - 任务已被删除（`tasksById[taskId] == null`）-> 「未分类」
     * - 任务标签为空或全空白 -> 「未分类」
     */
    fun resolveSubjectTag(taskId: Long?, tasksById: Map<Long, StudyTask>): String {
        if (taskId == null) return UNCATEGORIZED_TAG
        val task = tasksById[taskId] ?: return UNCATEGORIZED_TAG
        return task.subjectTag?.trim()?.takeIf { it.isNotEmpty() } ?: UNCATEGORIZED_TAG
    }

    /**
     * 格式化高效时段区间标签（如 `20:00 – 20:59`）。
     */
    fun formatHourRange(hour: Int): String {
        val safe = hour.coerceIn(0, 23)
        return "%02d:00–%02d:59".format(safe, safe)
    }

    /**
     * 友好格式化分钟数（如 `45 分钟`、`2 小时`、`1 小时 35 分钟`）。
     */
    fun formatMinutesCompact(totalMinutes: Int): String = when {
        totalMinutes <= 0 -> "0 分钟"
        totalMinutes < 60 -> "$totalMinutes 分钟"
        totalMinutes % 60 == 0 -> "${totalMinutes / 60} 小时"
        else -> "${totalMinutes / 60} 小时 ${totalMinutes % 60} 分钟"
    }

    private fun normalizeMode(raw: String): String = raw.trim().uppercase()

    private class MutableDailyAccumulator {
        var totalSeconds: Int = 0
        var focusRounds: Int = 0
        var stopwatchCount: Int = 0
    }

    private class MutableSubjectAccumulator {
        var totalSeconds: Int = 0
        var sessionCount: Int = 0
    }
}
