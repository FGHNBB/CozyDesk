package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.StudyTask
import com.cozydesk.app.ui.components.DialogWindowBlurEffect
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

@Composable
internal fun TaskQuickSelectDialog(
    activeTasks: List<StudyTask>,
    selectedTaskId: Long?,
    onSelectTask: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier.width(400.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "选择当前专注任务",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.65f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 自由专注选项
                val isFreeFocus = selectedTaskId == null
                Surface(
                    onClick = { onSelectTask(null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isFreeFocus) {
                        deskColors.primaryAccent.copy(alpha = 0.16f)
                    } else {
                        deskColors.surfaceCard
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isFreeFocus) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "自由专注",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isFreeFocus) deskColors.primaryAccent else deskColors.textPrimary
                            )
                            Text(
                                text = "不绑定特定待办，专注时长仍自动计入今日统计",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                        if (isFreeFocus) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已选中",
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (activeTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无进行中的待办任务，可前往「待办计划」添加",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeTasks, key = { it.id }) { task ->
                            val selected = task.id == selectedTaskId
                            Surface(
                                onClick = { onSelectTask(task.id) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    deskColors.primaryAccent.copy(alpha = 0.16f)
                                } else {
                                    deskColors.surfaceCard
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (selected) deskColors.primaryAccent else deskColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!task.subjectTag.isNullOrBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = deskColors.trackInactive.copy(alpha = 0.72f)
                                                ) {
                                                    Text(
                                                        text = task.subjectTag,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = deskColors.textSecondary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "🍅 ${task.completedPomodoros}/${task.estimatedPomodoros}",
                                                style = TabularNumberTextStyle.copy(
                                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                                ),
                                                color = deskColors.textSecondary
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已选中",
                                            tint = deskColors.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickDurationDialog(
    mode: PomodoroMode,
    initialMinutes: Int,
    onConfirm: (minutes: Int, saveAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val minVal = 1
    val maxVal = when (mode) {
        PomodoroMode.FOCUS -> 180
        PomodoroMode.SHORT_BREAK -> 60
        PomodoroMode.LONG_BREAK -> 90
        PomodoroMode.STOPWATCH -> 180
    }
    val presets = when (mode) {
        PomodoroMode.FOCUS -> listOf(15, 25, 45, 60, 90, 120)
        PomodoroMode.SHORT_BREAK -> listOf(3, 5, 10, 15)
        PomodoroMode.LONG_BREAK -> listOf(10, 15, 20, 30)
        PomodoroMode.STOPWATCH -> emptyList()
    }

    var minutes by remember(mode, initialMinutes) {
        mutableIntStateOf(initialMinutes.coerceIn(minVal, maxVal))
    }
    var saveAsDefault by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier.width(396.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "调整${mode.phaseTitle}时长",
                    style = MaterialTheme.typography.titleLarge,
                    color = deskColors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "支持 ±1 / ±5 分钟精细调节（范围 $minVal–$maxVal 分钟）",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DurationStepChip(
                        label = "-5",
                        enabled = minutes > minVal,
                        onClick = { minutes = (minutes - 5).coerceAtLeast(minVal) }
                    )
                    DurationStepChip(
                        label = "-1",
                        enabled = minutes > minVal,
                        onClick = { minutes = (minutes - 1).coerceAtLeast(minVal) }
                    )

                    Text(
                        text = "$minutes 分钟",
                        style = PomodoroTimerTextStyle.copy(fontSize = 28.sp, lineHeight = 34.sp),
                        color = deskColors.primaryAccent,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )

                    DurationStepChip(
                        label = "+1",
                        enabled = minutes < maxVal,
                        onClick = { minutes = (minutes + 1).coerceAtMost(maxVal) }
                    )
                    DurationStepChip(
                        label = "+5",
                        enabled = minutes < maxVal,
                        onClick = { minutes = (minutes + 5).coerceAtMost(maxVal) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    presets.forEach { preset ->
                        val selected = minutes == preset
                        Surface(
                            onClick = { minutes = preset },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                deskColors.primaryAccent.copy(alpha = 0.22f)
                            } else {
                                deskColors.surfaceCard
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) deskColors.primaryAccent else deskColors.cardBorder
                            )
                        ) {
                            Text(
                                text = "${preset}m",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                                ),
                                color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { saveAsDefault = !saveAsDefault }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = saveAsDefault,
                        onCheckedChange = { saveAsDefault = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = deskColors.primaryAccent,
                            uncheckedColor = deskColors.textSecondary,
                            checkmarkColor = deskColors.onPrimaryAccent
                        )
                    )
                    Text(
                        text = "同时保存为默认${mode.label}时长",
                        style = MaterialTheme.typography.bodyMedium,
                        color = deskColors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = deskColors.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(minutes, saveAsDefault) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Text("应用")
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) deskColors.trackInactive else deskColors.trackInactive.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = if (enabled) 0.9f else 0.4f))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelLarge.fontSize
                ),
                color = if (enabled) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.45f)
            )
        }
    }
}
