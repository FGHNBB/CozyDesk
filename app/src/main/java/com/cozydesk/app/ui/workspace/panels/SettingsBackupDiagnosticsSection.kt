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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.data.repository.AutoBackupPolicy
import com.cozydesk.app.data.repository.PendingNoteConflictMerge
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.components.DeskDialog
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.workspace.coordinator.InsightsBackupActions
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsBackupRestoreSection(
    preferences: UserPreferences,
    isBackupBusy: Boolean,
    backupStatusMessage: String?,
    pendingNoteConflictMerge: PendingNoteConflictMerge?,
    insightsBackupActions: InsightsBackupActions
) {
    val deskColors = CozyDeskTheme.colors
    var showRestoreDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Backup,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "数据备份与恢复",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.primaryAccent
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "导出与恢复本地 JSON 备份，包含学习任务、专注记录、签到心得及非敏感偏好设置。安全说明：备份文件绝不包含网易云 Cookie、账号凭证、本地壁纸路径或文件夹授权隐私。",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )

                if (!backupStatusMessage.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = deskColors.secondaryAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, deskColors.secondaryAccent.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = backupStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = insightsBackupActions.onExportBackupJson,
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        if (isBackupBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = deskColors.onPrimaryAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Backup,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导出 JSON 备份", style = MaterialTheme.typography.labelLarge)
                    }

                    Surface(
                        onClick = { showRestoreDialog = true },
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.surfaceCard,
                        border = BorderStroke(1.dp, deskColors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestorePage,
                                contentDescription = null,
                                tint = deskColors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "从 JSON 导入恢复",
                                style = MaterialTheme.typography.labelLarge,
                                color = deskColors.textPrimary
                            )
                        }
                    }
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // PRD #8: 自动静默本地备份
                SettingsSwitchRow(
                    label = "自动静默本地备份",
                    subtitle = "在应用启动、每日签到及专注轮次完成后自动覆盖写入当日脱敏 JSON，不弹窗打扰",
                    checked = preferences.autoBackupEnabled,
                    onCheckedChange = insightsBackupActions.onSetAutoBackupEnabled
                )

                val folderLabel = preferences.autoBackupFolderName
                    ?.takeIf { it.isNotBlank() }
                    ?: "尚未选择备份文件夹"

                DeskSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.72f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "自动备份目录",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.textSecondary
                                )
                                Text(
                                    text = folderLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = deskColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            DeskSurface(
                                onClick = insightsBackupActions.onPickAutoBackupFolder,
                                shape = RoundedCornerShape(10.dp),
                                color = deskColors.surfaceCardElevated,
                                border = BorderStroke(1.dp, deskColors.cardBorder)
                            ) {
                                Text(
                                    text = if (preferences.autoBackupFolderUri.isNullOrBlank()) {
                                        "选择文件夹"
                                    } else {
                                        "更换文件夹"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "滚动保留份数（仅清理自动备份）",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutoBackupPolicy.ALLOWED_RETENTION_COUNTS.forEach { count ->
                                    val selected = preferences.autoBackupRetentionCount == count
                                    DeskSurface(
                                        onClick = {
                                            insightsBackupActions.onSetAutoBackupRetentionCount(count)
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (selected) {
                                            deskColors.primaryAccent.copy(alpha = 0.16f)
                                        } else {
                                            deskColors.surfaceCardElevated.copy(alpha = 0.65f)
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) deskColors.primaryAccent else deskColors.cardBorder
                                        )
                                    ) {
                                        Text(
                                            text = "${count} 份",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) deskColors.primaryAccent else deskColors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val lastSuccessAt = preferences.lastAutoBackupAtMillis
                        if (lastSuccessAt != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "上次自动备份：${formatAutoBackupTimestamp(lastSuccessAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = deskColors.textSecondary
                                )
                                if (preferences.autoBackupEnabled && !preferences.autoBackupFolderUri.isNullOrBlank()) {
                                    DeskSurface(
                                        onClick = insightsBackupActions.onTriggerManualAutoBackup,
                                        shape = RoundedCornerShape(8.dp),
                                        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, deskColors.cardBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = null,
                                                tint = deskColors.primaryAccent,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "立即备份",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = deskColors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (preferences.autoBackupEnabled && !preferences.autoBackupFolderUri.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "已就绪，将在下次启动、签到或专注完成时静默备份",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = deskColors.textSecondary
                                )
                                DeskSurface(
                                    onClick = insightsBackupActions.onTriggerManualAutoBackup,
                                    shape = RoundedCornerShape(8.dp),
                                    color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, deskColors.cardBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = null,
                                            tint = deskColors.primaryAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "立即备份",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = deskColors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        // 非侵入式错误/缺失目录提示（绝不弹错误弹窗）
                        val nonIntrusiveHint = preferences.lastAutoBackupError?.takeIf { it.isNotBlank() }
                            ?: if (preferences.autoBackupEnabled && preferences.autoBackupFolderUri.isNullOrBlank()) {
                                "已开启自动静默备份，请选择一个本地文件夹用于存放每日备份。"
                            } else {
                                null
                            }
                        if (nonIntrusiveHint != null) {
                            DeskSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = deskColors.primaryAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.38f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = nonIntrusiveHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = deskColors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeskSurface(
                                        onClick = insightsBackupActions.onPickAutoBackupFolder,
                                        shape = RoundedCornerShape(8.dp),
                                        color = deskColors.primaryAccent,
                                        contentColor = deskColors.onPrimaryAccent
                                    ) {
                                        Text(
                                            text = "重新选择文件夹",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = deskColors.onPrimaryAccent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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

    if (showRestoreDialog) {
        BackupRestoreConfirmDialog(
            onConfirm = { mode ->
                showRestoreDialog = false
                insightsBackupActions.onImportBackupJson(mode)
            },
            onDismiss = { showRestoreDialog = false }
        )
    }

    if (pendingNoteConflictMerge != null && pendingNoteConflictMerge.conflicts.isNotEmpty()) {
        NoteConflictResolutionDialog(
            conflicts = pendingNoteConflictMerge.conflicts,
            onConfirm = insightsBackupActions.onResolveNoteConflicts,
            onDismiss = insightsBackupActions.onDismissNoteConflicts
        )
    }
}

private val AUTO_BACKUP_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatAutoBackupTimestamp(millis: Long): String {
    return runCatching {
        Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .format(AUTO_BACKUP_TIME_FORMATTER)
    }.getOrDefault("")
}

@Composable
private fun BackupRestoreConfirmDialog(
    onConfirm: (BackupRestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    var selectedMode by remember { mutableStateOf(BackupRestoreMode.MERGE_DEDUPLICATE) }

    DeskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 320.dp, max = 440.dp),
        color = deskColors.surfaceCardElevated,
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "选择备份恢复方式",
                    style = MaterialTheme.typography.titleLarge,
                    color = deskColors.textPrimary
                )
                Text(
                    text = "确认恢复策略后，将打开系统文件选择器以选取备份 JSON 文件。网易云账号与本地音乐目录授权不受影响。",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BackupRestoreMode.entries.forEach { mode ->
                        val selected = selectedMode == mode
                        Surface(
                            onClick = { selectedMode = mode },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                deskColors.primaryAccent.copy(alpha = 0.14f)
                            } else {
                                deskColors.surfaceCard.copy(alpha = 0.7f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) deskColors.primaryAccent else deskColors.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp),
                                    shape = CircleShape,
                                    color = if (selected) deskColors.primaryAccent else Color.Transparent,
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (selected) deskColors.primaryAccent else deskColors.textSecondary.copy(alpha = 0.6f)
                                    )
                                ) {
                                    if (selected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Surface(
                                                modifier = Modifier.size(6.dp),
                                                shape = CircleShape,
                                                color = deskColors.onPrimaryAccent
                                            ) {}
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = deskColors.textPrimary
                                    )
                                    Text(
                                        text = mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = deskColors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedMode == BackupRestoreMode.REPLACE_ALL) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = deskColors.primaryAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = "提示：「覆盖恢复」会先清空现有任务、专注历史与打卡记录，建议提前导出当前备份。",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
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
                        onClick = { onConfirm(selectedMode) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Text("选择备份文件", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDiagnosticsSection(
    insightsBackupActions: InsightsBackupActions
) {
    val deskColors = CozyDeskTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.BugReport,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "问题反馈与诊断",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.primaryAccent
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "诊断报告仅包含版本、系统与窗口尺寸等环境参数，已自动脱敏（不含网易云 Cookie、歌单隐私或壁纸本地路径）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = insightsBackupActions.onCopyDiagnostics,
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.surfaceCard,
                        border = BorderStroke(1.dp, deskColors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = deskColors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "复制脱敏诊断信息",
                                style = MaterialTheme.typography.labelLarge,
                                color = deskColors.textPrimary
                            )
                        }
                    }

                    Button(
                        onClick = insightsBackupActions.onOpenGitHubBugIssue,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("一键打开 GitHub 提 Bug Issue", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
