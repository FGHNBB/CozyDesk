package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.ui.components.DialogWindowBlurEffect
import com.cozydesk.app.ui.components.FrostedGlassSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

private enum class FullPlannerTab {
    ACTIVE,
    COMPLETED
}

private val PlannerQuickSubjectTags = listOf("数学", "英语", "专业课", "刷题", "阅读", "写作")

/**
 * 「待办计划」一级页面完整暖色半透面板（完整保留 Phase 2 Room 持久化能力）：
 * - 顶部今日专注概览条（完成轮数、总分钟数、进行中/已完成计数、当前专注任务）；
 * - 进行中 / 已完成双页签 + 添加任务 / 编辑 / 删除弹窗 + 清空已完成；
 * - 支持一键「设为当前专注」并自动跳转回专注空间。
 */
@Composable
fun PlannerFullView(
    activeTasks: List<StudyTask>,
    completedTasks: List<StudyTask>,
    activeFocusTask: StudyTask?,
    todayStats: TodayFocusStats,
    onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    onUpdateTask: (StudyTask) -> Unit,
    onToggleTaskCompleted: (StudyTask) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompletedTasks: () -> Unit,
    onSelectActiveTask: (Long?) -> Unit,
    onFocusTaskAndOpenSpace: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var currentTab by remember { mutableStateOf(FullPlannerTab.ACTIVE) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<StudyTask?>(null) }

    val displayedTasks = if (currentTab == FullPlannerTab.ACTIVE) activeTasks else completedTasks

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // 1. 今日专注摘要横幅
                TodayFocusSummaryBanner(
                    todayStats = todayStats,
                    activeCount = activeTasks.size,
                    completedCount = completedTasks.size,
                    activeFocusTask = activeFocusTask,
                    onClearActiveFocus = { onSelectActiveTask(null) }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 2. 页签与操作栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .width(260.dp)
                            .height(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.68f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PlannerSegmentTab(
                                label = "进行中 (${activeTasks.size})",
                                selected = currentTab == FullPlannerTab.ACTIVE,
                                onClick = { currentTab = FullPlannerTab.ACTIVE },
                                modifier = Modifier.weight(1f)
                            )
                            PlannerSegmentTab(
                                label = "已完成 (${completedTasks.size})",
                                selected = currentTab == FullPlannerTab.COMPLETED,
                                onClick = { currentTab = FullPlannerTab.COMPLETED },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (currentTab == FullPlannerTab.COMPLETED && completedTasks.isNotEmpty()) {
                        Surface(
                            onClick = onClearCompletedTasks,
                            modifier = Modifier.height(36.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "清空已完成",
                                    tint = deskColors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "清空已完成",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.textSecondary
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("添加任务", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. 任务列表
                if (displayedTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = null,
                                tint = deskColors.secondaryAccent.copy(alpha = 0.75f),
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (currentTab == FullPlannerTab.ACTIVE) {
                                    "今日暂无进行中的学习任务"
                                } else {
                                    "还没有已完成的任务记录"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = deskColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (currentTab == FullPlannerTab.ACTIVE) {
                                    "点击右上角「+ 添加任务」拆解今日学习目标，绑定番茄钟专注推进"
                                } else {
                                    "勾选完成任务后，成就记录将自动归档到这里"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(displayedTasks, key = { it.id }) { task ->
                            FullPlannerTaskRow(
                                task = task,
                                isActiveFocus = !task.isCompleted && task.id == activeFocusTask?.id,
                                onToggleCompleted = { onToggleTaskCompleted(task) },
                                onFocusAndOpenSpace = { onFocusTaskAndOpenSpace(task.id) },
                                onEdit = { editingTask = task }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlannerTaskEditorDialog(
            existingTask = null,
            onSave = { title, tag, est ->
                onAddTask(title, tag, est)
                showCreateDialog = false
            },
            onDelete = null,
            onDismiss = { showCreateDialog = false }
        )
    }

    val editTarget = editingTask
    if (editTarget != null) {
        PlannerTaskEditorDialog(
            existingTask = editTarget,
            onSave = { title, tag, est ->
                onUpdateTask(
                    editTarget.copy(
                        title = title,
                        subjectTag = tag,
                        estimatedPomodoros = est
                    )
                )
                editingTask = null
            },
            onDelete = {
                onDeleteTask(editTarget.id)
                editingTask = null
            },
            onDismiss = { editingTask = null }
        )
    }
}

/**
 * 顶栏「待办速览」触发的轻量浮层：不离开专注空间即可快速勾选、新增或一键聚焦任务。
 */
@Composable
fun QuickPlannerOverlay(
    activeTasks: List<StudyTask>,
    activeFocusTaskId: Long?,
    onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    onToggleTaskCompleted: (StudyTask) -> Unit,
    onFocusTaskAndOpenSpace: (Long) -> Unit,
    onOpenFullPlanner: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(deskColors.backgroundFallback.copy(alpha = 0.34f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(top = 70.dp, end = 24.dp, bottom = 24.dp, start = 24.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        FrostedGlassSurface(
            modifier = Modifier
                .widthIn(min = 360.dp, max = 460.dp)
                .heightIn(max = 500.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(22.dp),
            tintColor = deskColors.surfaceCardElevated.copy(alpha = 0.78f),
            fallbackColor = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            blurRadius = 22.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Checklist,
                        contentDescription = null,
                        tint = deskColors.secondaryAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "待办速览 (${activeTasks.size})",
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = deskColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        color = deskColors.primaryAccent.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "添加任务",
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "新增",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.primaryAccent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.65f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭待办速览",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))
                Spacer(modifier = Modifier.height(10.dp))

                if (activeTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无进行中的待办，点击「+ 新增」快速记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeTasks, key = { it.id }) { task ->
                            val isActive = task.id == activeFocusTaskId
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) {
                                    deskColors.primaryAccent.copy(alpha = 0.13f)
                                } else {
                                    deskColors.surfaceCard
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) deskColors.primaryAccent.copy(alpha = 0.5f) else deskColors.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(21.dp)
                                            .clip(CircleShape)
                                            .background(deskColors.trackInactive.copy(alpha = 0.85f))
                                            .clickable { onToggleTaskCompleted(task) },
                                        contentAlignment = Alignment.Center
                                    ) {}

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = deskColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                if (!task.subjectTag.isNullOrBlank()) {
                                                    append(task.subjectTag)
                                                    append(" · ")
                                                }
                                                append("🍅 ${task.completedPomodoros}/${task.estimatedPomodoros}")
                                            },
                                            style = TabularNumberTextStyle.copy(
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize
                                            ),
                                            color = deskColors.textSecondary
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Surface(
                                        onClick = { onFocusTaskAndOpenSpace(task.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isActive) {
                                            deskColors.primaryAccent
                                        } else {
                                            deskColors.primaryAccent.copy(alpha = 0.16f)
                                        }
                                    ) {
                                        Text(
                                            text = if (isActive) "专注中" else "专注",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) deskColors.onPrimaryAccent else deskColors.primaryAccent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onOpenFullPlanner) {
                        Text(
                            text = "打开完整待办计划",
                            style = MaterialTheme.typography.labelLarge,
                            color = deskColors.primaryAccent
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlannerTaskEditorDialog(
            existingTask = null,
            onSave = { title, tag, est ->
                onAddTask(title, tag, est)
                showCreateDialog = false
            },
            onDelete = null,
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
private fun TodayFocusSummaryBanner(
    todayStats: TodayFocusStats,
    activeCount: Int,
    completedCount: Int,
    activeFocusTask: StudyTask?,
    onClearActiveFocus: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SummaryMetricBlock(
                label = "今日专注轮数",
                value = "${todayStats.completedPomodoros} 轮",
                accent = deskColors.primaryAccent
            )
            SummaryMetricBlock(
                label = "专注总时长",
                value = "${todayStats.totalFocusMinutes} 分钟",
                accent = deskColors.primaryAccent
            )
            SummaryMetricBlock(
                label = "任务进度",
                value = "$completedCount / ${activeCount + completedCount}",
                accent = deskColors.secondaryAccent
            )

            Spacer(modifier = Modifier.weight(1f))

            if (activeFocusTask != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.primaryAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.42f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = null,
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "当前：${activeFocusTask.title}",
                            style = MaterialTheme.typography.labelMedium,
                            color = deskColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 180.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "取消绑定",
                            tint = deskColors.textSecondary,
                            modifier = Modifier
                                .size(15.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onClearActiveFocus)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricBlock(
    label: String,
    value: String,
    accent: Color
) {
    val deskColors = CozyDeskTheme.colors
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = deskColors.textSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TabularNumberTextStyle.copy(
                fontSize = MaterialTheme.typography.titleMedium.fontSize
            ),
            color = accent
        )
    }
}

@Composable
private fun PlannerSegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
        shadowElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                ),
                color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullPlannerTaskRow(
    task: StudyTask,
    isActiveFocus: Boolean,
    onToggleCompleted: () -> Unit,
    onFocusAndOpenSpace: () -> Unit,
    onEdit: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val contentAlpha by animateFloatAsState(
        targetValue = if (task.isCompleted) 0.56f else 1f,
        animationSpec = tween(240),
        label = "fullTaskAlpha_${task.id}"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .combinedClickable(
                onClick = onEdit,
                onLongClick = onEdit
            ),
        shape = RoundedCornerShape(15.dp),
        color = if (isActiveFocus) {
            deskColors.surfaceCardElevated
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.58f)
        },
        border = BorderStroke(
            1.dp,
            if (isActiveFocus) deskColors.primaryAccent.copy(alpha = 0.65f) else deskColors.cardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 完成复选圆圈
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (task.isCompleted) deskColors.secondaryAccent
                        else deskColors.trackInactive.copy(alpha = 0.85f)
                    )
                    .clickable(onClick = onToggleCompleted),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已完成",
                        tint = deskColors.onPrimaryAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.isCompleted) deskColors.textSecondary else deskColors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!task.subjectTag.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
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
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "🍅 ${task.completedPomodoros}/${task.estimatedPomodoros}",
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                        ),
                        color = if (isActiveFocus) deskColors.primaryAccent else deskColors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            if (!task.isCompleted) {
                Surface(
                    onClick = onFocusAndOpenSpace,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isActiveFocus) {
                        deskColors.primaryAccent
                    } else {
                        deskColors.primaryAccent.copy(alpha = 0.16f)
                    },
                    border = if (isActiveFocus) {
                        null
                    } else {
                        BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.42f))
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = null,
                            tint = if (isActiveFocus) deskColors.onPrimaryAccent else deskColors.primaryAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isActiveFocus) "进入专注" else "设为当前专注",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActiveFocus) deskColors.onPrimaryAccent else deskColors.primaryAccent
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Surface(
                onClick = onEdit,
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.55f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑任务",
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannerTaskEditorDialog(
    existingTask: StudyTask?,
    onSave: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    var title by remember(existingTask) { mutableStateOf(existingTask?.title ?: "") }
    var subjectTag by remember(existingTask) { mutableStateOf(existingTask?.subjectTag ?: "") }
    var estimated by remember(existingTask) { mutableIntStateOf(existingTask?.estimatedPomodoros ?: 2) }

    Dialog(onDismissRequest = onDismiss) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier.width(420.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = if (existingTask == null) "新建学习任务" else "编辑学习任务",
                    style = MaterialTheme.typography.titleLarge,
                    color = deskColors.textPrimary
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("任务名称") },
                    placeholder = { Text("例如：高数线代错题整理 / 精读真题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = deskColors.primaryAccent,
                        unfocusedBorderColor = deskColors.cardBorder,
                        focusedLabelColor = deskColors.primaryAccent,
                        unfocusedLabelColor = deskColors.textSecondary,
                        focusedTextColor = deskColors.textPrimary,
                        unfocusedTextColor = deskColors.textPrimary,
                        cursorColor = deskColors.primaryAccent
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "科目标签（可选）",
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PlannerQuickSubjectTags.forEach { preset ->
                        val selected = subjectTag == preset
                        Surface(
                            onClick = { subjectTag = if (selected) "" else preset },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                deskColors.primaryAccent.copy(alpha = 0.20f)
                            } else {
                                deskColors.surfaceCard
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) deskColors.primaryAccent else deskColors.cardBorder
                            )
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = subjectTag,
                    onValueChange = { subjectTag = it.take(12) },
                    label = { Text("或输入自定义标签") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = deskColors.primaryAccent,
                        unfocusedBorderColor = deskColors.cardBorder,
                        focusedLabelColor = deskColors.primaryAccent,
                        unfocusedLabelColor = deskColors.textSecondary,
                        focusedTextColor = deskColors.textPrimary,
                        unfocusedTextColor = deskColors.textPrimary,
                        cursorColor = deskColors.primaryAccent
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.surfaceCard,
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "预估番茄数",
                            style = MaterialTheme.typography.bodyMedium,
                            color = deskColors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )

                        Surface(
                            onClick = { estimated = (estimated - 1).coerceAtLeast(1) },
                            enabled = estimated > 1,
                            modifier = Modifier.size(30.dp),
                            shape = CircleShape,
                            color = deskColors.trackInactive
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "减少番茄数",
                                    tint = deskColors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = "🍅 $estimated",
                            style = TabularNumberTextStyle,
                            color = deskColors.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        Surface(
                            onClick = { estimated = (estimated + 1).coerceAtMost(8) },
                            enabled = estimated < 8,
                            modifier = Modifier.size(30.dp),
                            shape = CircleShape,
                            color = deskColors.trackInactive
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "增加番茄数",
                                    tint = deskColors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onDelete != null) {
                        TextButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("删除", color = deskColors.textSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    TextButton(onClick = onDismiss) {
                        Text("取消", color = deskColors.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(title.trim(), subjectTag.trim().ifBlank { null }, estimated) },
                        enabled = title.trim().isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Text("保存")
                    }
                }
            }
        }
    }
}
