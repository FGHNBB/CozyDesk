package com.cozydesk.app.ui.workspace.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.StudyTaskPreview
import com.cozydesk.app.ui.components.DeskCardContainer
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 计划任务卡片（Phase 1 静态交互占位，Phase 2 接入 Room 持久化与番茄联动）。
 */
@Composable
fun PlannerCard(
    tasks: List<StudyTaskPreview>,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleTaskCompleted: (String) -> Unit,
    onSelectActiveTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val remainingCount = tasks.count { !it.isCompleted }
    val completedCount = tasks.count { it.isCompleted }

    DeskCardContainer(
        title = "今日计划",
        icon = Icons.Rounded.Checklist,
        collapsedSummary = if (remainingCount > 0) "$remainingCount 项待办" else "全部完成",
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded,
        accentColor = deskColors.secondaryAccent,
        headerAction = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = deskColors.trackInactive.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "$completedCount/${tasks.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                tasks.forEach { task ->
                    StudyTaskRow(
                        task = task,
                        onToggleCompleted = { onToggleTaskCompleted(task.id) },
                        onSelectFocus = { onSelectActiveTask(task.id) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 底部新增任务占位条（Phase 2 接入真实弹窗录入与持久化）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                shape = RoundedCornerShape(12.dp),
                color = deskColors.trackInactive.copy(alpha = 0.48f),
                border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "新建学习任务 · Phase 2 接入持久化",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyTaskRow(
    task: StudyTaskPreview,
    onToggleCompleted: () -> Unit,
    onSelectFocus: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val rowBg = if (task.isActiveFocus && !task.isCompleted) {
        deskColors.surfaceCardElevated
    } else {
        deskColors.surfaceCard.copy(alpha = 0.55f)
    }
    val borderColor = if (task.isActiveFocus && !task.isCompleted) {
        deskColors.primaryAccent.copy(alpha = 0.55f)
    } else {
        deskColors.cardBorder.copy(alpha = 0.65f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelectFocus),
        shape = RoundedCornerShape(12.dp),
        color = rowBg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 圆形完成勾选框
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (task.isCompleted) deskColors.secondaryAccent
                        else deskColors.trackInactive.copy(alpha = 0.75f)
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

            Column(modifier = Modifier.weight(1f)) {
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (task.isActiveFocus && !task.isCompleted) {
                            deskColors.primaryAccent.copy(alpha = 0.16f)
                        } else {
                            deskColors.trackInactive.copy(alpha = 0.65f)
                        }
                    ) {
                        Text(
                            text = if (task.isActiveFocus && !task.isCompleted) "当前专注 · ${task.tag}" else task.tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (task.isActiveFocus && !task.isCompleted) {
                                deskColors.primaryAccent
                            } else {
                                deskColors.textSecondary
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Text(
                        text = "${task.completedPomodoros}/${task.estimatedPomodoros} 番茄",
                        style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = deskColors.textSecondary
                    )
                }
            }
        }
    }
}
