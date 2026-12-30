package com.cozydesk.app.ui.workspace.panels

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.ui.components.DialogWindowBlurEffect
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import java.io.File
import kotlin.math.roundToInt

/**
 * 「设置」一级页面暖色半透面板：
 * 1. 番茄钟默认时长步进器（专注 / 短休 / 长休）；
 * 2. 专注结束反馈与屏幕常亮开关（提示音 / 双脉冲震动 / 常亮 / 省电静态背景）；
 * 3. 沉浸场景与自定义壁纸；
 * 4. 本地音乐目录管理（SAF 授权目录列表、重新扫描、移除、导入文件夹/单曲）；
 * 5. 网易云音乐直连配置（扫码登录、音质切换、自动跳过 VIP 试听、公开 UID 与手动 Cookie）；
 * 6. 数据备份与恢复（脱敏 JSON 导出、合并去重/覆盖恢复二次确认导入）；
 * 7. 问题反馈与诊断（复制脱敏诊断信息、一键打开 GitHub 提 Bug Issue）。
 */
@Composable
fun SettingsFullView(
    preferences: UserPreferences,
    musicState: MusicPlayerState,
    neteaseState: NeteaseUiState,
    onUpdateFocusMinutes: (Int) -> Unit,
    onUpdateShortBreakMinutes: (Int) -> Unit,
    onUpdateLongBreakMinutes: (Int) -> Unit,
    onSetEnableSoundAlert: (Boolean) -> Unit,
    onSetEnableVibration: (Boolean) -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onSelectScene: (DeskScene) -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onClearCustomWallpaper: () -> Unit,
    onCustomWallpaperScrimChange: (Float) -> Unit,
    onCustomWallpaperDarkThemeChange: (Boolean) -> Unit,
    onSetStaticBackgroundPowerSave: (Boolean) -> Unit,
    onUpdateDefaultMusicSource: (MusicSourceType) -> Unit,
    onImportMusicFolder: () -> Unit,
    onImportSingleMusicFiles: () -> Unit,
    onRescanFolders: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onOpenNeteaseQrLogin: () -> Unit,
    onLogoutNetease: () -> Unit,
    onUpdateNeteaseQuality: (NeteaseQualityLevel) -> Unit,
    onSetSkipVipPreview: (Boolean) -> Unit,
    onApplyNeteasePublicUid: (String) -> Unit,
    onApplyNeteaseManualCookie: (String) -> Unit,
    isBackupBusy: Boolean = false,
    backupStatusMessage: String? = null,
    onExportBackupJson: () -> Unit = {},
    onImportBackupJson: (BackupRestoreMode) -> Unit = {},
    onCopyDiagnostics: () -> Unit = {},
    onOpenGitHubBugIssue: () -> Unit = {},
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
            shadowElevation = 0.dp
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
                        minMinutes = 1,
                        maxMinutes = 180,
                        step = 5,
                        onValueChange = onUpdateFocusMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "短休息时长",
                        minutes = preferences.shortBreakMinutes,
                        minMinutes = 1,
                        maxMinutes = 60,
                        step = 1,
                        onValueChange = onUpdateShortBreakMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "长休息时长",
                        minutes = preferences.longBreakMinutes,
                        minMinutes = 1,
                        maxMinutes = 90,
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
                    val motionConfig = LocalDeskMotionConfig.current
                    SettingsSwitchRow(
                        label = "省电静态背景",
                        subtitle = if (motionConfig.isSystemReduceMotion) {
                            "检测到系统已开启「移除动画」，所有持续动效已自动暂停"
                        } else {
                            "关闭底层书房窗景飘雪、细雨与灯光微动效，进一步降低长时间亮屏功耗"
                        },
                        checked = preferences.staticBackgroundPowerSave,
                        onCheckedChange = onSetStaticBackgroundPowerSave
                    )
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 2.5 沉浸场景与自定义壁纸
                SettingsSceneWallpaperSection(
                    preferences = preferences,
                    onSelectScene = onSelectScene,
                    onPickCustomWallpaper = onPickCustomWallpaper,
                    onClearCustomWallpaper = onClearCustomWallpaper,
                    onCustomWallpaperScrimChange = onCustomWallpaperScrimChange,
                    onCustomWallpaperDarkThemeChange = onCustomWallpaperDarkThemeChange
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 3. 专注音乐台开屏默认音源
                SettingsDefaultMusicSourceSection(
                    defaultMusicSource = preferences.defaultMusicSource,
                    onUpdateDefaultMusicSource = onUpdateDefaultMusicSource
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 4. 本地音乐目录管理（Phase 3 SAF）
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
                                text = "共 ${musicState.localTrackCount} 首曲目 · ${musicState.authorizedFolders.size} 个已授权文件夹",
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

                // 4. Phase 4 网易云音乐直连配置
                NeteaseDirectSettingsSection(
                    preferences = preferences,
                    neteaseState = neteaseState,
                    onOpenNeteaseQrLogin = onOpenNeteaseQrLogin,
                    onLogoutNetease = onLogoutNetease,
                    onUpdateNeteaseQuality = onUpdateNeteaseQuality,
                    onSetSkipVipPreview = onSetSkipVipPreview,
                    onApplyNeteasePublicUid = onApplyNeteasePublicUid,
                    onApplyNeteaseManualCookie = onApplyNeteaseManualCookie
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 5. Phase 6 数据备份与恢复（脱敏 JSON）
                SettingsBackupRestoreSection(
                    isBackupBusy = isBackupBusy,
                    backupStatusMessage = backupStatusMessage,
                    onExportBackupJson = onExportBackupJson,
                    onImportBackupJson = onImportBackupJson
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 6. Phase 6 问题反馈与诊断
                SettingsDiagnosticsSection(
                    onCopyDiagnostics = onCopyDiagnostics,
                    onOpenGitHubBugIssue = onOpenGitHubBugIssue
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 7. Phase 5 只读「场景与音频素材状态」卡片
                ReadOnlyAssetStatusCard(
                    customWallpaperPath = preferences.customWallpaperPath
                )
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
private fun SettingsDefaultMusicSourceSection(
    defaultMusicSource: MusicSourceType,
    onUpdateDefaultMusicSource: (MusicSourceType) -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "专注音乐台",
            style = MaterialTheme.typography.titleSmall,
            color = deskColors.primaryAccent
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.75f))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val isCompact = maxWidth < 460.dp
                val selector: @Composable (Modifier) -> Unit = { capsuleModifier ->
                    Surface(
                        modifier = capsuleModifier.height(34.dp),
                        shape = RoundedCornerShape(11.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.68f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            MusicSourceType.entries.forEach { source ->
                                val selected = source == defaultMusicSource
                                val label = when (source) {
                                    MusicSourceType.NETEASE -> "网易云音乐"
                                    MusicSourceType.LOCAL -> "本地歌源"
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onUpdateDefaultMusicSource(source) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                                    shadowElevation = 0.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column {
                            Text(
                                text = "开屏默认启动页",
                                style = MaterialTheme.typography.bodyMedium,
                                color = deskColors.textPrimary
                            )
                            Text(
                                text = "下次打开应用时专注音乐台默认停留的标签页，不影响当前播放",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                        selector(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "开屏默认启动页",
                                style = MaterialTheme.typography.bodyMedium,
                                color = deskColors.textPrimary
                            )
                            Text(
                                text = "下次打开应用时专注音乐台默认停留的标签页，不影响当前播放",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        selector(Modifier.width(220.dp))
                    }
                }
            }
        }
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
private fun NeteaseDirectSettingsSection(
    preferences: UserPreferences,
    neteaseState: NeteaseUiState,
    onOpenNeteaseQrLogin: () -> Unit,
    onLogoutNetease: () -> Unit,
    onUpdateNeteaseQuality: (NeteaseQualityLevel) -> Unit,
    onSetSkipVipPreview: (Boolean) -> Unit,
    onApplyNeteasePublicUid: (String) -> Unit,
    onApplyNeteaseManualCookie: (String) -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val account = neteaseState.account
    val selectedQuality = preferences.parsedNeteaseQuality

    var uidInput by remember(account.uid, account.isPublicUidOnly) {
        mutableStateOf(
            if (account.isPublicUidOnly && account.uid != null) account.uid.toString() else ""
        )
    }
    var cookieExpanded by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var logoutDialogIsPublicUidOnly by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudQueue,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "网易云音乐直连",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.primaryAccent
            )
        }

        // 账号状态卡片
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.68f),
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            when {
                account.isLoggedIn -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = CircleShape,
                            color = deskColors.primaryAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            SettingsAvatarImage(
                                avatarUrl = account.avatarUrl,
                                contentDescription = account.nickname ?: "网易云头像"
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = account.nickname?.takeIf { it.isNotBlank() } ?: "网易云用户",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = deskColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = deskColors.secondaryAccent.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "已登录",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = deskColors.secondaryAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "UID: ${account.uid ?: "-"}",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                logoutDialogIsPublicUidOnly = false
                                showLogoutConfirmDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = deskColors.surfaceCard,
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "退出登录",
                                    tint = deskColors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "退出登录（清空 Cookie）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.textSecondary
                                )
                            }
                        }
                    }
                }

                account.isPublicUidOnly && account.uid != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "当前为公开 UID 只读模式",
                                style = MaterialTheme.typography.titleSmall,
                                color = deskColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "UID: ${account.uid} · 扫码登录可解锁私人歌单与更高音质",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            onClick = {
                                logoutDialogIsPublicUidOnly = true
                                showLogoutConfirmDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = deskColors.surfaceCard,
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Text(
                                text = "清除 UID",
                                style = MaterialTheme.typography.labelMedium,
                                color = deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onOpenNeteaseQrLogin,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = deskColors.primaryAccent,
                                contentColor = deskColors.onPrimaryAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("网易云扫码登录", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "未登录网易云账号",
                                style = MaterialTheme.typography.titleSmall,
                                color = deskColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "客户端直连，无需外部后端",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = onOpenNeteaseQrLogin,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = deskColors.primaryAccent,
                                contentColor = deskColors.onPrimaryAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("网易云扫码登录", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 播放音质 3 段选择胶囊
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "在线播放音质",
                        style = MaterialTheme.typography.bodyMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "优先按选定档位解析网易云直链，受限时自动回退可用音质",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    modifier = Modifier
                        .width(252.dp)
                        .height(34.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.68f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        NeteaseQualityLevel.entries.forEach { level ->
                            val selected = level == selectedQuality
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onUpdateNeteaseQuality(level) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                                shadowElevation = 0.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = level.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 自动跳过 VIP 试听开关
        SettingsSwitchRow(
            label = "自动跳过 VIP 试听曲目",
            subtitle = "播放到 30 秒 VIP 试听或无版权歌曲时自动跳转下一首，避免打断沉浸专注",
            checked = preferences.skipVipPreview,
            onCheckedChange = onSetSkipVipPreview
        )

        // 辅助模式 1：仅填 UID 拉取公开歌单（免登录）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "仅填 UID 拉取公开歌单（免登录）",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                Text(
                    text = "输入网易云数字用户 ID，无需扫码即可拉取该账号的公开自建与收藏歌单",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { raw -> uidInput = raw.filter { it.isDigit() }.take(20) },
                        placeholder = { Text("例如：32953014") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = deskColors.primaryAccent,
                            unfocusedBorderColor = deskColors.cardBorder,
                            focusedTextColor = deskColors.textPrimary,
                            unfocusedTextColor = deskColors.textPrimary,
                            cursorColor = deskColors.primaryAccent
                        )
                    )
                    Button(
                        onClick = { onApplyNeteasePublicUid(uidInput.trim()) },
                        enabled = uidInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = deskColors.primaryAccent,
                            contentColor = deskColors.onPrimaryAccent
                        )
                    ) {
                        Text("应用 UID", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 辅助模式 2：手动粘贴 Cookie（风控备选，可折叠）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { cookieExpanded = !cookieExpanded }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "手动粘贴 Cookie（风控备选）",
                            style = MaterialTheme.typography.labelLarge,
                            color = deskColors.textPrimary
                        )
                        Text(
                            text = "当扫码登录触发风控时，可粘贴网页端 MUSIC_U Cookie 直接鉴权",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = if (cookieExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (cookieExpanded) "收起手动 Cookie" else "展开手动 Cookie",
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = cookieExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = cookieInput,
                            onValueChange = { cookieInput = it },
                            placeholder = { Text("MUSIC_U=...; __csrf=...") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = deskColors.primaryAccent,
                                unfocusedBorderColor = deskColors.cardBorder,
                                focusedTextColor = deskColors.textPrimary,
                                unfocusedTextColor = deskColors.textPrimary,
                                cursorColor = deskColors.primaryAccent
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = { onApplyNeteaseManualCookie(cookieInput.trim()) },
                                enabled = cookieInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = deskColors.primaryAccent,
                                    contentColor = deskColors.onPrimaryAccent
                                )
                            ) {
                                Text("保存并验证", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogoutConfirmDialog) {
        NeteaseLogoutConfirmDialog(
            accountNickname = account.nickname,
            accountUid = account.uid,
            isPublicUidOnly = logoutDialogIsPublicUidOnly,
            onConfirmLogout = {
                showLogoutConfirmDialog = false
                onLogoutNetease()
            },
            onDismiss = {
                showLogoutConfirmDialog = false
            }
        )
    }
}

@Composable
private fun SettingsAvatarImage(
    avatarUrl: String?,
    contentDescription: String
) {
    val deskColors = CozyDeskTheme.colors
    var isLoaded by remember(avatarUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!isLoaded) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(22.dp)
            )
        }
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(avatarUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { isLoaded = true },
                onError = { isLoaded = false },
                onLoading = { isLoaded = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SettingsSceneWallpaperSection(
    preferences: UserPreferences,
    onSelectScene: (DeskScene) -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onClearCustomWallpaper: () -> Unit,
    onCustomWallpaperScrimChange: (Float) -> Unit,
    onCustomWallpaperDarkThemeChange: (Boolean) -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val currentScene = preferences.deskScene
    val hasCustomWallpaper = !preferences.customWallpaperPath.isNullOrBlank()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "书房场景与自定义壁纸",
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.primaryAccent
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "支持 4 套内置氛围场景与本地高清壁纸持久化（可调暗角遮罩与明暗色板）",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )
            }
            Button(
                onClick = onPickCustomWallpaper,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = deskColors.primaryAccent,
                    contentColor = deskColors.onPrimaryAccent
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (hasCustomWallpaper) "更换壁纸" else "+ 自定义壁纸",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // 4 套内置场景快捷胶囊
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeskScene.builtInScenes.forEach { scene ->
                val selected = currentScene == scene
                Surface(
                    onClick = { onSelectScene(scene) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        deskColors.primaryAccent.copy(alpha = 0.18f)
                    } else {
                        deskColors.surfaceCardElevated.copy(alpha = 0.56f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = scene.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) deskColors.primaryAccent else deskColors.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (scene.defaultIsNight) "暖暗色板" else "暖亮色板",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 已导入自定义壁纸时提供暗角滑块、明暗切换与清除入口
        if (hasCustomWallpaper) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = deskColors.surfaceCardElevated.copy(alpha = 0.58f),
                border = BorderStroke(
                    1.dp,
                    if (currentScene == DeskScene.CUSTOM_WALLPAPER) {
                        deskColors.primaryAccent.copy(alpha = 0.55f)
                    } else {
                        deskColors.cardBorder
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentScene == DeskScene.CUSTOM_WALLPAPER) {
                                    "自定义壁纸 · 当前生效"
                                } else {
                                    "自定义壁纸 · 已保存在本地"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = deskColors.textPrimary
                            )
                            Text(
                                text = "已安全拷贝至应用私有目录，重启或清理相册后不失效",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.textSecondary
                            )
                        }
                        if (currentScene != DeskScene.CUSTOM_WALLPAPER) {
                            Surface(
                                onClick = { onSelectScene(DeskScene.CUSTOM_WALLPAPER) },
                                shape = RoundedCornerShape(10.dp),
                                color = deskColors.primaryAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "启用",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.primaryAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Surface(
                            onClick = onClearCustomWallpaper,
                            shape = RoundedCornerShape(10.dp),
                            color = deskColors.trackInactive.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "清除",
                                style = MaterialTheme.typography.labelMedium,
                                color = deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "暗角遮罩",
                            style = MaterialTheme.typography.labelMedium,
                            color = deskColors.textSecondary
                        )
                        Slider(
                            value = preferences.customWallpaperScrimAlpha.coerceIn(0f, 0.40f),
                            onValueChange = onCustomWallpaperScrimChange,
                            valueRange = 0f..0.40f,
                            modifier = Modifier
                                .weight(1f)
                                .height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = deskColors.primaryAccent,
                                activeTrackColor = deskColors.primaryAccent,
                                inactiveTrackColor = deskColors.trackInactive
                            )
                        )
                        Text(
                            text = "${(preferences.customWallpaperScrimAlpha * 100f).roundToInt()}%",
                            style = TabularNumberTextStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize
                            ),
                            color = deskColors.primaryAccent,
                            modifier = Modifier.width(38.dp)
                        )
                    }

                    SettingsSwitchRow(
                        label = "自定义壁纸使用深色夜灯色板",
                        subtitle = "关闭后切换为浅色暖阳卡片，适配明亮壁纸",
                        checked = preferences.customWallpaperUseDarkTheme,
                        onCheckedChange = onCustomWallpaperDarkThemeChange
                    )
                }
            }
        }
    }
}

private data class AssetStatusItem(
    val label: String,
    val resHint: String,
    val isCustomAsset: Boolean,
    val customBadgeText: String,
    val fallbackBadgeText: String
)

@SuppressLint("DiscouragedApi")
@Composable
private fun ReadOnlyAssetStatusCard(
    customWallpaperPath: String?
) {
    val context = LocalContext.current
    val deskColors = CozyDeskTheme.colors

    val sceneStatuses = remember(context, customWallpaperPath) {
        val builtIn = DeskScene.builtInScenes.map { scene ->
            val resName = scene.drawableResName.orEmpty()
            val exists = resName.isNotBlank() &&
                context.resources.getIdentifier(resName, "drawable", context.packageName) != 0
            AssetStatusItem(
                label = scene.displayName,
                resHint = "drawable-nodpi/$resName",
                isCustomAsset = exists,
                customBadgeText = "自定义素材",
                fallbackBadgeText = "内置 Canvas 兜底"
            )
        }
        val customExists = !customWallpaperPath.isNullOrBlank() && File(customWallpaperPath).exists()
        builtIn + AssetStatusItem(
            label = "自定义壁纸",
            resHint = "filesDir/custom_wallpapers/",
            isCustomAsset = customExists,
            customBadgeText = "已导入本地图片",
            fallbackBadgeText = "未导入"
        )
    }

    val audioStatuses = remember(context) {
        val sfx = listOf(
            "专注结束音效" to "sfx_timer_focus_end",
            "休息结束音效" to "sfx_timer_break_end"
        ).map { (label, resName) ->
            val exists = context.resources.getIdentifier(resName, "raw", context.packageName) != 0
            AssetStatusItem(
                label = label,
                resHint = "raw/$resName",
                isCustomAsset = exists,
                customBadgeText = "自定义音效",
                fallbackBadgeText = "内置合成风铃兜底"
            )
        }
        val noises = WhiteNoiseId.entries.map { id ->
            val exists = context.resources.getIdentifier(id.rawResName, "raw", context.packageName) != 0
            AssetStatusItem(
                label = id.displayName,
                resHint = "raw/${id.rawResName}",
                isCustomAsset = exists,
                customBadgeText = "自定义音轨",
                fallbackBadgeText = "程序化环境音兜底"
            )
        }
        sfx + noises
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "场景与音频素材状态（只读）",
            style = MaterialTheme.typography.titleSmall,
            color = deskColors.primaryAccent
        )
        Text(
            text = "放入对应资源文件即可零代码自动替换内置兜底，详见项目 README.md",
            style = MaterialTheme.typography.bodySmall,
            color = deskColors.textSecondary
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.54f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "视觉场景素材",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                sceneStatuses.forEach { item ->
                    AssetStatusRow(item = item)
                }

                HorizontalDivider(
                    color = deskColors.cardBorder.copy(alpha = 0.45f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Text(
                    text = "提示音与白噪音素材",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                audioStatuses.forEach { item ->
                    AssetStatusRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun AssetStatusRow(item: AssetStatusItem) {
    val deskColors = CozyDeskTheme.colors
    val badgeColor = if (item.isCustomAsset) {
        deskColors.secondaryAccent
    } else {
        deskColors.textSecondary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textPrimary,
                maxLines = 1
            )
            Text(
                text = item.resHint,
                style = MaterialTheme.typography.labelSmall,
                color = deskColors.textSecondary.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
        ) {
            Text(
                text = if (item.isCustomAsset) item.customBadgeText else item.fallbackBadgeText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsBackupRestoreSection(
    isBackupBusy: Boolean,
    backupStatusMessage: String?,
    onExportBackupJson: () -> Unit,
    onImportBackupJson: (BackupRestoreMode) -> Unit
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
                        onClick = onExportBackupJson,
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
            }
        }
    }

    if (showRestoreDialog) {
        BackupRestoreConfirmDialog(
            onConfirm = { mode ->
                showRestoreDialog = false
                onImportBackupJson(mode)
            },
            onDismiss = { showRestoreDialog = false }
        )
    }
}

@Composable
private fun BackupRestoreConfirmDialog(
    onConfirm: (BackupRestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    var selectedMode by remember { mutableStateOf(BackupRestoreMode.MERGE_DEDUPLICATE) }

    Dialog(onDismissRequest = onDismiss) {
        DialogWindowBlurEffect()
        Surface(
            modifier = Modifier.widthIn(min = 320.dp, max = 440.dp),
            shape = RoundedCornerShape(22.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 0.dp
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDiagnosticsSection(
    onCopyDiagnostics: () -> Unit,
    onOpenGitHubBugIssue: () -> Unit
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
                        onClick = onCopyDiagnostics,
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
                        onClick = onOpenGitHubBugIssue,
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

