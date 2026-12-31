package com.cozydesk.app.ui.checkin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.DailyFocusBar
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.FocusGoalProgress
import com.cozydesk.app.domain.model.FocusInsightsAnalytics
import com.cozydesk.app.domain.model.FocusInsightsSnapshot
import com.cozydesk.app.domain.model.FocusSessionRecord
import com.cozydesk.app.domain.model.HourlyProductivityBucket
import com.cozydesk.app.domain.model.InsightsSessionFilter
import com.cozydesk.app.domain.model.InsightsTimeRange
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.SubjectDistributionSlice
import com.cozydesk.app.ui.components.DeskDialog
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.theme.WindowLayoutPolicy
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

private val InsightsShortDateFmt: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M/d", Locale.SIMPLIFIED_CHINESE)
private val InsightsFullShortDateFmt: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)

/**
 * 「签到打卡」内部双视图切换。
 */
internal enum class CheckInSubTab(val label: String) {
    CHECK_IN_HEATMAP("签到与热力图"),
    FOCUS_INSIGHTS("专注洞察")
}

/**
 * 顶部暖色分段切换器（签到与热力图 / 专注洞察）。
 */
@Composable
internal fun CheckInSubTabSwitcher(
    selectedTab: CheckInSubTab,
    onSelectTab: (CheckInSubTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.trackInactive.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CheckInSubTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                DeskSurface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) deskColors.surfaceCardElevated else Color.Transparent,
                    border = if (isSelected) {
                        BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.85f))
                    } else {
                        null
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) deskColors.textPrimary else deskColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 「专注洞察」（Insights 2.0）主内容区：
 * - 顶部：时间范围（近 7 天 / 近 30 天 / 近 90 天）+ 统计口径（全部专注 + 正计时 / 仅番茄专注）同步切换；
 * - 响应式：`WindowLayoutPolicy` 驱动宽屏 2×2 网格、中屏 2 列、窄屏单列滚动；
 * - 空态：暖色友好引导卡片 +「去开始第一个番茄」CTA；
 * - 数据态：专注总览与目标进度 + 每日专注趋势柱状图 + 学科/标签分布环形图 + 24 小时高效时段图。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FocusInsightsContent(
    sessions: List<FocusSessionRecord>,
    tasks: List<StudyTask>,
    todayEpochDay: Long,
    todayFocusMinutes: Int,
    weeklyFocusMinutes: Int,
    dailyFocusGoalMinutes: Int,
    weeklyFocusGoalMinutes: Int,
    onNavigateToFocusSpace: () -> Unit,
    modifier: Modifier = Modifier,
    onUpdateDailyFocusGoalMinutes: (Int) -> Unit = {},
    onUpdateWeeklyFocusGoalMinutes: (Int) -> Unit = {}
) {
    val deskColors = CozyDeskTheme.colors
    var selectedRange by remember { mutableStateOf(InsightsTimeRange.LAST_7_DAYS) }
    var selectedFilter by remember { mutableStateOf(InsightsSessionFilter.ALL) }
    var showGoalEditDialog by remember { mutableStateOf(false) }

    val safeToday = if (todayEpochDay > 0L) todayEpochDay else LocalDate.now().toEpochDay()
    val tasksById = remember(tasks) { tasks.associateBy { it.id } }

    val snapshot = remember(sessions, tasksById, safeToday, selectedRange, selectedFilter) {
        FocusInsightsAnalytics.buildSnapshot(
            sessions = sessions,
            tasksById = tasksById,
            todayEpochDay = safeToday,
            range = selectedRange,
            filter = selectedFilter
        )
    }

    val dailyGoalProgress = remember(todayFocusMinutes, dailyFocusGoalMinutes) {
        FocusGoalPolicy.computeProgress(todayFocusMinutes, dailyFocusGoalMinutes, isDaily = true)
    }
    val weeklyGoalProgress = remember(weeklyFocusMinutes, weeklyFocusGoalMinutes) {
        FocusGoalPolicy.computeProgress(weeklyFocusMinutes, weeklyFocusGoalMinutes, isDaily = false)
    }

    val config = LocalConfiguration.current
    val screenWidth = config.screenWidthDp.dp
    val screenHeight = config.screenHeightDp.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 顶部时间范围与口径同步切换栏
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 近 7 / 30 / 90 天切换
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InsightsTimeRange.entries.forEach { range ->
                        InsightsChip(
                            label = range.label,
                            selected = selectedRange == range,
                            accent = deskColors.primaryAccent,
                            onClick = { selectedRange = range }
                        )
                    }
                }

                // 全部专注 + 正计时（默认）/ 仅番茄专注切换
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InsightsSessionFilter.entries.forEach { filter ->
                        InsightsChip(
                            label = filter.label,
                            selected = selectedFilter == filter,
                            accent = deskColors.secondaryAccent,
                            onClick = { selectedFilter = filter }
                        )
                    }
                }
            }
        }

        if (snapshot.isEmpty) {
            // 空态仍展示今日/每周目标进度 + 友好引导 CTA
            FocusInsightsGoalsCard(
                dailyProgress = dailyGoalProgress,
                weeklyProgress = weeklyGoalProgress,
                onEditGoals = { showGoalEditDialog = true },
                modifier = Modifier.fillMaxWidth()
            )
            FocusInsightsEmptyCard(
                range = selectedRange,
                filter = selectedFilter,
                onNavigateToFocusSpace = onNavigateToFocusSpace
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWideGrid = WindowLayoutPolicy.isWideScreen(screenWidth, screenHeight) &&
                    maxWidth >= 820.dp
                val isMediumTwoCol = maxWidth >= WindowLayoutPolicy.COMPACT_MIN_WIDTH &&
                    screenHeight >= WindowLayoutPolicy.COMPACT_MIN_HEIGHT

                when {
                    isWideGrid -> {
                        // 宽屏 2×2 网格
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                InsightsSummaryAndGoalsCard(
                                    snapshot = snapshot,
                                    dailyProgress = dailyGoalProgress,
                                    weeklyProgress = weeklyGoalProgress,
                                    onEditGoals = { showGoalEditDialog = true },
                                    modifier = Modifier.weight(1f)
                                )
                                DailyFocusTrendCard(
                                    snapshot = snapshot,
                                    todayEpochDay = safeToday,
                                    modifier = Modifier.weight(1.15f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                SubjectDistributionCard(
                                    slices = snapshot.subjectSlices,
                                    totalMinutes = snapshot.totalMinutes,
                                    modifier = Modifier.weight(1f)
                                )
                                HourlyPeakChartCard(
                                    buckets = snapshot.hourlyBuckets,
                                    peakHour = snapshot.peakHour,
                                    modifier = Modifier.weight(1.15f)
                                )
                            }
                        }
                    }

                    isMediumTwoCol -> {
                        // 中屏 2 列
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            InsightsSummaryAndGoalsCard(
                                snapshot = snapshot,
                                dailyProgress = dailyGoalProgress,
                                weeklyProgress = weeklyGoalProgress,
                                onEditGoals = { showGoalEditDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                            DailyFocusTrendCard(
                                snapshot = snapshot,
                                todayEpochDay = safeToday,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                SubjectDistributionCard(
                                    slices = snapshot.subjectSlices,
                                    totalMinutes = snapshot.totalMinutes,
                                    modifier = Modifier.weight(1f)
                                )
                                HourlyPeakChartCard(
                                    buckets = snapshot.hourlyBuckets,
                                    peakHour = snapshot.peakHour,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    else -> {
                        // 窄屏 / 分屏单列滚动
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            InsightsSummaryAndGoalsCard(
                                snapshot = snapshot,
                                dailyProgress = dailyGoalProgress,
                                weeklyProgress = weeklyGoalProgress,
                                onEditGoals = { showGoalEditDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                            DailyFocusTrendCard(
                                snapshot = snapshot,
                                todayEpochDay = safeToday,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SubjectDistributionCard(
                                slices = snapshot.subjectSlices,
                                totalMinutes = snapshot.totalMinutes,
                                modifier = Modifier.fillMaxWidth()
                            )
                            HourlyPeakChartCard(
                                buckets = snapshot.hourlyBuckets,
                                peakHour = snapshot.peakHour,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGoalEditDialog) {
        FocusGoalEditDialog(
            initialDailyMinutes = dailyFocusGoalMinutes,
            initialWeeklyMinutes = weeklyFocusGoalMinutes,
            onConfirm = { newDaily, newWeekly ->
                onUpdateDailyFocusGoalMinutes(newDaily)
                onUpdateWeeklyFocusGoalMinutes(newWeekly)
                showGoalEditDialog = false
            },
            onDismiss = { showGoalEditDialog = false }
        )
    }
}

@Composable
private fun InsightsChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else deskColors.trackInactive.copy(alpha = 0.56f),
        border = BorderStroke(
            width = if (selected) 1.25.dp else 1.dp,
            color = if (selected) accent.copy(alpha = 0.58f) else deskColors.cardBorder.copy(alpha = 0.65f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun InsightsSummaryAndGoalsCard(
    snapshot: FocusInsightsSnapshot,
    dailyProgress: FocusGoalProgress,
    weeklyProgress: FocusGoalProgress,
    onEditGoals: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoGraph,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "${snapshot.range.label}专注概览",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = snapshot.filter.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InsightsMiniStat(
                    label = "累计时长",
                    value = FocusInsightsAnalytics.formatMinutesCompact(snapshot.totalMinutes),
                    accent = deskColors.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                InsightsMiniStat(
                    label = "完成轮数",
                    value = "${snapshot.totalRounds} 轮",
                    accent = deskColors.secondaryAccent,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InsightsMiniStat(
                    label = "活跃天数",
                    value = "${snapshot.activeDays} / ${snapshot.range.days} 天",
                    accent = deskColors.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                InsightsMiniStat(
                    label = "活跃日均",
                    value = "${snapshot.avgActiveDayMinutes} 分钟",
                    accent = deskColors.secondaryAccent,
                    modifier = Modifier.weight(1f)
                )
            }

            // 温柔的每日 & 每周目标进度条
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "专注目标进度",
                        style = MaterialTheme.typography.labelLarge,
                        color = deskColors.textPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    FocusGoalEditPill(onClick = onEditGoals)
                }
                FocusGoalLinearItem(
                    label = "今日专注目标",
                    progress = dailyProgress,
                    baseAccent = deskColors.primaryAccent
                )
                FocusGoalLinearItem(
                    label = "本周专注目标",
                    progress = weeklyProgress,
                    baseAccent = deskColors.secondaryAccent
                )
            }
        }
    }
}

@Composable
private fun InsightsMiniStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCard.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.72f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary,
                    maxLines = 1
                )
            }
            Text(
                text = value,
                style = TabularNumberTextStyle.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = deskColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FocusInsightsGoalsCard(
    dailyProgress: FocusGoalProgress,
    weeklyProgress: FocusGoalProgress,
    onEditGoals: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = "专注目标进度",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                FocusGoalEditPill(onClick = onEditGoals)
            }
            FocusGoalLinearItem(
                label = "今日专注目标",
                progress = dailyProgress,
                baseAccent = deskColors.primaryAccent
            )
            FocusGoalLinearItem(
                label = "本周专注目标",
                progress = weeklyProgress,
                baseAccent = deskColors.secondaryAccent
            )
        }
    }
}

/**
 * 轻量「调整目标」胶囊按钮（工作台总览与专注洞察共用）。
 */
@Composable
fun FocusGoalEditPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Row(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(deskColors.primaryAccent.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = "调整专注目标",
            tint = deskColors.primaryAccent,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = "调整目标",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = deskColors.primaryAccent
        )
    }
}

/**
 * 每日 / 每周专注时长目标快捷调整弹窗（统一经 DeskDialog 渲染窗后模糊与零阴影）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusGoalEditDialog(
    initialDailyMinutes: Int,
    initialWeeklyMinutes: Int,
    onConfirm: (dailyMinutes: Int, weeklyMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    var dailyMinutes by remember(initialDailyMinutes) {
        mutableIntStateOf(FocusGoalPolicy.clampDailyGoalMinutes(initialDailyMinutes))
    }
    var weeklyMinutes by remember(initialWeeklyMinutes) {
        mutableIntStateOf(FocusGoalPolicy.clampWeeklyGoalMinutes(initialWeeklyMinutes))
    }

    val dailyPresets = remember { listOf(60, 90, 120, 180, 240) }
    val weeklyPresets = remember { listOf(300, 600, 900, 1200, 1800) }

    DeskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "调整专注目标",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
            }

            FocusGoalStepperBlock(
                title = "每日专注目标",
                minutes = dailyMinutes,
                minMinutes = FocusGoalPolicy.MIN_DAILY_GOAL_MINUTES,
                maxMinutes = FocusGoalPolicy.MAX_DAILY_GOAL_MINUTES,
                stepMinutes = FocusGoalPolicy.DAILY_STEP_MINUTES,
                presets = dailyPresets,
                accent = deskColors.primaryAccent,
                onChange = { dailyMinutes = FocusGoalPolicy.clampDailyGoalMinutes(it) }
            )

            HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.6f))

            FocusGoalStepperBlock(
                title = "每周专注目标",
                minutes = weeklyMinutes,
                minMinutes = FocusGoalPolicy.MIN_WEEKLY_GOAL_MINUTES,
                maxMinutes = FocusGoalPolicy.MAX_WEEKLY_GOAL_MINUTES,
                stepMinutes = FocusGoalPolicy.WEEKLY_STEP_MINUTES,
                presets = weeklyPresets,
                accent = deskColors.secondaryAccent,
                onChange = { weeklyMinutes = FocusGoalPolicy.clampWeeklyGoalMinutes(it) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Text(
                        text = "取消",
                        style = MaterialTheme.typography.labelLarge,
                        color = deskColors.textSecondary
                    )
                }
                Button(
                    onClick = { onConfirm(dailyMinutes, weeklyMinutes) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = deskColors.primaryAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Text(
                        text = "保存目标",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusGoalStepperBlock(
    title: String,
    minutes: Int,
    minMinutes: Int,
    maxMinutes: Int,
    stepMinutes: Int,
    presets: List<Int>,
    accent: Color,
    onChange: (Int) -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                Text(
                    text = "$minutes 分钟（${FocusInsightsAnalytics.formatMinutesCompact(minutes)}）",
                    style = TabularNumberTextStyle.copy(fontSize = 12.sp),
                    color = accent
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val canDecrease = minutes > minMinutes
                val canIncrease = minutes < maxMinutes
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(deskColors.trackInactive.copy(alpha = if (canDecrease) 0.72f else 0.3f))
                        .clickable(enabled = canDecrease) { onChange(minutes - stepMinutes) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "减少 $stepMinutes 分钟",
                        tint = if (canDecrease) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "${stepMinutes}m",
                    style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                    color = deskColors.textSecondary
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(deskColors.trackInactive.copy(alpha = if (canIncrease) 0.72f else 0.3f))
                        .clickable(enabled = canIncrease) { onChange(minutes + stepMinutes) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "增加 $stepMinutes 分钟",
                        tint = if (canIncrease) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { preset ->
                val selected = minutes == preset
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) accent.copy(alpha = 0.18f)
                            else deskColors.trackInactive.copy(alpha = 0.48f)
                        )
                        .clickable { onChange(preset) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = FocusInsightsAnalytics.formatMinutesCompact(preset),
                        style = TabularNumberTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) accent else deskColors.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * 可复用的温柔专注目标线性进度条（洞察页与工作台共用）。
 */
@Composable
fun FocusGoalLinearItem(
    label: String,
    progress: FocusGoalProgress,
    baseAccent: Color,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val animatedRatio by animateFloatAsState(
        targetValue = progress.progressRatio,
        animationSpec = tween(durationMillis = 480),
        label = "goal_progress_ratio"
    )
    val barColor = if (progress.isReached) deskColors.secondaryAccent else baseAccent
    val statusText = if (progress.isReached) {
        "已达成"
    } else {
        "差 ${FocusInsightsAnalytics.formatMinutesCompact(progress.remainingMinutes)}"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = deskColors.textPrimary,
                maxLines = 1
            )
            Text(
                text = "${progress.currentMinutes} / ${progress.goalMinutes} 分钟 · ${progress.percent}% ($statusText)",
                style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                color = if (progress.isReached) deskColors.secondaryAccent else deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(deskColors.trackInactive.copy(alpha = 0.8f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedRatio)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
    }
}

/**
 * 可复用的温柔专注目标迷你环形进度指示（工作台总览使用）。
 */
@Composable
fun FocusGoalMiniRing(
    progress: FocusGoalProgress,
    accent: Color,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val animatedRatio by animateFloatAsState(
        targetValue = progress.progressRatio,
        animationSpec = tween(durationMillis = 520),
        label = "goal_ring_ratio"
    )
    val trackColor = deskColors.trackInactive
    val sweepColor = if (progress.isReached) deskColors.secondaryAccent else accent

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 5.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            if (animatedRatio > 0f) {
                drawArc(
                    color = sweepColor,
                    startAngle = -90f,
                    sweepAngle = animatedRatio * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = "${progress.percent.coerceAtMost(999)}%",
            style = TabularNumberTextStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = deskColors.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun DailyFocusTrendCard(
    snapshot: FocusInsightsSnapshot,
    todayEpochDay: Long,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val bars = snapshot.dailyBars
    val defaultSelectedDay = remember(bars) {
        bars.lastOrNull { it.hasActivity }?.dateEpochDay ?: bars.lastOrNull()?.dateEpochDay
    }
    var selectedDay by remember(snapshot.range, snapshot.filter) {
        mutableStateOf<Long?>(defaultSelectedDay)
    }
    LaunchedEffect(bars) {
        if (selectedDay == null || bars.none { it.dateEpochDay == selectedDay }) {
            selectedDay = defaultSelectedDay
        }
    }

    val maxMinutes = remember(bars) { max(15, bars.maxOfOrNull { it.totalMinutes } ?: 0) }
    val selectedBar = remember(bars, selectedDay) {
        bars.firstOrNull { it.dateEpochDay == selectedDay }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "每日专注趋势",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "点击任意柱体查看当日轮数与总时长",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                Text(
                    text = "峰值 ${bars.maxOfOrNull { it.totalMinutes } ?: 0}m",
                    style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                    color = deskColors.textSecondary
                )
            }

            // 柱状图 Canvas
            val barCount = bars.size.coerceAtLeast(1)
            val activeBarColor = deskColors.primaryAccent
            val idleBarColor = deskColors.secondaryAccent.copy(alpha = 0.62f)
            val emptyBarColor = deskColors.trackInactive.copy(alpha = 0.55f)
            val guideColor = deskColors.cardBorder.copy(alpha = 0.45f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(bars) {
                            detectTapGestures { offset ->
                                if (bars.isEmpty() || size.width <= 0) return@detectTapGestures
                                val index = floor((offset.x / size.width.toFloat()) * bars.size)
                                    .toInt()
                                    .coerceIn(0, bars.lastIndex)
                                selectedDay = bars[index].dateEpochDay
                            }
                        }
                ) {
                    val chartHeight = size.height - 6.dp.toPx()
                    val baseY = chartHeight
                    val slotWidth = size.width / barCount.toFloat()
                    val gapFraction = when {
                        barCount <= 7 -> 0.34f
                        barCount <= 30 -> 0.28f
                        else -> 0.20f
                    }
                    val barWidth = (slotWidth * (1f - gapFraction)).coerceAtLeast(2.dp.toPx())
                    val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                    // 柔和平分参考线
                    for (step in 1..2) {
                        val y = baseY - (chartHeight * step / 3f)
                        drawLine(
                            color = guideColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    bars.forEachIndexed { index, bar ->
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val isSelected = bar.dateEpochDay == selectedDay
                        val ratio = (bar.totalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                        val drawnHeight = if (bar.hasActivity) {
                            max(6.dp.toPx(), chartHeight * ratio)
                        } else {
                            4.dp.toPx()
                        }
                        val color = when {
                            isSelected && bar.hasActivity -> activeBarColor
                            isSelected -> activeBarColor.copy(alpha = 0.45f)
                            bar.hasActivity -> idleBarColor
                            else -> emptyBarColor
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, baseY - drawnHeight),
                            size = Size(barWidth, drawnHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }

            // X 轴标签
            if (bars.isNotEmpty()) {
                if (bars.size <= 7) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        bars.forEach { bar ->
                            val date = LocalDate.ofEpochDay(bar.dateEpochDay)
                            val label = if (bar.dateEpochDay == todayEpochDay) "今天" else date.format(InsightsShortDateFmt)
                            val isSelected = bar.dateEpochDay == selectedDay
                            Text(
                                text = label,
                                style = TabularNumberTextStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) deskColors.primaryAccent else deskColors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    val midBar = bars[bars.size / 2]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = LocalDate.ofEpochDay(bars.first().dateEpochDay).format(InsightsShortDateFmt),
                            style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                            color = deskColors.textSecondary
                        )
                        Text(
                            text = LocalDate.ofEpochDay(midBar.dateEpochDay).format(InsightsShortDateFmt),
                            style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                            color = deskColors.textSecondary
                        )
                        Text(
                            text = "今天",
                            style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                            color = deskColors.textSecondary
                        )
                    }
                }
            }

            // 选中柱体明细卡片
            selectedBar?.let { bar ->
                DailyBarDetailBanner(
                    bar = bar,
                    todayEpochDay = todayEpochDay,
                    showStopwatchCount = snapshot.filter == InsightsSessionFilter.ALL
                )
            }
        }
    }
}

@Composable
private fun DailyBarDetailBanner(
    bar: DailyFocusBar,
    todayEpochDay: Long,
    showStopwatchCount: Boolean
) {
    val deskColors = CozyDeskTheme.colors
    val date = LocalDate.ofEpochDay(bar.dateEpochDay)
    val dayLabel = when (bar.dateEpochDay) {
        todayEpochDay -> "今天"
        todayEpochDay - 1L -> "昨天"
        else -> insightsWeekdayLabel(date.dayOfWeek)
    }
    val detailText = buildString {
        append("完成 ")
        append(bar.focusRounds)
        append(" 轮番茄")
        if (showStopwatchCount && bar.stopwatchCount > 0) {
            append(" + ")
            append(bar.stopwatchCount)
            append(" 次正计时")
        }
        append(" · 共 ")
        append(FocusInsightsAnalytics.formatMinutesCompact(bar.totalMinutes))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = deskColors.surfaceCard.copy(alpha = 0.66f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.72f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (bar.hasActivity) deskColors.primaryAccent else deskColors.textSecondary.copy(alpha = 0.45f))
            )
            Text(
                text = "${date.format(InsightsFullShortDateFmt)} · $dayLabel",
                style = TabularNumberTextStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = deskColors.textPrimary
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = detailText,
                style = TabularNumberTextStyle.copy(fontSize = 12.sp),
                color = if (bar.hasActivity) deskColors.primaryAccent else deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SubjectDistributionCard(
    slices: List<SubjectDistributionSlice>,
    totalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val isNight = deskColors.isNight
    val palette = remember(deskColors, isNight) { buildWarmDonutPalette(deskColors, isNight) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DonutLarge,
                    contentDescription = null,
                    tint = deskColors.secondaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "学科 / 标签分布",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "无标签或已删除任务的记录归入「未分类」",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 暖色 Donut 环形图
                Box(
                    modifier = Modifier.size(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = deskColors.trackInactive.copy(alpha = 0.6f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 20.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        if (slices.isEmpty()) {
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx)
                            )
                        } else {
                            val gapDegrees = if (slices.size > 1) 2.5f else 0f
                            var startAngle = -90f
                            slices.forEachIndexed { idx, slice ->
                                val rawSweep = (slice.share * 360f).coerceAtLeast(1f)
                                val sweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
                                val sliceColor = colorForSubjectSlice(slice.subjectTag, idx, palette, deskColors.textSecondary)
                                drawArc(
                                    color = sliceColor,
                                    startAngle = startAngle + gapDegrees / 2f,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                                )
                                startAngle += rawSweep
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = FocusInsightsAnalytics.formatMinutesCompact(totalMinutes),
                            style = TabularNumberTextStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = deskColors.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        Text(
                            text = "${slices.size} 个分类",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                    }
                }

                // 占比明细列表
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slices.take(6).forEachIndexed { idx, slice ->
                        val color = colorForSubjectSlice(slice.subjectTag, idx, palette, deskColors.textSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Text(
                                text = slice.subjectTag,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (slice.subjectTag == FocusInsightsAnalytics.UNCATEGORIZED_TAG) {
                                        FontWeight.Normal
                                    } else {
                                        FontWeight.Medium
                                    }
                                ),
                                color = if (slice.subjectTag == FocusInsightsAnalytics.UNCATEGORIZED_TAG) {
                                    deskColors.textSecondary
                                } else {
                                    deskColors.textPrimary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${slice.totalMinutes}m",
                                style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                                color = deskColors.textSecondary
                            )
                            Text(
                                text = "${slice.percent}%",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = deskColors.textPrimary,
                                modifier = Modifier.width(34.dp),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                    if (slices.size > 6) {
                        Text(
                            text = "另有 ${slices.size - 6} 个较小分类已合并展示",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyPeakChartCard(
    buckets: List<HourlyProductivityBucket>,
    peakHour: Int?,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var selectedHour by remember(peakHour, buckets) { mutableStateOf(peakHour) }
    val maxCount = remember(buckets) { max(1, buckets.maxOfOrNull { it.sessionCount } ?: 1) }
    val peakBucket = peakHour?.let { target -> buckets.firstOrNull { it.hour == target } }
    val inspectedBucket = selectedHour?.let { target -> buckets.firstOrNull { it.hour == target } }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "24 小时高效时段",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "统计专注记录最常完成的时段分布",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                if (peakBucket != null && peakBucket.sessionCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = deskColors.primaryAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = "峰值 %02d:00".format(peakBucket.hour),
                            style = TabularNumberTextStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = deskColors.primaryAccent,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            val peakColor = deskColors.primaryAccent
            val activeColor = deskColors.secondaryAccent
            val emptyColor = deskColors.trackInactive.copy(alpha = 0.52f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(buckets) {
                            detectTapGestures { offset ->
                                if (buckets.isEmpty() || size.width <= 0) return@detectTapGestures
                                val hour = floor((offset.x / size.width.toFloat()) * 24f)
                                    .toInt()
                                    .coerceIn(0, 23)
                                selectedHour = hour
                            }
                        }
                ) {
                    val chartHeight = size.height - 4.dp.toPx()
                    val slotWidth = size.width / 24f
                    val barWidth = (slotWidth * 0.68f).coerceAtLeast(3.dp.toPx())
                    val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                    buckets.forEachIndexed { hour, bucket ->
                        val left = hour * slotWidth + (slotWidth - barWidth) / 2f
                        val isPeak = hour == peakHour && bucket.sessionCount > 0
                        val isSelected = hour == selectedHour
                        val ratio = bucket.sessionCount.toFloat() / maxCount.toFloat()
                        val drawnHeight = if (bucket.sessionCount > 0) {
                            max(6.dp.toPx(), chartHeight * ratio)
                        } else {
                            4.dp.toPx()
                        }
                        val color = when {
                            isPeak -> peakColor
                            isSelected && bucket.sessionCount > 0 -> lerp(activeColor, peakColor, 0.4f)
                            bucket.sessionCount > 0 -> activeColor.copy(alpha = 0.45f + 0.45f * ratio)
                            isSelected -> peakColor.copy(alpha = 0.35f)
                            else -> emptyColor
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, chartHeight - drawnHeight),
                            size = Size(barWidth, drawnHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("00", "06", "12", "18", "23").forEach { tick ->
                    Text(
                        text = tick,
                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                        color = deskColors.textSecondary
                    )
                }
            }

            if (inspectedBucket != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.66f),
                    border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.72f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (inspectedBucket.hour == peakHour && inspectedBucket.sessionCount > 0) {
                                "高效时段 · ${FocusInsightsAnalytics.formatHourRange(inspectedBucket.hour)}"
                            } else {
                                "时段明细 · ${FocusInsightsAnalytics.formatHourRange(inspectedBucket.hour)}"
                            },
                            style = TabularNumberTextStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "完成 ${inspectedBucket.sessionCount} 次 · ${FocusInsightsAnalytics.formatMinutesCompact(inspectedBucket.totalMinutes)}",
                            style = TabularNumberTextStyle.copy(fontSize = 12.sp),
                            color = if (inspectedBucket.sessionCount > 0) deskColors.primaryAccent else deskColors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusInsightsEmptyCard(
    range: InsightsTimeRange,
    filter: InsightsSessionFilter,
    onNavigateToFocusSpace: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val headline = if (filter == InsightsSessionFilter.FOCUS_ONLY) {
        "${range.label}内暂无番茄专注记录"
    } else {
        "${range.label}内还没有专注记录"
    }
    val subtitle = if (filter == InsightsSessionFilter.FOCUS_ONLY) {
        "可切换为「全部专注 + 正计时」或更长周期，也可以现在开启一轮沉浸番茄。"
    } else {
        "完成第一个番茄或正计时后，这里将自动呈现专注趋势、学科分布与高效时段洞察。"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 42.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = deskColors.primaryAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.34f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = null,
                        tint = deskColors.primaryAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Text(
                text = headline,
                style = MaterialTheme.typography.titleMedium,
                color = deskColors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onNavigateToFocusSpace,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = deskColors.primaryAccent,
                    contentColor = deskColors.onPrimaryAccent
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "去开始第一个番茄",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

private fun buildWarmDonutPalette(
    deskColors: com.cozydesk.app.ui.theme.StudyDeskColors,
    isNight: Boolean
): List<Color> = if (isNight) {
    listOf(
        deskColors.primaryAccent,
        deskColors.secondaryAccent,
        Color(0xFFE8BE7A), // 暖麦穗
        Color(0xFFD49490), // 柔陶粉
        Color(0xFF8CB0B5), // 雾灰青
        Color(0xFFC9936D)  // 暖焦糖
    )
} else {
    listOf(
        deskColors.primaryAccent,
        deskColors.secondaryAccent,
        Color(0xFFD49A5A), // 暖琥珀
        Color(0xFFB8726E), // 陶土玫瑰
        Color(0xFF6B8A8E), // 柔青灰
        Color(0xFF9C6644)  // 胡桃木
    )
}

private fun colorForSubjectSlice(
    tag: String,
    index: Int,
    palette: List<Color>,
    mutedFallback: Color
): Color = if (tag == FocusInsightsAnalytics.UNCATEGORIZED_TAG) {
    mutedFallback.copy(alpha = 0.56f)
} else {
    palette[index % palette.size]
}

private fun insightsWeekdayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}
