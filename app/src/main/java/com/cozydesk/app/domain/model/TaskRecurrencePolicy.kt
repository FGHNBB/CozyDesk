package com.cozydesk.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * 重复待办核心纯 Kotlin 策略模块（PRD #6，零 Android 依赖，便于纯 JVM 单测）：
 * - 位掩码约定：Mon = bit 0 (`1 shl 0`) .. Sun = bit 6 (`1 shl 6`)，合法全集为 `0..127`；
 * - 提供触发日判定、跨天/跨周安全重置判定、下次触发日期标签、重复徽章文案以及同组排序重算。
 */
object TaskRecurrencePolicy {

    const val WEEKDAYS_MASK: Int = 0b0011111 // Mon..Fri
    const val ALL_DAYS_MASK: Int = 0b1111111 // Mon..Sun

    val ORDERED_DAYS: List<DayOfWeek> = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY
    )

    fun dayBit(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)

    fun sanitizeMask(mask: Int): Int = mask and ALL_DAYS_MASK

    fun isDaySelected(mask: Int, dayOfWeek: DayOfWeek): Boolean =
        (sanitizeMask(mask) and dayBit(dayOfWeek)) != 0

    fun toggleDay(mask: Int, dayOfWeek: DayOfWeek): Int =
        sanitizeMask(mask) xor dayBit(dayOfWeek)

    fun dayShortLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "一"
        DayOfWeek.TUESDAY -> "二"
        DayOfWeek.WEDNESDAY -> "三"
        DayOfWeek.THURSDAY -> "四"
        DayOfWeek.FRIDAY -> "五"
        DayOfWeek.SATURDAY -> "六"
        DayOfWeek.SUNDAY -> "日"
    }

    fun dayLabel(dayOfWeek: DayOfWeek): String = "周${dayShortLabel(dayOfWeek)}"

    fun selectedDays(mask: Int): List<DayOfWeek> {
        val safe = sanitizeMask(mask)
        return ORDERED_DAYS.filter { (safe and dayBit(it)) != 0 }
    }

    /**
     * 按规则归一化重复星期位掩码。
     * - `WEEKLY` 若未指定掩码，则锚定 `anchorDayOfWeek`；若多选则仅保留首个选中日；
     * - `CUSTOM_WEEKDAYS` 保留合法 `bit0..bit6`。
     */
    fun normalizeMaskForRule(
        rule: TaskRepeatRule,
        mask: Int,
        anchorDayOfWeek: DayOfWeek
    ): Int = when (rule) {
        TaskRepeatRule.NONE -> 0
        TaskRepeatRule.DAILY -> ALL_DAYS_MASK
        TaskRepeatRule.WEEKDAYS -> WEEKDAYS_MASK
        TaskRepeatRule.WEEKLY -> {
            val firstSelected = selectedDays(mask).firstOrNull() ?: anchorDayOfWeek
            dayBit(firstSelected)
        }
        TaskRepeatRule.CUSTOM_WEEKDAYS -> sanitizeMask(mask)
    }

    fun resolveWeeklyAnchorDay(
        task: StudyTask,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DayOfWeek {
        selectedDays(task.repeatDaysMask).firstOrNull()?.let { return it }
        return Instant.ofEpochMilli(task.createdAt).atZone(zoneId).toLocalDate().dayOfWeek
    }

    /**
     * 判断任务在给定日期是否应出现在今日列表中。
     * 非重复任务（`NONE`）始终视为今日待办。
     */
    fun isDueOn(
        task: StudyTask,
        epochDay: Long,
        dayOfWeek: DayOfWeek = LocalDate.ofEpochDay(epochDay).dayOfWeek,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean = when (task.repeatRule) {
        TaskRepeatRule.NONE -> true
        TaskRepeatRule.DAILY -> true
        TaskRepeatRule.WEEKDAYS -> dayOfWeek.value in 1..5
        TaskRepeatRule.WEEKLY -> dayOfWeek == resolveWeeklyAnchorDay(task, zoneId)
        TaskRepeatRule.CUSTOM_WEEKDAYS -> isDaySelected(task.repeatDaysMask, dayOfWeek)
    }

    /**
     * 判断已完成的重复任务在进入 `todayEpochDay` 触发周期时是否应自动清爽重置。
     *
     * 安全不变式：
     * - 仅重置 `isCompleted == true` 且非 `NONE`、且今日命中的任务；
     * - `lastResetEpochDay >= todayEpochDay` 时绝不重复重置（防同日反复刷新或时钟回拨）；
     * - `completedAt` 落在 `todayEpochDay` 当天或之后时绝不重置（保证同日反复勾选安全）。
     */
    fun shouldResetOn(
        task: StudyTask,
        todayEpochDay: Long,
        todayDayOfWeek: DayOfWeek = LocalDate.ofEpochDay(todayEpochDay).dayOfWeek,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (task.repeatRule == TaskRepeatRule.NONE) return false
        if (!task.isCompleted) return false
        if (!isDueOn(task, todayEpochDay, todayDayOfWeek, zoneId)) return false

        val lastReset = task.lastResetEpochDay
        if (lastReset != null && lastReset >= todayEpochDay) return false

        val completedAtMs = task.completedAt
        if (completedAtMs != null) {
            val completedEpochDay = Instant.ofEpochMilli(completedAtMs)
                .atZone(zoneId)
                .toLocalDate()
                .toEpochDay()
            if (completedEpochDay >= todayEpochDay) return false
        }
        return true
    }

    /**
     * 计算从 `fromEpochDay` 起下一次触发日的 `epochDay`（默认不包含当天）。
     */
    fun nextTriggerEpochDay(
        task: StudyTask,
        fromEpochDay: Long,
        includeToday: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (task.repeatRule == TaskRepeatRule.NONE) return null
        val startOffset = if (includeToday) 0L else 1L
        for (offset in startOffset..(startOffset + 6L)) {
            val candidate = fromEpochDay + offset
            val candidateDow = LocalDate.ofEpochDay(candidate).dayOfWeek
            if (isDueOn(task, candidate, candidateDow, zoneId)) {
                return candidate
            }
        }
        return null
    }

    /**
     * 生成非今日重复任务或已完成重复任务的「下次：…」文案。
     */
    fun nextTriggerLabel(
        task: StudyTask,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String? {
        if (task.repeatRule == TaskRepeatRule.NONE) return null
        val nextEpochDay = nextTriggerEpochDay(
            task = task,
            fromEpochDay = todayEpochDay,
            includeToday = false,
            zoneId = zoneId
        ) ?: return "下次：未设定"

        val diff = nextEpochDay - todayEpochDay
        if (diff == 1L) return "下次：明天"

        val todayDate = LocalDate.ofEpochDay(todayEpochDay)
        val targetDate = LocalDate.ofEpochDay(nextEpochDay)
        val todayWeekStart = todayDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val targetWeekStart = targetDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return if (targetWeekStart == todayWeekStart) {
            "下次：${dayLabel(targetDate.dayOfWeek)}"
        } else {
            "下次：下${dayLabel(targetDate.dayOfWeek)}"
        }
    }

    /**
     * 生成简洁的重复规则徽章文案。
     */
    fun repeatRuleBadge(
        task: StudyTask,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String? = when (task.repeatRule) {
        TaskRepeatRule.NONE -> null
        TaskRepeatRule.DAILY -> "每天"
        TaskRepeatRule.WEEKDAYS -> "工作日"
        TaskRepeatRule.WEEKLY -> "每周${dayShortLabel(resolveWeeklyAnchorDay(task, zoneId))}"
        TaskRepeatRule.CUSTOM_WEEKDAYS -> {
            val safe = sanitizeMask(task.repeatDaysMask)
            when {
                safe == 0 -> "自定义"
                safe == ALL_DAYS_MASK -> "每天"
                safe == WEEKDAYS_MASK -> "工作日"
                else -> "每周${selectedDays(safe).joinToString("/") { dayShortLabel(it) }}"
            }
        }
    }

    /**
     * 任务权威排序：未完成在前 → 置顶在前 → `sortOrder` 升序 → 创建时间倒序 → `id` 升序。
     */
    fun sortTasks(tasks: List<StudyTask>): List<StudyTask> = tasks.sortedWith(
        compareBy<StudyTask> { it.isCompleted }
            .thenByDescending { it.isPinned }
            .thenBy { it.sortOrder }
            .thenByDescending { it.createdAt }
            .thenBy { it.id }
    )

    /**
     * 将任务在所属同组（相同 `isCompleted` 与 `isPinned`）内上移（`delta = -1`）或下移（`delta = +1`）。
     * 严禁跨置顶边界移动；并对同组重新分配连续 `sortOrder`（0, 1, 2, ...），返回需落库的变更项。
     */
    fun computeReorderedGroup(
        visibleList: List<StudyTask>,
        taskId: Long,
        delta: Int
    ): List<StudyTask> {
        if (delta == 0) return emptyList()
        val index = visibleList.indexOfFirst { it.id == taskId }
        if (index < 0) return emptyList()
        val current = visibleList[index]
        val group = visibleList.filter {
            it.isCompleted == current.isCompleted && it.isPinned == current.isPinned
        }
        val groupIndex = group.indexOfFirst { it.id == taskId }
        val targetIndex = groupIndex + delta
        if (groupIndex < 0 || targetIndex !in group.indices) return emptyList()

        val reordered = group.toMutableList()
        val moved = reordered.removeAt(groupIndex)
        reordered.add(targetIndex, moved)

        return reordered.mapIndexed { newOrder, item ->
            item.copy(sortOrder = newOrder)
        }
    }

    /**
     * 判断给定任务在当前可见列表的同组内是否允许上移 / 下移。
     */
    fun canMoveWithinGroup(
        visibleList: List<StudyTask>,
        task: StudyTask,
        delta: Int
    ): Boolean {
        val group = visibleList.filter {
            it.isCompleted == task.isCompleted && it.isPinned == task.isPinned
        }
        val idx = group.indexOfFirst { it.id == task.id }
        return idx >= 0 && (idx + delta) in group.indices
    }
}
