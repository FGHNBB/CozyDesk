package com.cozydesk.app.ui.workspace.cards

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.cozydesk.app.ui.components.DeskCardContainer
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

private enum class PlannerTab {
    ACTIVE,
    COMPLETED
}

private val QuickSubjectTags = listOf("数学", "英语", "专业课", "刷题", "阅读", "写作")

/**
 * 计划任务卡片（Phase 2 完整 Room 持久化与番茄钟联动）：
 * - 顶部页签：进行中 (N) / 已完成 (M) + 右侧添加任务按钮（已完成页支持一键清空）
 * - 支持新建/编辑/删除弹窗、勾选删除线平滑过渡、一键设为“当前专注任务”
 */
@Composable
fun PlannerCard(
    activeTasks: List<StudyTask>,
    completedTasks: List<StudyTask>,
    activeFocusTaskId: Long?,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAddTask: (title: String, subjectTag: String?, estimatedPomodoros: Int) -> Unit,
    onUpdateTask: (StudyTask) -> Unit,
    onToggleTaskCompleted: (StudyTask) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompletedTasks: () -> Unit,
    onSelectActiveTask: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var currentTab by remember { mutableStateOf(PlannerTab.ACTIVE) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<StudyTask?>(null) }

    val displayedTasks = if (currentTab == PlannerTab.ACTIVE) activeTasks else completedTasks

    DeskCardContainer(
        title = "今日计划",
        icon = Icons.Rounded.Checklist,
        collapsedSummary = if (activeTasks.isNotEmpty()) "${activeTasks.size} 项进行中" else "全部完成",
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded,
        accentColor = deskColors.secondaryAccent,
        headerAction = {
            Surface(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(10.dp),
                color = deskColors.primaryAccent.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                        text = "添加",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.primaryAccent
                    )
                }
            }
        },
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部页签行：进行中 (N) / 已完成 (M) + 清空已完成
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.68f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PlannerTabButton(
                            label = "进行中 (${activeTasks.size})",
                            selected = currentTab == PlannerTab.ACTIVE,
                            onClick = { currentTab = PlannerTab.ACTIVE },
                            modifier = Modifier.weight(1f)
                        )
                        PlannerTabButton(
                            label = "已完成 (${completedTasks.size})",
                            selected = currentTab == PlannerTab.COMPLETED,
                            onClick = { currentTab = PlannerTab.COMPLETED },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (currentTab == PlannerTab.COMPLETED && completedTasks.isNotEmpty()) {
                    Surface(
                        onClick = onClearCompletedTasks,
                        modifier = Modifier.height(32.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "清空已完成",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "清空",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.textSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayedTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (currentTab == PlannerTab.ACTIVE) {
                                "暂无进行中的学习任务"
                            } else {
                                "还没有已完成的任务"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = deskColors.textSecondary
                        )
                        if (currentTab == PlannerTab.ACTIVE) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "点击右上角「+ 添加」开始规划今日专注目标",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = displayedTasks,
                        key = { it.id }
                    ) { task ->
                        StudyTaskItemRow(
                            task = task,
                            isActiveFocus = !task.isCompleted && task.id == activeFocusTaskId,
                            onToggleCompleted = { onToggleTaskCompleted(task) },
                            onSelectActiveFocus = { onSelectActiveTask(task.id) },
                            onEdit = { editingTask = task }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        TaskEditorDialog(
            existingTask = null,
            onSave = { title, tag, est ->
                onAddTask(title, tag, est)
                showCreateDialog = false
            },
            onDelete = null,
            onDismiss = { showCreateDialog = false }
        )
    }

    val taskToEdit = editingTask
    if (taskToEdit != null) {
        TaskEditorDialog(
            existingTask = taskToEdit,
            onSave = { title, tag, est ->
                onUpdateTask(
                    taskToEdit.copy(
                        title = title,
                        subjectTag = tag,
                        estimatedPomodoros = est
                    )
                )
                editingTask = null
            },
            onDelete = {
                onDeleteTask(taskToEdit.id)
                editingTask = null
            },
            onDismiss = { editingTask = null }
        )
    }
}

@Composable
private fun PlannerTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudyTaskItemRow(
    task: StudyTask,
    isActiveFocus: Boolean,
    onToggleCompleted: () -> Unit,
    onSelectActiveFocus: () -> Unit,
    onEdit: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val contentAlpha by animateFloatAsState(
        targetValue = if (task.isCompleted) 0.56f else 1f,
        animationSpec = tween(240),
        label = "taskAlpha_${task.id}"
    )

    val rowBg = if (isActiveFocus) {
        deskColors.surfaceCardElevated
    } else {
        deskColors.surfaceCard.copy(alpha = 0.55f)
    }
    val borderColor = if (isActiveFocus) {
        deskColors.primaryAccent.copy(alpha = 0.72f)
    } else {
        deskColors.cardBorder.copy(alpha = 0.65f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onEdit,
                onLongClick = onEdit
            ),
        shape = RoundedCornerShape(12.dp),
        color = rowBg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧圆形完成复选框
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (task.isCompleted) deskColors.secondaryAccent
                        else deskColors.trackInactive.copy(alpha = 0.8f)
                    )
                    .clickable(onClick = onToggleCompleted),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已完成",
                        tint = deskColors.onPrimaryAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // 中间任务名 + 科目标签 + 番茄进度
            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.isCompleted) deskColors.textSecondary else deskColors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tagText = task.subjectTag
                    if (!tagText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isActiveFocus) {
                                deskColors.primaryAccent.copy(alpha = 0.16f)
                            } else {
                                deskColors.trackInactive.copy(alpha = 0.72f)
                            }
                        ) {
                            Text(
                                text = tagText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActiveFocus) deskColors.primaryAccent else deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "🍅 ${task.completedPomodoros}/${task.estimatedPomodoros}",
                        style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = if (isActiveFocus) deskColors.primaryAccent else deskColors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // 右侧操作按钮：设为当前专注（高亮激活态）+ 编辑
            if (!task.isCompleted) {
                Surface(
                    onClick = onSelectActiveFocus,
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = if (isActiveFocus) {
                        deskColors.primaryAccent.copy(alpha = 0.22f)
                    } else {
                        deskColors.trackInactive.copy(alpha = 0.50f)
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = if (isActiveFocus) "取消当前专注" else "设为当前专注",
                            tint = if (isActiveFocus) deskColors.primaryAccent else deskColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            Surface(
                onClick = onEdit,
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = Color.Transparent
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑任务",
                        tint = deskColors.textSecondary.copy(alpha = 0.75f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskEditorDialog(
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
        Surface(
            modifier = Modifier.width(420.dp),
            shape = RoundedCornerShape(20.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 6.dp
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
                    QuickSubjectTags.forEach { preset ->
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

                // 预估番茄数步进器 (1–8)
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
                        onClick = { onSave(title, subjectTag.ifBlank { null }, estimated) },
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
