package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cozydesk.app.data.repository.NoteConflictChoice
import com.cozydesk.app.data.repository.QuickNoteConflict
import com.cozydesk.app.data.repository.QuickNoteConflictResolution
import com.cozydesk.app.ui.components.DeskDialog
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class EditableConflictDraft(
    val choice: NoteConflictChoice,
    val text: String,
    val convertedToTask: Boolean
)

/**
 * 合并恢复时的灵感便签冲突解决对话框（PRD Decision #9）：
 * - 使用 [DeskDialog]（自动配对窗口圆角模糊 + 零阴影 `DeskSurface`）；
 * - 逐条对比「本地便签」与「备份便签」，支持一键选择「保留本地」/「保留备份」；
 * - 支持在最终输入框中直接即时编辑合并后的便签内容，确认后原子落库。
 */
@Composable
internal fun NoteConflictResolutionDialog(
    conflicts: List<QuickNoteConflict>,
    onConfirm: (List<QuickNoteConflictResolution>) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val drafts = remember(conflicts) {
        mutableStateMapOf<String, EditableConflictDraft>().apply {
            conflicts.forEach { conflict ->
                val defaultChoice = conflict.defaultChoice
                val initialText = if (defaultChoice == NoteConflictChoice.KEEP_BACKUP) {
                    conflict.backupContent
                } else {
                    conflict.localContent
                }
                val initialConverted = if (defaultChoice == NoteConflictChoice.KEEP_BACKUP) {
                    conflict.backupConvertedToTask
                } else {
                    conflict.localConvertedToTask
                }
                put(
                    conflict.conflictKey,
                    EditableConflictDraft(
                        choice = defaultChoice,
                        text = initialText,
                        convertedToTask = initialConverted
                    )
                )
            }
        }
    }

    val canConfirm = conflicts.all { conflict ->
        drafts[conflict.conflictKey]?.text?.trim()?.isNotEmpty() == true
    }

    DeskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 360.dp, max = 560.dp),
        color = deskColors.surfaceCardElevated,
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "解决便签合并冲突（${conflicts.size} 条）",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "可选择保留本地或备份，也可直接在下方编辑最终内容后再确认合并。",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                conflicts.forEachIndexed { index, conflict ->
                    val draft = drafts[conflict.conflictKey] ?: EditableConflictDraft(
                        choice = conflict.defaultChoice,
                        text = conflict.localContent,
                        convertedToTask = conflict.localConvertedToTask
                    )
                    NoteConflictItemCard(
                        index = index + 1,
                        conflict = conflict,
                        draft = draft,
                        onSelectLocal = {
                            drafts[conflict.conflictKey] = EditableConflictDraft(
                                choice = NoteConflictChoice.KEEP_LOCAL,
                                text = conflict.localContent,
                                convertedToTask = conflict.localConvertedToTask
                            )
                        },
                        onSelectBackup = {
                            drafts[conflict.conflictKey] = EditableConflictDraft(
                                choice = NoteConflictChoice.KEEP_BACKUP,
                                text = conflict.backupContent,
                                convertedToTask = conflict.backupConvertedToTask
                            )
                        },
                        onEditText = { newText ->
                            val resolvedChoice = when {
                                newText == conflict.localContent &&
                                    draft.convertedToTask == conflict.localConvertedToTask ->
                                    NoteConflictChoice.KEEP_LOCAL
                                newText == conflict.backupContent &&
                                    draft.convertedToTask == conflict.backupConvertedToTask ->
                                    NoteConflictChoice.KEEP_BACKUP
                                else -> NoteConflictChoice.CUSTOM_EDITED
                            }
                            drafts[conflict.conflictKey] = draft.copy(
                                choice = resolvedChoice,
                                text = newText
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("取消", color = deskColors.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val nowMs = System.currentTimeMillis()
                        val resolutions = conflicts.map { conflict ->
                            val draft = drafts[conflict.conflictKey]
                            val finalChoice = draft?.choice ?: conflict.defaultChoice
                            val finalContent = draft?.text?.trim()?.ifEmpty { conflict.localContent }
                                ?: conflict.localContent
                            val finalConverted = draft?.convertedToTask ?: conflict.localConvertedToTask
                            QuickNoteConflictResolution(
                                conflictKey = conflict.conflictKey,
                                localNoteId = conflict.localNoteId,
                                choice = finalChoice,
                                resolvedContent = finalContent,
                                resolvedConvertedToTask = finalConverted,
                                resolvedUpdatedAt = nowMs
                            )
                        }
                        onConfirm(resolutions)
                    },
                    enabled = canConfirm,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = deskColors.primaryAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Text("确认并完成合并", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun NoteConflictItemCard(
    index: Int,
    conflict: QuickNoteConflict,
    draft: EditableConflictDraft,
    onSelectLocal: () -> Unit,
    onSelectBackup: () -> Unit,
    onEditText: (String) -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    DeskSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCard.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "冲突便签 #$index",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = deskColors.textPrimary
                )
                val badgeText = when (draft.choice) {
                    NoteConflictChoice.KEEP_LOCAL -> "当前：保留本地"
                    NoteConflictChoice.KEEP_BACKUP -> "当前：保留备份"
                    NoteConflictChoice.CUSTOM_EDITED -> "当前：已手动编辑"
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.primaryAccent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConflictCandidateBox(
                    title = "本地便签",
                    timestamp = conflict.localUpdatedAt,
                    content = conflict.localContent,
                    converted = conflict.localConvertedToTask,
                    selected = draft.choice == NoteConflictChoice.KEEP_LOCAL,
                    onClick = onSelectLocal,
                    modifier = Modifier.weight(1f)
                )
                ConflictCandidateBox(
                    title = "备份便签",
                    timestamp = conflict.backupUpdatedAt,
                    content = conflict.backupContent,
                    converted = conflict.backupConvertedToTask,
                    selected = draft.choice == NoteConflictChoice.KEEP_BACKUP,
                    onClick = onSelectBackup,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskSurface(
                    onClick = onSelectLocal,
                    shape = RoundedCornerShape(10.dp),
                    color = if (draft.choice == NoteConflictChoice.KEEP_LOCAL) {
                        deskColors.primaryAccent.copy(alpha = 0.16f)
                    } else {
                        deskColors.surfaceCardElevated.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        width = if (draft.choice == NoteConflictChoice.KEEP_LOCAL) 1.5.dp else 1.dp,
                        color = if (draft.choice == NoteConflictChoice.KEEP_LOCAL) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.cardBorder
                        }
                    )
                ) {
                    Text(
                        text = "保留本地",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (draft.choice == NoteConflictChoice.KEEP_LOCAL) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.textPrimary
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                DeskSurface(
                    onClick = onSelectBackup,
                    shape = RoundedCornerShape(10.dp),
                    color = if (draft.choice == NoteConflictChoice.KEEP_BACKUP) {
                        deskColors.primaryAccent.copy(alpha = 0.16f)
                    } else {
                        deskColors.surfaceCardElevated.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        width = if (draft.choice == NoteConflictChoice.KEEP_BACKUP) 1.5.dp else 1.dp,
                        color = if (draft.choice == NoteConflictChoice.KEEP_BACKUP) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.cardBorder
                        }
                    )
                ) {
                    Text(
                        text = "保留备份",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (draft.choice == NoteConflictChoice.KEEP_BACKUP) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.textPrimary
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            OutlinedTextField(
                value = draft.text,
                onValueChange = onEditText,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("最终保存内容（可直接编辑）") },
                minLines = 2,
                maxLines = 4,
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
        }
    }
}

@Composable
private fun ConflictCandidateBox(
    title: String,
    timestamp: Long,
    content: String,
    converted: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    DeskSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            deskColors.primaryAccent.copy(alpha = 0.12f)
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) deskColors.primaryAccent else deskColors.cardBorder.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) deskColors.primaryAccent else deskColors.textPrimary
                )
                if (converted) {
                    Text(
                        text = "已转待办",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.secondaryAccent
                    )
                }
            }
            if (timestamp > 0L) {
                Text(
                    text = formatConflictTimestamp(timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
            }
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textPrimary
            )
        }
    }
}

private val CONFLICT_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatConflictTimestamp(millis: Long): String {
    return runCatching {
        Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .format(CONFLICT_TIME_FORMATTER)
    }.getOrDefault("")
}
