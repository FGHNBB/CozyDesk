package com.cozydesk.app.ui.checkin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.FocusSessionRecord
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.RecentCheckInRecord
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

private const val MAX_CHECK_IN_NOTE_LENGTH = 160
private val WeekdayHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
private val FullDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE)
private val ShortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)
private val MonthTitleFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy 年 M 月", Locale.SIMPLIFIED_CHINESE)

/**
 * 「签到打卡」一级页面（暖色昼夜适配 + 大屏/分屏响应式布局）：
 * 1. 顶部三指标卡（当前连续、历史最长、累计签到天数）；
 * 2. 中部双栏（宽屏并排 / 分屏上下堆叠）：今日签到卡片 + 本月打卡日历；
 * 3. 下部 365 天学习活跃热力图（Canvas 高性能绘制 + 点击查看当日明细）；
 * 4. 底部近期打卡心得时间轴（倒序最近 10 条）。
 */
@Composable
fun CheckInScreen(
    stats: CheckInStats,
    todayCheckIn: DailyCheckIn?,
    allCheckIns: List<DailyCheckIn>,
    heatmapCells: List<HeatmapCell>,
    recentRecords: List<RecentCheckInRecord>,
    onSaveCheckIn: (CheckInMood, String) -> Unit,
    modifier: Modifier = Modifier,
    focusSessions: List<FocusSessionRecord> = emptyList(),
    tasks: List<StudyTask> = emptyList(),
    todayFocusMinutes: Int = 0,
    weeklyFocusMinutes: Int = 0,
    dailyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES,
    weeklyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES,
    todayEpochDay: Long = 0L,
    onNavigateToFocusSpace: () -> Unit = {},
    onUpdateDailyFocusGoalMinutes: (Int) -> Unit = {},
    onUpdateWeeklyFocusGoalMinutes: (Int) -> Unit = {}
) {
    val deskColors = CozyDeskTheme.colors
    val today = remember { LocalDate.now() }
    val safeTodayEpochDay = if (todayEpochDay > 0L) todayEpochDay else today.toEpochDay()
    val checkInByDay = remember(allCheckIns) { allCheckIns.associateBy { it.dateEpochDay } }
    var selectedTab by remember { mutableStateOf(CheckInSubTab.CHECK_IN_HEATMAP) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        DeskSurface(
            modifier = Modifier
                .widthIn(max = if (selectedTab == CheckInSubTab.FOCUS_INSIGHTS) 1140.dp else 1040.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 780.dp
                val isCompactMetrics = maxWidth < 460.dp
                val isCompactHeader = maxWidth < 520.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isCompactHeader) 16.dp else 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 页面标题与今日状态徽章
                    CheckInHeader(
                        today = today,
                        isCheckedInToday = todayCheckIn != null || stats.isCheckedInToday,
                        isCompact = isCompactHeader
                    )

                    // 顶部双视图分段切换（签到与热力图 / 专注洞察）
                    CheckInSubTabSwitcher(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it }
                    )

                    if (selectedTab == CheckInSubTab.FOCUS_INSIGHTS) {
                        FocusInsightsContent(
                            sessions = focusSessions,
                            tasks = tasks,
                            todayEpochDay = safeTodayEpochDay,
                            todayFocusMinutes = todayFocusMinutes,
                            weeklyFocusMinutes = weeklyFocusMinutes,
                            dailyFocusGoalMinutes = dailyFocusGoalMinutes,
                            weeklyFocusGoalMinutes = weeklyFocusGoalMinutes,
                            onNavigateToFocusSpace = onNavigateToFocusSpace,
                            onUpdateDailyFocusGoalMinutes = onUpdateDailyFocusGoalMinutes,
                            onUpdateWeeklyFocusGoalMinutes = onUpdateWeeklyFocusGoalMinutes
                        )
                    } else {
                        // 1. 顶部三指标卡
                        CheckInStatsRow(
                            stats = stats,
                            isCompact = isCompactMetrics
                        )

                        // 2. 中部双栏（宽屏并排 / 分屏堆叠）
                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                TodayCheckInCard(
                                    todayCheckIn = todayCheckIn,
                                    onSaveCheckIn = onSaveCheckIn,
                                    modifier = Modifier.weight(1.05f)
                                )
                                MonthlyCheckInCalendarCard(
                                    today = today,
                                    todayEpochDay = safeTodayEpochDay,
                                    checkInByDay = checkInByDay,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            TodayCheckInCard(
                                todayCheckIn = todayCheckIn,
                                onSaveCheckIn = onSaveCheckIn,
                                modifier = Modifier.fillMaxWidth()
                            )
                            MonthlyCheckInCalendarCard(
                                today = today,
                                todayEpochDay = safeTodayEpochDay,
                                checkInByDay = checkInByDay,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // 3. 下部 365 天学习活跃热力图
                        ActivityHeatmapCard(
                            heatmapCells = heatmapCells,
                            todayEpochDay = safeTodayEpochDay,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // 4. 底部近期打卡心得
                        RecentCheckInRecordsCard(
                            records = recentRecords.take(10),
                            todayEpochDay = safeTodayEpochDay,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckInHeader(
    today: LocalDate,
    isCheckedInToday: Boolean,
    isCompact: Boolean
) {
    val deskColors = CozyDeskTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            color = deskColors.primaryAccent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.3f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.EventAvailable,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "签到打卡",
                style = MaterialTheme.typography.titleLarge,
                color = deskColors.textPrimary,
                maxLines = 1
            )
            Text(
                text = "${today.format(FullDateFormatter)} · ${weekdayChinese(today.dayOfWeek)}",
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isCheckedInToday) {
                deskColors.secondaryAccent.copy(alpha = 0.16f)
            } else {
                deskColors.primaryAccent.copy(alpha = 0.14f)
            },
            border = BorderStroke(
                1.dp,
                if (isCheckedInToday) {
                    deskColors.secondaryAccent.copy(alpha = 0.42f)
                } else {
                    deskColors.primaryAccent.copy(alpha = 0.38f)
                }
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (isCompact) 9.dp else 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isCheckedInToday) Icons.Rounded.CheckCircle else Icons.Rounded.Today,
                    contentDescription = null,
                    tint = if (isCheckedInToday) deskColors.secondaryAccent else deskColors.primaryAccent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isCheckedInToday) "今日已签到" else "今日待签到",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isCheckedInToday) deskColors.secondaryAccent else deskColors.primaryAccent,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CheckInStatsRow(
    stats: CheckInStats,
    isCompact: Boolean
) {
    val deskColors = CozyDeskTheme.colors
    if (isCompact) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CheckInMetricCard(
                label = "当前连续签到",
                value = stats.currentStreak.toString(),
                unit = "天",
                icon = Icons.Rounded.LocalFireDepartment,
                accent = deskColors.primaryAccent,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CheckInMetricCard(
                    label = "历史最长连续",
                    value = stats.longestStreak.toString(),
                    unit = "天",
                    icon = Icons.Rounded.EmojiEvents,
                    accent = deskColors.secondaryAccent,
                    modifier = Modifier.weight(1f)
                )
                CheckInMetricCard(
                    label = "累计签到天数",
                    value = stats.totalDays.toString(),
                    unit = "天",
                    icon = Icons.Rounded.CalendarMonth,
                    accent = deskColors.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CheckInMetricCard(
                label = "当前连续签到",
                value = stats.currentStreak.toString(),
                unit = "天",
                icon = Icons.Rounded.LocalFireDepartment,
                accent = deskColors.primaryAccent,
                modifier = Modifier.weight(1f)
            )
            CheckInMetricCard(
                label = "历史最长连续",
                value = stats.longestStreak.toString(),
                unit = "天",
                icon = Icons.Rounded.EmojiEvents,
                accent = deskColors.secondaryAccent,
                modifier = Modifier.weight(1f)
            )
            CheckInMetricCard(
                label = "累计签到天数",
                value = stats.totalDays.toString(),
                unit = "天",
                icon = Icons.Rounded.CalendarMonth,
                accent = deskColors.primaryAccent,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CheckInMetricCard(
    label: String,
    value: String,
    unit: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.76f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = value,
                        style = TabularNumberTextStyle.copy(
                            fontSize = 26.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayCheckInCard(
    todayCheckIn: DailyCheckIn?,
    onSaveCheckIn: (CheckInMood, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var selectedMood by remember(todayCheckIn?.dateEpochDay, todayCheckIn?.mood) {
        mutableStateOf(todayCheckIn?.mood ?: CheckInMood.STEADY)
    }
    var noteText by remember(todayCheckIn?.dateEpochDay, todayCheckIn?.note) {
        mutableStateOf(todayCheckIn?.note.orEmpty())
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "今日签到",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "选一个此刻的学习状态，留下一句话目标或心得",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CheckInMood.entries.forEach { mood ->
                    val isSelected = selectedMood == mood
                    val moodTint = moodAccentColor(mood, deskColors.primaryAccent, deskColors.secondaryAccent, deskColors.textSecondary)
                    Surface(
                        onClick = { selectedMood = mood },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected) {
                            moodTint.copy(alpha = 0.18f)
                        } else {
                            deskColors.surfaceCard.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) moodTint else deskColors.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = mood.emoji,
                                fontSize = 14.sp
                            )
                            Text(
                                text = mood.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isSelected) deskColors.textPrimary else deskColors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 当前选中状态的轻提示条
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = deskColors.trackInactive.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(text = selectedMood.emoji, fontSize = 13.sp)
                    Text(
                        text = selectedMood.shortHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= MAX_CHECK_IN_NOTE_LENGTH) noteText = it },
                label = { Text("今日心得 / 小目标（可选）") },
                placeholder = { Text("例如：完成高数第三章刷题，保持 4 轮深度专注") },
                minLines = 3,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                supportingText = {
                    Text(
                        text = "${noteText.length}/$MAX_CHECK_IN_NOTE_LENGTH",
                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                        color = deskColors.textSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = deskColors.primaryAccent,
                    unfocusedBorderColor = deskColors.cardBorder,
                    focusedLabelColor = deskColors.primaryAccent,
                    unfocusedLabelColor = deskColors.textSecondary,
                    focusedTextColor = deskColors.textPrimary,
                    unfocusedTextColor = deskColors.textPrimary,
                    cursorColor = deskColors.primaryAccent,
                    focusedContainerColor = deskColors.surfaceCard.copy(alpha = 0.52f),
                    unfocusedContainerColor = deskColors.surfaceCard.copy(alpha = 0.36f)
                )
            )

            Button(
                onClick = { onSaveCheckIn(selectedMood, noteText.trim()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = deskColors.primaryAccent,
                    contentColor = deskColors.onPrimaryAccent
                )
            ) {
                Icon(
                    imageVector = if (todayCheckIn != null) Icons.Rounded.CheckCircle else Icons.Rounded.EventAvailable,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (todayCheckIn != null) "更新今日签到" else "完成今日签到",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun MonthlyCheckInCalendarCard(
    today: LocalDate,
    todayEpochDay: Long,
    checkInByDay: Map<Long, DailyCheckIn>,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val currentMonth = remember(today) { YearMonth.from(today) }
    var displayedMonth by remember { mutableStateOf(currentMonth) }
    var selectedEpochDay by remember(todayEpochDay) { mutableStateOf<Long?>(todayEpochDay) }

    val firstOfMonth = displayedMonth.atDay(1)
    val daysInMonth = displayedMonth.lengthOfMonth()
    // 周一 = 0 ... 周日 = 6
    val leadingEmptyCount = firstOfMonth.dayOfWeek.value - 1
    val totalSlots = leadingEmptyCount + daysInMonth
    val weekRowCount = (totalSlots + 6) / 7

    val selectedRecord = selectedEpochDay?.let { checkInByDay[it] }
    val checkedInCountInMonth = remember(displayedMonth, checkInByDay) {
        (1..daysInMonth).count { day ->
            checkInByDay.containsKey(displayedMonth.atDay(day).toEpochDay())
        }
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
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 月份切换头部
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayedMonth.format(MonthTitleFormatter),
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.titleMedium.fontSize,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "本月已签到 $checkedInCountInMonth 天",
                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                        color = deskColors.textSecondary
                    )
                }

                if (displayedMonth != currentMonth) {
                    Surface(
                        onClick = {
                            displayedMonth = currentMonth
                            selectedEpochDay = todayEpochDay
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = deskColors.primaryAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "回到本月",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.primaryAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.65f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "上个月",
                            tint = deskColors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.65f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "下个月",
                            tint = deskColors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 周一至周日列头与紧凑日历网格
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    WeekdayHeaders.forEach { dayLabel ->
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (row in 0 until weekRowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (col in 0..6) {
                                val slotIndex = row * 7 + col
                                val dayNumber = slotIndex - leadingEmptyCount + 1
                                if (dayNumber in 1..daysInMonth) {
                                    val cellDate = displayedMonth.atDay(dayNumber)
                                    val epochDay = cellDate.toEpochDay()
                                    val record = checkInByDay[epochDay]
                                    val isCheckedIn = record != null
                                    val isToday = epochDay == todayEpochDay
                                    val isSelected = epochDay == selectedEpochDay
                                    val isFuture = epochDay > todayEpochDay

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .then(
                                                    when {
                                                        isCheckedIn -> Modifier.background(deskColors.primaryAccent)
                                                        isSelected -> Modifier.background(deskColors.trackInactive.copy(alpha = 0.65f))
                                                        else -> Modifier
                                                    }
                                                )
                                                .then(
                                                    when {
                                                        isToday && isCheckedIn -> Modifier.border(2.dp, deskColors.textPrimary.copy(alpha = 0.72f), CircleShape)
                                                        isToday -> Modifier.border(1.5.dp, deskColors.primaryAccent, CircleShape)
                                                        isSelected -> Modifier.border(1.5.dp, deskColors.primaryAccent.copy(alpha = 0.6f), CircleShape)
                                                        else -> Modifier
                                                    }
                                                )
                                                .clickable(enabled = !isFuture) {
                                                    selectedEpochDay = epochDay
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = dayNumber.toString(),
                                                style = TabularNumberTextStyle.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isCheckedIn || isToday) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = when {
                                                    isCheckedIn -> deskColors.onPrimaryAccent
                                                    isFuture -> deskColors.textSecondary.copy(alpha = 0.42f)
                                                    isToday -> deskColors.primaryAccent
                                                    else -> deskColors.textPrimary
                                                },
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 选中日期详情
            val selDay = selectedEpochDay
            AnimatedVisibility(
                visible = selDay != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                if (selDay != null) {
                    val dateLabel = LocalDate.ofEpochDay(selDay).format(ShortDateFormatter)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.surfaceCard.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.8f))
                    ) {
                        if (selectedRecord != null) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = dateLabel,
                                        style = TabularNumberTextStyle.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = deskColors.textPrimary
                                    )
                                    Text(
                                        text = "${selectedRecord.mood.emoji} ${selectedRecord.mood.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = deskColors.primaryAccent
                                    )
                                }
                                Text(
                                    text = selectedRecord.note.ifBlank { "当日已签到，未填写文字心得。" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = deskColors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = "$dateLabel · 当日暂无签到记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityHeatmapCard(
    heatmapCells: List<HeatmapCell>,
    todayEpochDay: Long,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val normalizedCells = remember(heatmapCells, todayEpochDay) {
        if (heatmapCells.isNotEmpty()) {
            heatmapCells.sortedBy { it.dateEpochDay }
        } else {
            ((todayEpochDay - 364L)..todayEpochDay).map { HeatmapCell(dateEpochDay = it) }
        }
    }
    val activeDayCount = remember(normalizedCells) { normalizedCells.count { it.hasActivity } }
    val totalFocusMinutes = remember(normalizedCells) { normalizedCells.sumOf { it.focusMinutes } }

    // 对齐首列到周一
    val firstDate = remember(normalizedCells) { LocalDate.ofEpochDay(normalizedCells.first().dateEpochDay) }
    val leadingOffset = remember(firstDate) { firstDate.dayOfWeek.value - 1 }
    val totalSlots = leadingOffset + normalizedCells.size
    val weekCount = remember(totalSlots) { (totalSlots + 6) / 7 }

    var selectedCell by remember(todayEpochDay) { mutableStateOf<HeatmapCell?>(null) }

    val levelColors = remember(deskColors.trackInactive, deskColors.secondaryAccent, deskColors.primaryAccent, deskColors.isNight) {
        if (deskColors.isNight) {
            listOf(
                deskColors.trackInactive.copy(alpha = 0.72f),
                lerp(deskColors.trackInactive, deskColors.secondaryAccent, 0.38f),
                lerp(deskColors.secondaryAccent, deskColors.primaryAccent, 0.44f),
                deskColors.primaryAccent.copy(alpha = 0.74f),
                deskColors.primaryAccent
            )
        } else {
            listOf(
                deskColors.trackInactive.copy(alpha = 0.80f),
                lerp(deskColors.trackInactive, deskColors.secondaryAccent, 0.42f),
                lerp(deskColors.secondaryAccent, deskColors.primaryAccent, 0.38f),
                deskColors.primaryAccent.copy(alpha = 0.76f),
                deskColors.primaryAccent
            )
        }
    }

    // 月份标签位置
    val monthMarkers = remember(normalizedCells, leadingOffset, weekCount) {
        val result = mutableListOf<Pair<Int, String>>()
        var lastMonthKey = -1
        normalizedCells.forEachIndexed { idx, cell ->
            val d = LocalDate.ofEpochDay(cell.dateEpochDay)
            val monthKey = d.year * 12 + d.monthValue
            if (monthKey != lastMonthKey && (d.dayOfMonth <= 7 || idx == 0)) {
                val col = (idx + leadingOffset) / 7
                if (col <= (weekCount - 3).coerceAtLeast(0) &&
                    (result.isEmpty() || col - result.last().first >= 3)
                ) {
                    result.add(col to "${d.monthValue}月")
                    lastMonthKey = monthKey
                }
            }
        }
        result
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
            // 标题 + 图例
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "365 天学习活跃热力图",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "近一年活跃 $activeDayCount 天 · 累计专注 ${formatMinutesShort(totalFocusMinutes)}",
                        style = TabularNumberTextStyle.copy(fontSize = 12.sp),
                        color = deskColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 0-4 图例
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "少",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary
                    )
                    levelColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(color)
                        )
                    }
                    Text(
                        text = "多",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            // 热力图主体（左侧固定周几标签 + 右侧自适应宽屏平铺 / 窄屏横滑）
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val gutterWidth = 22.dp
                val availWidth = (maxWidth - gutterWidth - 8.dp).coerceAtLeast(180.dp)
                val gapDp: Dp = 3.dp
                val idealCell = (availWidth - gapDp * (weekCount - 1)) / weekCount
                val cellSize: Dp = idealCell.coerceIn(11.5.dp, 16.dp)
                val stepDp: Dp = cellSize + gapDp
                val totalCanvasWidth = stepDp * weekCount - gapDp
                val totalCanvasHeight = stepDp * 7 - gapDp

                val scrollState = rememberScrollState()
                LaunchedEffect(totalCanvasWidth, availWidth) {
                    if (totalCanvasWidth > availWidth && scrollState.maxValue > 0) {
                        scrollState.scrollTo(scrollState.maxValue)
                    }
                }

                val density = LocalDensity.current
                val cellPx = with(density) { cellSize.toPx() }
                val gapPx = with(density) { gapDp.toPx() }
                val stepPx = cellPx + gapPx
                val cornerPx = with(density) { 3.dp.toPx() }
                val highlightStrokePx = with(density) { 1.6.dp.toPx() }

                Row(modifier = Modifier.fillMaxWidth()) {
                    // 固定周几标签列（与 7 行对齐）
                    Column(
                        modifier = Modifier
                            .width(gutterWidth)
                            .padding(top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(gapDp)
                    ) {
                        listOf("一", "", "三", "", "五", "", "日").forEach { label ->
                            Box(
                                modifier = Modifier.height(cellSize),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (label.isNotEmpty()) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = deskColors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(scrollState)
                    ) {
                        Column {
                            // 月份标尺
                            Box(
                                modifier = Modifier
                                    .width(totalCanvasWidth)
                                    .height(16.dp)
                            ) {
                                monthMarkers.forEach { (col, label) ->
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = deskColors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(start = stepDp * col)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Canvas(
                                modifier = Modifier
                                    .size(width = totalCanvasWidth, height = totalCanvasHeight)
                                    .pointerInput(normalizedCells, leadingOffset, stepPx) {
                                        detectTapGestures { offset ->
                                            val col = floor(offset.x / stepPx).toInt()
                                            val row = floor(offset.y / stepPx).toInt()
                                            if (col in 0 until weekCount && row in 0..6) {
                                                val idx = col * 7 + row - leadingOffset
                                                if (idx in normalizedCells.indices) {
                                                    val tapped = normalizedCells[idx]
                                                    selectedCell = if (selectedCell?.dateEpochDay == tapped.dateEpochDay) {
                                                        null
                                                    } else {
                                                        tapped
                                                    }
                                                }
                                            }
                                        }
                                    }
                            ) {
                                val cornerRadius = CornerRadius(cornerPx, cornerPx)
                                val cellSizeObj = Size(cellPx, cellPx)
                                val selectedDay = selectedCell?.dateEpochDay

                                normalizedCells.forEachIndexed { idx, cell ->
                                    val slot = idx + leadingOffset
                                    val col = slot / 7
                                    val row = slot % 7
                                    val topLeft = Offset(col * stepPx, row * stepPx)

                                    drawRoundRect(
                                        color = levelColors[cell.clampedLevel],
                                        topLeft = topLeft,
                                        size = cellSizeObj,
                                        cornerRadius = cornerRadius
                                    )

                                    when {
                                        cell.dateEpochDay == selectedDay -> {
                                            drawRoundRect(
                                                color = deskColors.textPrimary,
                                                topLeft = topLeft,
                                                size = cellSizeObj,
                                                cornerRadius = cornerRadius,
                                                style = Stroke(width = highlightStrokePx)
                                            )
                                        }
                                        cell.dateEpochDay == todayEpochDay -> {
                                            drawRoundRect(
                                                color = deskColors.textPrimary.copy(alpha = 0.55f),
                                                topLeft = topLeft,
                                                size = cellSizeObj,
                                                cornerRadius = cornerRadius,
                                                style = Stroke(width = highlightStrokePx * 0.75f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 点击后的轻量详情条
            val activeCell = selectedCell
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = deskColors.surfaceCard.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.8f))
            ) {
                if (activeCell == null) {
                    Text(
                        text = "点击任意热力格，查看当日专注分钟、轮数与签到心得",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                } else {
                    val dateText = LocalDate.ofEpochDay(activeCell.dateEpochDay).format(FullDateFormatter)
                    val detailSummary = buildString {
                        append(dateText)
                        append(" · ")
                        append("专注 ${activeCell.focusMinutes} 分钟（${activeCell.focusRounds} 轮）")
                        if (activeCell.mood != null) {
                            append(" · ${activeCell.mood.emoji} ${activeCell.mood.label}")
                        } else if (activeCell.checkedIn) {
                            append(" · 已签到")
                        }
                    }
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = detailSummary,
                            style = TabularNumberTextStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = deskColors.textPrimary
                        )
                        if (activeCell.note.isNotBlank()) {
                            Text(
                                text = "心得：${activeCell.note}",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCheckInRecordsCard(
    records: List<RecentCheckInRecord>,
    todayEpochDay: Long,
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
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "近期打卡心得",
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (records.isNotEmpty()) {
                    Text(
                        text = "最近 ${records.size} 条",
                        style = TabularNumberTextStyle.copy(fontSize = 12.sp),
                        color = deskColors.textSecondary
                    )
                }
            }

            if (records.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "还没有打卡心得记录",
                            style = MaterialTheme.typography.titleSmall,
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "完成今日签到后，每日的心情状态与学习小记都会沉淀在这里",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    records.forEachIndexed { index, record ->
                        RecentCheckInRow(
                            record = record,
                            todayEpochDay = todayEpochDay
                        )
                        if (index < records.lastIndex) {
                            HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.38f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentCheckInRow(
    record: RecentCheckInRecord,
    todayEpochDay: Long
) {
    val deskColors = CozyDeskTheme.colors
    val date = LocalDate.ofEpochDay(record.checkIn.dateEpochDay)
    val relativeLabel = when (record.checkIn.dateEpochDay) {
        todayEpochDay -> "今天"
        todayEpochDay - 1L -> "昨天"
        else -> weekdayChinese(date.dayOfWeek)
    }
    val moodTint = moodAccentColor(
        mood = record.checkIn.mood,
        primary = deskColors.primaryAccent,
        secondary = deskColors.secondaryAccent,
        muted = deskColors.textSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${date.format(ShortDateFormatter)} · $relativeLabel",
                style = TabularNumberTextStyle.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = deskColors.textPrimary,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = moodTint.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, moodTint.copy(alpha = 0.34f)),
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Text(
                    text = "${record.checkIn.mood.emoji} ${record.checkIn.mood.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = deskColors.trackInactive.copy(alpha = 0.62f),
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Text(
                    text = "🍅 ${record.focusRounds} 轮 · ${record.focusMinutes} 分钟",
                    style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                    color = deskColors.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Text(
            text = record.checkIn.note.ifBlank { "已完成当日签到，保持静心前行。" },
            style = MaterialTheme.typography.bodyMedium,
            color = if (record.checkIn.note.isNotBlank()) deskColors.textPrimary else deskColors.textSecondary
        )
    }
}

private fun moodAccentColor(
    mood: CheckInMood,
    primary: Color,
    secondary: Color,
    muted: Color
): Color = when (mood) {
    CheckInMood.FOCUSED -> primary
    CheckInMood.CALM -> secondary
    CheckInMood.STEADY -> primary.copy(alpha = 0.85f)
    CheckInMood.TIRED -> muted
    CheckInMood.STRESSED -> lerp(primary, muted, 0.28f)
}

private fun weekdayChinese(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

private fun formatMinutesShort(minutes: Int): String = when {
    minutes <= 0 -> "0 分钟"
    minutes < 60 -> "$minutes 分钟"
    minutes % 60 == 0 -> "${minutes / 60} 小时"
    else -> "${minutes / 60} 小时 ${minutes % 60} 分钟"
}
