package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.CountdownCalculator
import com.cozydesk.app.domain.model.CountdownEvent
import com.cozydesk.app.ui.components.DeskDialog
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val SUGGESTED_COUNTDOWN_TAGS = listOf("考试", "论文", "答辩", "DDL")
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年MM月dd日")

/**
 * 备考 / 重要节点倒数日管理弹窗（经 [DeskDialog] 渲染圆角窗后高斯模糊与零阴影）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CountdownManagerDialog(
    events: List<CountdownEvent>,
    todayEpochDay: Long,
    onAddEvent: (title: String, targetEpochDay: Long, tag: String?, isFocus: Boolean) -> Unit,
    onUpdateEvent: (CountdownEvent) -> Unit,
    onDeleteEvent: (Long) -> Unit,
    onToggleFocus: (CountdownEvent) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val safeToday = if (todayEpochDay > 0L) todayEpochDay else LocalDate.now().toEpochDay()

    var editingEvent by remember { mutableStateOf<CountdownEvent?>(null) }
    var titleInput by remember { mutableStateOf("") }
    var tagInput by remember { mutableStateOf("") }
    var targetEpochDay by remember { mutableLongStateOf(safeToday + 30L) }
    var isFocusInput by remember { mutableStateOf(events.none { it.isFocus }) }

    fun resetForm() {
        editingEvent = null
        titleInput = ""
        tagInput = ""
        targetEpochDay = safeToday + 30L
        isFocusInput = events.none { it.isFocus }
    }

    fun startEditing(event: CountdownEvent) {
        editingEvent = event
        titleInput = event.title
        tagInput = event.tag.orEmpty()
        targetEpochDay = event.targetEpochDay
        isFocusInput = event.isFocus
    }

    fun submitForm() {
        val cleanTitle = titleInput.trim()
        if (cleanTitle.isEmpty()) return
        val cleanTag = tagInput.trim().takeIf { it.isNotEmpty() }
        val currentEditing = editingEvent
        if (currentEditing == null) {
            onAddEvent(cleanTitle, targetEpochDay, cleanTag, isFocusInput)
        } else {
            onUpdateEvent(
                currentEditing.copy(
                    title = cleanTitle,
                    targetEpochDay = targetEpochDay,
                    tag = cleanTag,
                    isFocus = isFocusInput
                )
            )
        }
        resetForm()
    }

    DeskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(0.94f)
            .heightIn(max = 640.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "备考 / 重要节点倒数日",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "星标设为焦点后将优先展示在专注空间顶部胶囊（至多 1 个焦点）",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = deskColors.textSecondary
                    )
                }
            }

            HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 新建 / 编辑表单
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingEvent == null) "新建倒数日" else "编辑倒数日",
                                style = MaterialTheme.typography.labelLarge,
                                color = deskColors.primaryAccent
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (editingEvent != null) {
                                TextButton(
                                    onClick = ::resetForm,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "取消编辑",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = deskColors.textSecondary
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            singleLine = true,
                            label = { Text("节点名称（如：考研初试、毕业论文提交）") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = deskColors.textPrimary),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = deskColors.primaryAccent,
                                unfocusedBorderColor = deskColors.cardBorder,
                                cursorColor = deskColors.primaryAccent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // 标签输入与快捷预设
                        OutlinedTextField(
                            value = tagInput,
                            onValueChange = { tagInput = it },
                            singleLine = true,
                            label = { Text("可选标签（如：考试、论文）") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = deskColors.textPrimary),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = deskColors.primaryAccent,
                                unfocusedBorderColor = deskColors.cardBorder,
                                cursorColor = deskColors.primaryAccent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SUGGESTED_COUNTDOWN_TAGS.forEach { preset ->
                                val selected = tagInput.trim() == preset
                                Surface(
                                    onClick = { tagInput = if (selected) "" else preset },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) {
                                        deskColors.primaryAccent.copy(alpha = 0.18f)
                                    } else {
                                        deskColors.trackInactive.copy(alpha = 0.55f)
                                    }
                                ) {
                                    Text(
                                        text = preset,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // 目标日期选择（步进 + 快捷天数）
                        val selectedDate = remember(targetEpochDay) { LocalDate.ofEpochDay(targetEpochDay) }
                        val daysRemaining = CountdownCalculator.daysRemaining(targetEpochDay, safeToday)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "目标日期：${selectedDate.format(DATE_FORMATTER)}",
                                    style = TabularNumberTextStyle.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = deskColors.textPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = deskColors.primaryAccent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = CountdownCalculator.formatCountdownLabel(daysRemaining),
                                        style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                                        color = deskColors.primaryAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DateAdjustChip("-1月") {
                                    targetEpochDay = selectedDate.minusMonths(1).toEpochDay()
                                }
                                DateAdjustChip("-7天") { targetEpochDay -= 7L }
                                DateAdjustChip("-1天") { targetEpochDay -= 1L }
                                DateAdjustChip("+1天") { targetEpochDay += 1L }
                                DateAdjustChip("+7天") { targetEpochDay += 7L }
                                DateAdjustChip("+1月") {
                                    targetEpochDay = selectedDate.plusMonths(1).toEpochDay()
                                }
                                DateAdjustChip("30天后") { targetEpochDay = safeToday + 30L }
                                DateAdjustChip("100天后") { targetEpochDay = safeToday + 100L }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "设为焦点倒数日",
                                style = MaterialTheme.typography.bodyMedium,
                                color = deskColors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = isFocusInput,
                                onCheckedChange = { isFocusInput = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = deskColors.onPrimaryAccent,
                                    checkedTrackColor = deskColors.primaryAccent
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = ::submitForm,
                                enabled = titleInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = deskColors.primaryAccent,
                                    contentColor = deskColors.onPrimaryAccent
                                )
                            ) {
                                Text(
                                    text = if (editingEvent == null) "添加倒数日" else "保存修改",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                // 已有倒数日列表
                if (events.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "尚未添加倒数日，填写上方表单即可创建",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        events.forEach { event ->
                            CountdownEventManagerRow(
                                event = event,
                                todayEpochDay = safeToday,
                                onToggleFocus = { onToggleFocus(event) },
                                onEdit = { startEditing(event) },
                                onDelete = {
                                    if (editingEvent?.id == event.id) {
                                        resetForm()
                                    }
                                    onDeleteEvent(event.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateAdjustChip(
    label: String,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = deskColors.trackInactive.copy(alpha = 0.62f)
    ) {
        Text(
            text = label,
            style = TabularNumberTextStyle.copy(fontSize = 11.sp),
            color = deskColors.textPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CountdownEventManagerRow(
    event: CountdownEvent,
    todayEpochDay: Long,
    onToggleFocus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val daysRemaining = CountdownCalculator.daysRemaining(event.targetEpochDay, todayEpochDay)
    val isExpired = daysRemaining < 0L
    val dateLabel = remember(event.targetEpochDay) {
        LocalDate.ofEpochDay(event.targetEpochDay).format(DATE_FORMATTER)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (event.isFocus) {
            deskColors.primaryAccent.copy(alpha = 0.12f)
        } else {
            deskColors.surfaceCard.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            1.dp,
            if (event.isFocus) {
                deskColors.primaryAccent.copy(alpha = 0.48f)
            } else {
                deskColors.cardBorder
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onToggleFocus,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (event.isFocus) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (event.isFocus) "取消焦点" else "设为焦点",
                    tint = if (event.isFocus) deskColors.primaryAccent else deskColors.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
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
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "$dateLabel · ${CountdownCalculator.formatCountdownLabel(daysRemaining)}",
                    style = TabularNumberTextStyle.copy(fontSize = 11.sp),
                    color = if (isExpired) deskColors.textSecondary else deskColors.primaryAccent
                )
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "编辑",
                    tint = deskColors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除",
                    tint = deskColors.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
