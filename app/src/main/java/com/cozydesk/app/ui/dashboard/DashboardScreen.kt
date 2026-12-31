package com.cozydesk.app.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.CountdownCalculator
import com.cozydesk.app.domain.model.CountdownEvent
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.ui.checkin.FocusGoalEditDialog
import com.cozydesk.app.ui.checkin.FocusGoalEditPill
import com.cozydesk.app.ui.checkin.FocusGoalLinearItem
import com.cozydesk.app.ui.checkin.FocusGoalMiniRing
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import java.time.LocalTime
import kotlin.math.roundToInt

private const val MAX_PREVIEW_TASKS = 6

/**
 * 「工作台总览」一级页面（暖色昼夜适配 + 大屏/分屏响应式布局）：
 * 1. 顶部动态问候与连续打卡激励横幅 + 快捷跳转按钮；
 * 2. 核心四指标卡（宽屏 4 列、中屏 2×2、窄屏堆叠）；
 * 3. 主体双栏（分屏自动上下堆叠）：待办清单速览 + 快捷番茄钟。
 */
@Composable
fun DashboardScreen(
    checkInStats: CheckInStats,
    todayCheckIn: DailyCheckIn?,
    todayStats: TodayFocusStats,
    weeklyFocusMinutes: Int,
    activeTasks: List<StudyTask>,
    completedTasksCount: Int,
    pomodoroState: PomodoroTimerState,
    activeFocusTask: StudyTask?,
    onNavigateToCheckIn: () -> Unit,
    onNavigateToFocusSpace: () -> Unit,
    onNavigateToPlanner: () -> Unit,
    onToggleTaskCompleted: (StudyTask) -> Unit,
    onFocusTaskAndOpenSpace: (Long) -> Unit,
    onToggleTimerStartPause: () -> Unit,
    onEnterPureFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    countdownEvents: List<CountdownEvent> = emptyList(),
    todayEpochDay: Long = 0L,
    onOpenCountdownManager: () -> Unit = {},
    dailyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES,
    weeklyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES,
    onUpdateDailyFocusGoalMinutes: (Int) -> Unit = {},
    onUpdateWeeklyFocusGoalMinutes: (Int) -> Unit = {}
) {
    val deskColors = CozyDeskTheme.colors
    var showGoalEditDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        DeskSurface(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 780.dp
                val isMedium = maxWidth >= 460.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (maxWidth < 520.dp) 16.dp else 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. 顶部问候横幅
                    DashboardGreetingBanner(
                        checkInStats = checkInStats,
                        todayCheckIn = todayCheckIn,
                        isWide = isWide,
                        onNavigateToCheckIn = onNavigateToCheckIn,
                        onNavigateToFocusSpace = onNavigateToFocusSpace
                    )

                    // 2. 核心四指标卡
                    DashboardMetricsGrid(
                        checkInStats = checkInStats,
                        todayStats = todayStats,
                        weeklyFocusMinutes = weeklyFocusMinutes,
                        activeTasksCount = activeTasks.size,
                        completedTasksCount = completedTasksCount,
                        isWide = isWide,
                        isMedium = isMedium
                    )

                    // 2.2 PRD #3: 温柔每日 / 每周专注目标进度
                    DashboardFocusGoalCard(
                        todayFocusMinutes = todayStats.totalFocusMinutes,
                        weeklyFocusMinutes = weeklyFocusMinutes,
                        dailyGoalMinutes = dailyFocusGoalMinutes,
                        weeklyGoalMinutes = weeklyFocusGoalMinutes,
                        isWide = isWide,
                        onOpenInsights = onNavigateToCheckIn,
                        onEditGoals = { showGoalEditDialog = true }
                    )

                    // 2.5 备考 / 重要节点倒数日卡片（最多展示 3 个近期节点，点击打开管理弹窗）
                    DashboardCountdownCard(
                        events = countdownEvents,
                        todayEpochDay = todayEpochDay,
                        onOpenManager = onOpenCountdownManager
                    )

                    // 3. 主体双栏（待办速览 + 快捷番茄钟）
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            DashboardTaskPreviewCard(
                                activeTasks = activeTasks,
                                activeFocusTaskId = activeFocusTask?.id,
                                onToggleTaskCompleted = onToggleTaskCompleted,
                                onFocusTaskAndOpenSpace = onFocusTaskAndOpenSpace,
                                onNavigateToPlanner = onNavigateToPlanner,
                                modifier = Modifier.weight(1.22f)
                            )
                            DashboardQuickPomodoroCard(
                                pomodoroState = pomodoroState,
                                activeFocusTask = activeFocusTask,
                                onToggleTimerStartPause = onToggleTimerStartPause,
                                onEnterPureFullscreen = onEnterPureFullscreen,
                                modifier = Modifier.weight(0.95f)
                            )
                        }
                    } else {
                        DashboardQuickPomodoroCard(
                            pomodoroState = pomodoroState,
                            activeFocusTask = activeFocusTask,
                            onToggleTimerStartPause = onToggleTimerStartPause,
                            onEnterPureFullscreen = onEnterPureFullscreen,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DashboardTaskPreviewCard(
                            activeTasks = activeTasks,
                            activeFocusTaskId = activeFocusTask?.id,
                            onToggleTaskCompleted = onToggleTaskCompleted,
                            onFocusTaskAndOpenSpace = onFocusTaskAndOpenSpace,
                            onNavigateToPlanner = onNavigateToPlanner,
                            modifier = Modifier.fillMaxWidth()
                        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardGreetingBanner(
    checkInStats: CheckInStats,
    todayCheckIn: DailyCheckIn?,
    isWide: Boolean,
    onNavigateToCheckIn: () -> Unit,
    onNavigateToFocusSpace: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val greeting = remember { resolveGreeting(LocalTime.now().hour) }
    val motivationText = remember(checkInStats, todayCheckIn) {
        when {
            todayCheckIn != null && checkInStats.currentStreak > 1 ->
                "今日已签到（${todayCheckIn.mood.emoji} ${todayCheckIn.mood.label}）· 已连续坚持 ${checkInStats.currentStreak} 天，保持这份节奏"
            todayCheckIn != null ->
                "今日已签到（${todayCheckIn.mood.emoji} ${todayCheckIn.mood.label}）· 好的开始让专注更轻盈"
            checkInStats.currentStreak > 0 ->
                "当前已连续打卡 ${checkInStats.currentStreak} 天，完成今日签到即可续上连击"
            else ->
                "新的一天从一次静心专注与签到开始，点亮今天的学习记录"
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        val actionButtons: @Composable () -> Unit = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onNavigateToCheckIn,
                    shape = RoundedCornerShape(12.dp),
                    color = if (todayCheckIn != null) {
                        deskColors.secondaryAccent.copy(alpha = 0.14f)
                    } else {
                        deskColors.primaryAccent.copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (todayCheckIn != null) {
                            deskColors.secondaryAccent.copy(alpha = 0.42f)
                        } else {
                            deskColors.primaryAccent.copy(alpha = 0.42f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = null,
                            tint = if (todayCheckIn != null) deskColors.secondaryAccent else deskColors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (todayCheckIn != null) "已签到" else "今日签到",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (todayCheckIn != null) deskColors.secondaryAccent else deskColors.primaryAccent,
                            maxLines = 1
                        )
                    }
                }

                Button(
                    onClick = onNavigateToFocusSpace,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = deskColors.primaryAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "进入专注",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = deskColors.primaryAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.34f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "$greeting，欢迎回到书桌",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = motivationText,
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                actionButtons()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "$greeting，欢迎回到书桌",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = motivationText,
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                actionButtons()
            }
        }
    }
}

@Composable
private fun DashboardMetricsGrid(
    checkInStats: CheckInStats,
    todayStats: TodayFocusStats,
    weeklyFocusMinutes: Int,
    activeTasksCount: Int,
    completedTasksCount: Int,
    isWide: Boolean,
    isMedium: Boolean
) {
    val deskColors = CozyDeskTheme.colors
    val totalTasks = activeTasksCount + completedTasksCount
    val completionPercent = if (totalTasks <= 0) 0 else ((completedTasksCount.toFloat() / totalTasks.toFloat()) * 100f).roundToInt()

    val items = listOf(
        DashboardMetricItem(
            label = "连续签到",
            value = "${checkInStats.currentStreak} 天",
            subtitle = "最长 ${checkInStats.longestStreak} 天 · 累计 ${checkInStats.totalDays} 天",
            icon = Icons.Rounded.LocalFireDepartment,
            accent = deskColors.primaryAccent
        ),
        DashboardMetricItem(
            label = "今日专注",
            value = "${todayStats.totalFocusMinutes} 分钟",
            subtitle = "已完成 ${todayStats.completedPomodoros} 轮番茄",
            icon = Icons.Rounded.Schedule,
            accent = deskColors.primaryAccent
        ),
        DashboardMetricItem(
            label = "任务完成率",
            value = "$completionPercent%",
            subtitle = "已完成 $completedTasksCount / $totalTasks 项",
            icon = Icons.Rounded.CheckCircleOutline,
            accent = deskColors.secondaryAccent
        ),
        DashboardMetricItem(
            label = "本周专注",
            value = formatFriendlyDuration(weeklyFocusMinutes),
            subtitle = "周一至今累计专注",
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            accent = deskColors.secondaryAccent
        )
    )

    when {
        isWide -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items.forEach { item ->
                    DashboardMetricCard(
                        item = item,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        isMedium -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardMetricCard(item = items[0], modifier = Modifier.weight(1f))
                    DashboardMetricCard(item = items[1], modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardMetricCard(item = items[2], modifier = Modifier.weight(1f))
                    DashboardMetricCard(item = items[3], modifier = Modifier.weight(1f))
                }
            }
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { item ->
                    DashboardMetricCard(
                        item = item,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private data class DashboardMetricItem(
    val label: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
private fun DashboardMetricCard(
    item: DashboardMetricItem,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = item.accent.copy(alpha = 0.14f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = item.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = item.value,
                style = TabularNumberTextStyle.copy(
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = deskColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                color = deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardTaskPreviewCard(
    activeTasks: List<StudyTask>,
    activeFocusTaskId: Long?,
    onToggleTaskCompleted: (StudyTask) -> Unit,
    onFocusTaskAndOpenSpace: (Long) -> Unit,
    onNavigateToPlanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val previewTasks = activeTasks.take(MAX_PREVIEW_TASKS)
    val hiddenCount = (activeTasks.size - previewTasks.size).coerceAtLeast(0)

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
                    imageVector = Icons.Rounded.Checklist,
                    contentDescription = null,
                    tint = deskColors.secondaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "待办清单速览",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.78f)
                ) {
                    Text(
                        text = "${activeTasks.size}",
                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                        color = deskColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = onNavigateToPlanner,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "查看全部待办",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.primaryAccent
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = deskColors.primaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (previewTasks.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.72f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Checklist,
                            contentDescription = null,
                            tint = deskColors.secondaryAccent.copy(alpha = 0.75f),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "当前没有待办任务",
                            style = MaterialTheme.typography.titleSmall,
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "在「待办计划」拆解学习目标后，可在此一键勾选或直达专注",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                        Button(
                            onClick = onNavigateToPlanner,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = deskColors.primaryAccent,
                                contentColor = deskColors.onPrimaryAccent
                            )
                        ) {
                            Text("前往待办计划", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    previewTasks.forEach { task ->
                        DashboardTaskRow(
                            task = task,
                            isActiveFocus = task.id == activeFocusTaskId,
                            onToggleCompleted = { onToggleTaskCompleted(task) },
                            onFocusAndOpenSpace = { onFocusTaskAndOpenSpace(task.id) }
                        )
                    }
                }

                if (hiddenCount > 0) {
                    Surface(
                        onClick = onNavigateToPlanner,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = "还有 $hiddenCount 项进行中任务，点击查看全部待办 →",
                            style = TabularNumberTextStyle.copy(fontSize = 12.sp),
                            color = deskColors.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardTaskRow(
    task: StudyTask,
    isActiveFocus: Boolean,
    onToggleCompleted: () -> Unit,
    onFocusAndOpenSpace: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val progress = if (task.estimatedPomodoros <= 0) {
        0f
    } else {
        (task.completedPomodoros.toFloat() / task.estimatedPomodoros.toFloat()).coerceIn(0f, 1f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onFocusAndOpenSpace),
        shape = RoundedCornerShape(14.dp),
        color = if (isActiveFocus) {
            deskColors.primaryAccent.copy(alpha = 0.12f)
        } else {
            deskColors.surfaceCard.copy(alpha = 0.68f)
        },
        border = BorderStroke(
            1.dp,
            if (isActiveFocus) deskColors.primaryAccent.copy(alpha = 0.5f) else deskColors.cardBorder.copy(alpha = 0.85f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 圆形完成勾选项
            Surface(
                onClick = onToggleCompleted,
                modifier = Modifier.size(22.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.65f),
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (isActiveFocus) {
                        deskColors.primaryAccent.copy(alpha = 0.72f)
                    } else {
                        deskColors.textSecondary.copy(alpha = 0.45f)
                    }
                )
            ) {}

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = deskColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!task.subjectTag.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isActiveFocus) {
                                deskColors.primaryAccent.copy(alpha = 0.16f)
                            } else {
                                deskColors.trackInactive.copy(alpha = 0.72f)
                            }
                        ) {
                            Text(
                                text = task.subjectTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActiveFocus) deskColors.primaryAccent else deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }

                    // 番茄迷你进度条
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(deskColors.trackInactive)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isActiveFocus) deskColors.primaryAccent else deskColors.secondaryAccent
                                )
                        )
                    }

                    Text(
                        text = "${task.completedPomodoros}/${task.estimatedPomodoros} 🍅",
                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                        color = deskColors.textSecondary,
                        maxLines = 1
                    )
                }
            }

            Surface(
                onClick = onFocusAndOpenSpace,
                shape = RoundedCornerShape(10.dp),
                color = if (isActiveFocus) {
                    deskColors.primaryAccent
                } else {
                    deskColors.primaryAccent.copy(alpha = 0.14f)
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        tint = if (isActiveFocus) deskColors.onPrimaryAccent else deskColors.primaryAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isActiveFocus) "专注中" else "聚焦",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActiveFocus) deskColors.onPrimaryAccent else deskColors.primaryAccent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardQuickPomodoroCard(
    pomodoroState: PomodoroTimerState,
    activeFocusTask: StudyTask?,
    onToggleTimerStartPause: () -> Unit,
    onEnterPureFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    countdownEvents: List<CountdownEvent> = emptyList(),
    todayEpochDay: Long = 0L,
    onOpenCountdownManager: () -> Unit = {},
    dailyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES,
    weeklyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES
) {
    val deskColors = CozyDeskTheme.colors
    val modeAccent = if (pomodoroState.mode.isBreak) {
        deskColors.secondaryAccent
    } else {
        deskColors.primaryAccent
    }
    val animatedProgress by animateFloatAsState(
        targetValue = pomodoroState.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360),
        label = "dashboardPomodoroRing"
    )
    val boundTaskTitle = activeFocusTask?.title ?: pomodoroState.activeTaskTitle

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
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "快捷番茄钟",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = modeAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = pomodoroState.mode.phaseTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = modeAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 进度圆环 + 等宽大号倒计时
            Box(
                modifier = Modifier.size(168.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 10.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    val topLeft = Offset(inset, inset)

                    drawArc(
                        color = deskColors.trackInactive,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = modeAccent,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = pomodoroState.formattedTime,
                        style = PomodoroTimerTextStyle.copy(
                            fontSize = if (pomodoroState.formattedTime.length > 5) 28.sp else 36.sp,
                            lineHeight = 40.sp
                        ),
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = if (pomodoroState.isRunning) {
                            "正在进行"
                        } else if (pomodoroState.mode == PomodoroMode.STOPWATCH && pomodoroState.displaySeconds > 0) {
                            "已暂停"
                        } else if (pomodoroState.displaySeconds < pomodoroState.totalSeconds && pomodoroState.mode != PomodoroMode.STOPWATCH) {
                            "已暂停"
                        } else {
                            "准备就绪"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            // 当前专注周期进度点
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val filledDots = pomodoroState.completedFocusInCycle % 4
                repeat(4) { idx ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx < filledDots) deskColors.primaryAccent
                                else deskColors.trackInactive
                            )
                    )
                }
            }

            // 绑定任务提示条
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = deskColors.surfaceCard.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        tint = if (boundTaskTitle != null) deskColors.primaryAccent else deskColors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = boundTaskTitle ?: "未绑定专注任务，自由计时中",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (boundTaskTitle != null) deskColors.textPrimary else deskColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 主按钮（开始/暂停）+ 次按钮（进入沉浸全屏）
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleTimerStartPause,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = modeAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Icon(
                        imageVector = if (pomodoroState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (pomodoroState.isRunning) "暂停计时" else "开始计时",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Surface(
                    onClick = onEnterPureFullscreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = null,
                            tint = deskColors.textPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "进入沉浸全屏",
                            style = MaterialTheme.typography.labelLarge,
                            color = deskColors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardFocusGoalCard(
    todayFocusMinutes: Int,
    weeklyFocusMinutes: Int,
    dailyGoalMinutes: Int,
    weeklyGoalMinutes: Int,
    isWide: Boolean,
    onOpenInsights: () -> Unit,
    onEditGoals: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val dailyProgress = remember(todayFocusMinutes, dailyGoalMinutes) {
        FocusGoalPolicy.computeProgress(todayFocusMinutes, dailyGoalMinutes, isDaily = true)
    }
    val weeklyProgress = remember(weeklyFocusMinutes, weeklyGoalMinutes) {
        FocusGoalPolicy.computeProgress(weeklyFocusMinutes, weeklyGoalMinutes, isDaily = false)
    }

    Surface(
        onClick = onOpenInsights,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "专注目标进度",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                FocusGoalEditPill(onClick = onEditGoals)
                Text(
                    text = "查看专注洞察 →",
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.primaryAccent
                )
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FocusGoalMiniRing(
                            progress = dailyProgress,
                            accent = deskColors.primaryAccent,
                            size = 44.dp
                        )
                        FocusGoalLinearItem(
                            label = "今日专注目标",
                            progress = dailyProgress,
                            baseAccent = deskColors.primaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FocusGoalMiniRing(
                            progress = weeklyProgress,
                            accent = deskColors.secondaryAccent,
                            size = 44.dp
                        )
                        FocusGoalLinearItem(
                            label = "本周专注目标",
                            progress = weeklyProgress,
                            baseAccent = deskColors.secondaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
}

@Composable
private fun DashboardCountdownCard(
    events: List<CountdownEvent>,
    todayEpochDay: Long,
    onOpenManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val safeToday = if (todayEpochDay > 0L) todayEpochDay else java.time.LocalDate.now().toEpochDay()
    val topEvents = remember(events, safeToday) {
        CountdownCalculator.resolveDashboardTopEvents(events, safeToday, limit = 3)
    }

    Surface(
        onClick = onOpenManager,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    text = "重要节点倒数日",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary
                )
                if (events.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.78f)
                    ) {
                        Text(
                            text = "${events.size}",
                            style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                            color = deskColors.textSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "管理倒数日 →",
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.primaryAccent
                )
            }

            if (topEvents.isEmpty()) {
                Text(
                    text = "点击添加考试、论文截稿等重要节点，自动在专注空间顶部陪伴提醒",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    topEvents.forEach { event ->
                        val remaining = CountdownCalculator.daysRemaining(event.targetEpochDay, safeToday)
                        val isExpired = remaining < 0L
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = if (event.isFocus && !isExpired) {
                                deskColors.primaryAccent.copy(alpha = 0.12f)
                            } else {
                                deskColors.surfaceCard.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (event.isFocus && !isExpired) {
                                    deskColors.primaryAccent.copy(alpha = 0.45f)
                                } else {
                                    deskColors.cardBorder.copy(alpha = 0.78f)
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = event.title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                        color = if (isExpired) deskColors.textSecondary else deskColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!event.tag.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = deskColors.trackInactive.copy(alpha = 0.72f)
                                        ) {
                                            Text(
                                                text = event.tag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = deskColors.textSecondary,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = CountdownCalculator.formatCountdownLabel(remaining),
                                    style = TabularNumberTextStyle.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (isExpired) deskColors.textSecondary else deskColors.primaryAccent,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun resolveGreeting(hour: Int): String = when (hour) {
    in 5..8 -> "早上好"
    in 9..11 -> "上午好"
    in 12..13 -> "中午好"
    in 14..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了"
}

private fun formatFriendlyDuration(totalMinutes: Int): String = when {
    totalMinutes <= 0 -> "0 分钟"
    totalMinutes < 60 -> "$totalMinutes 分钟"
    totalMinutes % 60 == 0 -> "${totalMinutes / 60} 小时"
    else -> "${totalMinutes / 60} 小时 ${totalMinutes % 60} 分钟"
}
