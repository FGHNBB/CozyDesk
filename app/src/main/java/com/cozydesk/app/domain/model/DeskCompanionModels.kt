package com.cozydesk.app.domain.model

import kotlinx.serialization.Serializable

/**
 * 专注空间「杂念速记」单条灵感便签领域模型（对应 Room `quick_notes` 表）。
 */
data class QuickNote(
    val id: Long = 0L,
    val content: String,
    val convertedToTask: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * 备考 / 重要节点倒数日领域模型（对应 Room `countdown_events` 表）。
 */
data class CountdownEvent(
    val id: Long = 0L,
    val title: String,
    val targetEpochDay: Long,
    val tag: String? = null,
    val isFocus: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * 专注空间顶部倒数日胶囊的派生展示结果。
 */
data class CountdownPillDisplay(
    val event: CountdownEvent,
    val daysRemaining: Long,
    val displayText: String,
    val isFallbackFromExpiredFocus: Boolean = false,
    val isAllExpired: Boolean = false
)

/**
 * 纯 JVM 倒数日计算与到期回退规则（PRD #7 Decision #15）。
 */
object CountdownCalculator {

    fun daysRemaining(targetEpochDay: Long, todayEpochDay: Long): Long =
        targetEpochDay - todayEpochDay

    fun formatCountdownLabel(daysRemaining: Long): String = when {
        daysRemaining > 0L -> "还有 ${daysRemaining} 天"
        daysRemaining == 0L -> "就是今天"
        else -> "已过去 ${-daysRemaining} 天"
    }

    /**
     * 解析专注空间倒数日胶囊的展示对象：
     * 1. 若存在未过期的焦点事件（`targetEpochDay >= todayEpochDay`），优先展示；
     * 2. 若无焦点或焦点已过期，自动回退到最近的未过期事件；
     * 3. 若全部事件均已过期，展示「已过去 N 天 · 点击管理」。
     */
    fun resolveFocusPill(
        events: List<CountdownEvent>,
        todayEpochDay: Long
    ): CountdownPillDisplay? {
        if (events.isEmpty()) return null

        val focused = events.firstOrNull { it.isFocus }
        if (focused != null && focused.targetEpochDay >= todayEpochDay) {
            val remaining = daysRemaining(focused.targetEpochDay, todayEpochDay)
            return CountdownPillDisplay(
                event = focused,
                daysRemaining = remaining,
                displayText = formatCountdownLabel(remaining),
                isFallbackFromExpiredFocus = false,
                isAllExpired = false
            )
        }

        val nearestUnexpired = events
            .filter { it.targetEpochDay >= todayEpochDay }
            .sortedWith(
                compareBy<CountdownEvent> { it.targetEpochDay }
                    .thenByDescending { it.isFocus }
                    .thenBy { it.createdAt }
                    .thenBy { it.id }
            )
            .firstOrNull()

        if (nearestUnexpired != null) {
            val remaining = daysRemaining(nearestUnexpired.targetEpochDay, todayEpochDay)
            return CountdownPillDisplay(
                event = nearestUnexpired,
                daysRemaining = remaining,
                displayText = formatCountdownLabel(remaining),
                isFallbackFromExpiredFocus = focused != null,
                isAllExpired = false
            )
        }

        val expiredTarget = focused ?: events
            .sortedWith(
                compareByDescending<CountdownEvent> { it.targetEpochDay }
                    .thenByDescending { it.updatedAt }
                    .thenBy { it.id }
            )
            .first()
        val remaining = daysRemaining(expiredTarget.targetEpochDay, todayEpochDay)
        val passedDays = (-remaining).coerceAtLeast(1L)
        return CountdownPillDisplay(
            event = expiredTarget,
            daysRemaining = remaining,
            displayText = "已过去 ${passedDays} 天 · 点击管理",
            isFallbackFromExpiredFocus = false,
            isAllExpired = true
        )
    }

    /**
     * 为工作台总览挑选最多 [limit] 个近期事件：未过期按最近优先，若不足再补最近已过期事件。
     */
    fun resolveDashboardTopEvents(
        events: List<CountdownEvent>,
        todayEpochDay: Long,
        limit: Int = 3
    ): List<CountdownEvent> {
        if (events.isEmpty() || limit <= 0) return emptyList()
        val upcoming = events
            .filter { it.targetEpochDay >= todayEpochDay }
            .sortedWith(
                compareBy<CountdownEvent> { it.targetEpochDay }
                    .thenByDescending { it.isFocus }
                    .thenBy { it.createdAt }
                    .thenBy { it.id }
            )
        val expired = events
            .filter { it.targetEpochDay < todayEpochDay }
            .sortedWith(
                compareByDescending<CountdownEvent> { it.targetEpochDay }
                    .thenByDescending { it.isFocus }
                    .thenByDescending { it.updatedAt }
            )
        return (upcoming + expired).take(limit)
    }
}

/**
 * 极简草稿纸 3 种暖色护眼墨水（严禁纯黑/纯白）。
 */
enum class ScratchpadInkColor(
    val id: String,
    val label: String,
    val dayColorHex: Long,
    val nightColorHex: Long
) {
    COCOA_INK(
        id = "cocoa_ink",
        label = "可可墨",
        dayColorHex = 0xFF3D2E24,
        nightColorHex = 0xFFF2E8DC
    ),
    CARAMEL_AMBER(
        id = "caramel_amber",
        label = "暖焦糖",
        dayColorHex = 0xFFC87D55,
        nightColorHex = 0xFFE5A967
    ),
    SAGE_GREEN(
        id = "sage_green",
        label = "鼠尾草",
        dayColorHex = 0xFF5A7B5E,
        nightColorHex = 0xFF86A88A
    );

    fun colorHex(isNight: Boolean): Long = if (isNight) nightColorHex else dayColorHex

    companion object {
        fun fromId(raw: String?): ScratchpadInkColor =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: COCOA_INK
    }
}

/**
 * 极简草稿纸 2 档笔触粗细。
 */
enum class ScratchpadStrokeWidth(
    val id: String,
    val label: String,
    val widthDp: Float
) {
    FINE("fine", "细笔", 2.2f),
    MEDIUM("medium", "粗笔", 4.6f);

    companion object {
        fun fromId(raw: String?): ScratchpadStrokeWidth =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: FINE
    }
}

/**
 * 归一化画布点坐标 `[0f..1f]`，保证大屏与分屏尺寸变化时等比缩放无裁切。
 */
@Serializable
data class NormalizedPoint(
    val x: Float,
    val y: Float
) {
    fun sanitized(): NormalizedPoint? {
        if (!x.isFinite() || !y.isFinite()) return null
        return NormalizedPoint(
            x = x.coerceIn(0f, 1f),
            y = y.coerceIn(0f, 1f)
        )
    }
}

/**
 * 单条草稿纸笔画。
 */
@Serializable
data class ScratchpadStroke(
    val points: List<NormalizedPoint>,
    val colorId: String = ScratchpadInkColor.COCOA_INK.id,
    val widthId: String = ScratchpadStrokeWidth.FINE.id
) {
    fun sanitized(): ScratchpadStroke? {
        val cleanPoints = points.mapNotNull { it.sanitized() }
        if (cleanPoints.isEmpty()) return null
        return ScratchpadStroke(
            points = cleanPoints,
            colorId = ScratchpadInkColor.fromId(colorId).id,
            widthId = ScratchpadStrokeWidth.fromId(widthId).id
        )
    }
}

/**
 * 单页草稿纸。
 */
@Serializable
data class ScratchpadPage(
    val id: String,
    val strokes: List<ScratchpadStroke> = emptyList()
) {
    fun sanitized(fallbackId: String): ScratchpadPage = ScratchpadPage(
        id = id.trim().ifEmpty { fallbackId },
        strokes = strokes.mapNotNull { it.sanitized() }
    )
}

/**
 * 草稿纸持久化文档（本地存储于 `filesDir/scratchpad/pages.json`，严禁进入脱敏备份 JSON）。
 */
@Serializable
data class ScratchpadDocument(
    val pages: List<ScratchpadPage> = listOf(ScratchpadPage(id = DEFAULT_PAGE_ID)),
    val currentPageIndex: Int = 0
) {
    val currentPage: ScratchpadPage
        get() = pages.getOrElse(currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) {
            ScratchpadPage(id = DEFAULT_PAGE_ID)
        }

    fun sanitized(): ScratchpadDocument {
        val cleanPages = pages
            .mapIndexed { idx, page -> page.sanitized(fallbackId = "page-${idx + 1}") }
            .ifEmpty { listOf(ScratchpadPage(id = DEFAULT_PAGE_ID)) }
        return ScratchpadDocument(
            pages = cleanPages,
            currentPageIndex = currentPageIndex.coerceIn(0, cleanPages.lastIndex)
        )
    }

    companion object {
        const val DEFAULT_PAGE_ID: String = "page-1"
    }
}

/**
 * 备份中的灵感便签条目（对应 Room `quick_notes` 表）。
 */
@Serializable
data class BackupQuickNote(
    val id: Long = 0L,
    val content: String,
    val convertedToTask: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * 备份中的倒数日条目（对应 Room `countdown_events` 表）。
 */
@Serializable
data class BackupCountdownEvent(
    val title: String,
    val targetEpochDay: Long,
    val tag: String? = null,
    val isFocus: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * 专注伴随卡片标签页：杂念速记 / 草稿纸。
 */
enum class DeskCompanionTab(val label: String) {
    QUICK_NOTES("杂念速记"),
    SCRATCHPAD("草稿纸")
}

/**
 * 灵感便签、草稿纸与倒数日的 UI 聚合状态。
 */
data class DeskCompanionUiState(
    val quickNotes: List<QuickNote> = emptyList(),
    val countdownEvents: List<CountdownEvent> = emptyList(),
    val todayEpochDay: Long = 0L,
    val scratchpad: ScratchpadDocument = ScratchpadDocument(),
    val selectedTab: DeskCompanionTab = DeskCompanionTab.QUICK_NOTES,
    val isPanelExpanded: Boolean = true,
    val selectedInkColor: ScratchpadInkColor = ScratchpadInkColor.COCOA_INK,
    val selectedStrokeWidth: ScratchpadStrokeWidth = ScratchpadStrokeWidth.FINE,
    val isCountdownManagerOpen: Boolean = false
) {
    val focusCountdownPill: CountdownPillDisplay?
        get() = CountdownCalculator.resolveFocusPill(countdownEvents, todayEpochDay)

    val dashboardCountdownEvents: List<CountdownEvent>
        get() = CountdownCalculator.resolveDashboardTopEvents(countdownEvents, todayEpochDay, limit = 3)
}
