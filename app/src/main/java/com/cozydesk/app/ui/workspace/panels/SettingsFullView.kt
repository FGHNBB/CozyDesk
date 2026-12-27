package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 「设置」一级页面暖色半透面板：
 * 1. 番茄钟默认时长步进器（专注 / 短休 / 长休）；
 * 2. 专注结束反馈与屏幕常亮开关（提示音 / 双脉冲震动 / 常亮）；
 * 3. 本地音乐目录管理（SAF 授权目录列表、重新扫描、移除、导入文件夹/单曲）；
 * 4. 网易云自建 API 配置预留区（Phase 4）。
 */
@Composable
fun SettingsFullView(
    preferences: UserPreferences,
    musicState: MusicPlayerState,
    onUpdateFocusMinutes: (Int) -> Unit,
    onUpdateShortBreakMinutes: (Int) -> Unit,
    onUpdateLongBreakMinutes: (Int) -> Unit,
    onSetEnableSoundAlert: (Boolean) -> Unit,
    onSetEnableVibration: (Boolean) -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onImportMusicFolder: () -> Unit,
    onImportSingleMusicFiles: () -> Unit,
    onRescanFolders: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 标题头
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = CircleShape,
                        color = deskColors.primaryAccent.copy(alpha = 0.16f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "工作台设置",
                            style = MaterialTheme.typography.titleLarge,
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "所有偏好与本地歌单授权均安全保存于设备本地",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 1. 番茄钟默认时长
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "番茄钟默认时长",
                        style = MaterialTheme.typography.titleSmall,
                        color = deskColors.primaryAccent
                    )
                    SettingsDurationStepperRow(
                        label = "专注时长",
                        minutes = preferences.focusMinutes,
                        minMinutes = 5,
                        maxMinutes = 90,
                        step = 5,
                        onValueChange = onUpdateFocusMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "短休息时长",
                        minutes = preferences.shortBreakMinutes,
                        minMinutes = 1,
                        maxMinutes = 30,
                        step = 1,
                        onValueChange = onUpdateShortBreakMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "长休息时长",
                        minutes = preferences.longBreakMinutes,
                        minMinutes = 5,
                        maxMinutes = 60,
                        step = 5,
                        onValueChange = onUpdateLongBreakMinutes
                    )
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 2. 专注提醒与屏幕常亮
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "专注提醒与屏幕",
                        style = MaterialTheme.typography.titleSmall,
                        color = deskColors.primaryAccent
                    )
                    SettingsSwitchRow(
                        label = "柔和提示音",
                        subtitle = "阶段结束时优先播放内置音效，未配置时触发轻柔风铃合成音",
                        checked = preferences.enableSoundAlert,
                        onCheckedChange = onSetEnableSoundAlert
                    )
                    SettingsSwitchRow(
                        label = "轻柔双脉冲震动",
                        subtitle = "专注或休息结束时触发短促无打扰触觉反馈",
                        checked = preferences.enableVibration,
                        onCheckedChange = onSetEnableVibration
                    )
                    SettingsSwitchRow(
                        label = "专注时保持屏幕常亮",
                        subtitle = "沉浸学习期间防止平板息屏，随时可在顶栏一键切换",
                        checked = preferences.keepScreenOn,
                        onCheckedChange = { onToggleKeepScreenOn() }
                    )
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 3. 本地音乐目录管理（Phase 3 SAF）
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本地音乐目录管理",
                                style = MaterialTheme.typography.titleSmall,
                                color = deskColors.primaryAccent
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "共 ${musicState.playlist.size} 首曲目 · ${musicState.authorizedFolders.size} 个已授权文件夹",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = deskColors.textSecondary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = onRescanFolders,
                                enabled = !musicState.isScanning && musicState.authorizedFolders.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                color = deskColors.surfaceCardElevated.copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, deskColors.cardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (musicState.isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = deskColors.primaryAccent
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "重新扫描",
                                            tint = deskColors.textPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Text(
                                        text = if (musicState.isScanning) "扫描中…" else "重新扫描",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = deskColors.textPrimary
                                    )
                                }
                            }

                            Surface(
                                onClick = onImportSingleMusicFiles,
                                shape = RoundedCornerShape(12.dp),
                                color = deskColors.surfaceCardElevated.copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, deskColors.cardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = "导入单曲",
                                        tint = deskColors.textPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "导入单曲",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = deskColors.textPrimary
                                    )
                                }
                            }

                            Button(
                                onClick = onImportMusicFolder,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = deskColors.primaryAccent,
                                    contentColor = deskColors.onPrimaryAccent
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("添加目录", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (musicState.authorizedFolders.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Text(
                                text = "暂未授权任何本地音乐文件夹。通过系统 SAF 文件选择器授权目录后，重启应用仍可持久读取曲目，无需全局存储权限。",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            musicState.authorizedFolders.forEach { folder ->
                                AuthorizedFolderRow(
                                    folder = folder,
                                    onRemove = { onRemoveFolder(folder.uri) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 4. Phase 4 网易云自建 API 配置占位区
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "网易云自建 API 配置（Phase 4 预留）",
                            style = MaterialTheme.typography.titleSmall,
                            color = deskColors.textSecondary
                        )
                    }

                    SettingsPlaceholderCard(
                        title = "NeteaseCloudMusicApi Base URL",
                        description = "例如：https://music-api.yourdomain.com（Phase 4 开放自定义地址与连接测试）"
                    )
                    SettingsPlaceholderCard(
                        title = "网易云 UID & Cookie 鉴权",
                        description = "将在 Phase 4 接入学习歌单同步、定时缓存与断网自动降级本地歌单"
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsDurationStepperRow(
    label: String,
    minutes: Int,
    minMinutes: Int,
    maxMinutes: Int,
    step: Int,
    onValueChange: (Int) -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = deskColors.textPrimary,
                modifier = Modifier.weight(1f)
            )

            Surface(
                onClick = { onValueChange((minutes - step).coerceAtLeast(minMinutes)) },
                enabled = minutes > minMinutes,
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.78f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "减少$label",
                        tint = deskColors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = "$minutes 分钟",
                style = TabularNumberTextStyle,
                color = deskColors.textPrimary,
                modifier = Modifier.padding(horizontal = 14.dp)
            )

            Surface(
                onClick = { onValueChange((minutes + step).coerceAtMost(maxMinutes)) },
                enabled = minutes < maxMinutes,
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.78f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "增加$label",
                        tint = deskColors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = deskColors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = deskColors.onPrimaryAccent,
                checkedTrackColor = deskColors.primaryAccent,
                uncheckedThumbColor = deskColors.textSecondary,
                uncheckedTrackColor = deskColors.trackInactive
            )
        )
    }
}

@Composable
private fun AuthorizedFolderRow(
    folder: AuthorizedMusicFolder,
    onRemove: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = RoundedCornerShape(10.dp),
                color = deskColors.primaryAccent.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = deskColors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = folder.uri,
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                onClick = onRemove,
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.6f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "移除授权目录",
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsPlaceholderCard(
    title: String,
    description: String
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.50f),
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.75f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = deskColors.textPrimary
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary
            )
        }
    }
}
