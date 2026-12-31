package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.data.repository.PendingNoteConflictMerge
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.AudioLinkageActions
import com.cozydesk.app.ui.workspace.coordinator.DeskCompanionActions
import com.cozydesk.app.ui.workspace.coordinator.InsightsBackupActions
import com.cozydesk.app.ui.workspace.coordinator.MusicActions
import com.cozydesk.app.ui.workspace.coordinator.NeteaseActions
import com.cozydesk.app.ui.workspace.coordinator.PomodoroActions
import com.cozydesk.app.ui.workspace.coordinator.ShellActions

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
    shellActions: ShellActions,
    pomodoroActions: PomodoroActions,
    musicActions: MusicActions,
    neteaseActions: NeteaseActions,
    insightsBackupActions: InsightsBackupActions,
    modifier: Modifier = Modifier,
    isBackupBusy: Boolean = false,
    backupStatusMessage: String? = null,
    pendingNoteConflictMerge: PendingNoteConflictMerge? = null,
    audioLinkageActions: AudioLinkageActions = AudioLinkageActions.NoOp,
    companionActions: DeskCompanionActions = DeskCompanionActions.NoOp
) {
    val deskColors = CozyDeskTheme.colors

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        DeskSurface(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder)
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
                        onValueChange = pomodoroActions.onUpdateFocusMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "短休息时长",
                        minutes = preferences.shortBreakMinutes,
                        minMinutes = 1,
                        maxMinutes = 60,
                        step = 1,
                        onValueChange = pomodoroActions.onUpdateShortBreakMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "长休息时长",
                        minutes = preferences.longBreakMinutes,
                        minMinutes = 1,
                        maxMinutes = 90,
                        step = 5,
                        onValueChange = pomodoroActions.onUpdateLongBreakMinutes
                    )
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 1.5 PRD #3: 每日/每周专注时长目标
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "专注时长目标",
                        style = MaterialTheme.typography.titleSmall,
                        color = deskColors.primaryAccent
                    )
                    SettingsDurationStepperRow(
                        label = "每日专注目标",
                        minutes = preferences.dailyFocusGoalMinutes,
                        minMinutes = FocusGoalPolicy.MIN_DAILY_GOAL_MINUTES,
                        maxMinutes = FocusGoalPolicy.MAX_DAILY_GOAL_MINUTES,
                        step = FocusGoalPolicy.DAILY_STEP_MINUTES,
                        onValueChange = pomodoroActions.onUpdateDailyFocusGoalMinutes
                    )
                    SettingsDurationStepperRow(
                        label = "每周专注目标",
                        minutes = preferences.weeklyFocusGoalMinutes,
                        minMinutes = FocusGoalPolicy.MIN_WEEKLY_GOAL_MINUTES,
                        maxMinutes = FocusGoalPolicy.MAX_WEEKLY_GOAL_MINUTES,
                        step = FocusGoalPolicy.WEEKLY_STEP_MINUTES,
                        onValueChange = pomodoroActions.onUpdateWeeklyFocusGoalMinutes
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
                        onCheckedChange = pomodoroActions.onSetEnableSoundAlert
                    )
                    SettingsSwitchRow(
                        label = "轻柔双脉冲震动",
                        subtitle = "专注或休息结束时触发短促无打扰触觉反馈",
                        checked = preferences.enableVibration,
                        onCheckedChange = pomodoroActions.onSetEnableVibration
                    )
                    SettingsSwitchRow(
                        label = "专注时保持屏幕常亮",
                        subtitle = "沉浸学习期间防止平板息屏，随时可在顶栏一键切换",
                        checked = preferences.keepScreenOn,
                        onCheckedChange = { shellActions.onToggleKeepScreenOn() }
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
                        onCheckedChange = shellActions.onSetStaticBackgroundPowerSave
                    )
                    SettingsSwitchRow(
                        label = "专注空间显示倒数日胶囊",
                        subtitle = "在专注空间番茄钟横幅下方展示焦点备考 / 重要节点倒数日胶囊",
                        checked = preferences.showFocusCountdownPill,
                        onCheckedChange = companionActions.onSetShowFocusCountdownPill
                    )
                }

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 2.2 PRD #4: 专注音频联动
                SettingsAudioLinkageSection(
                    preferences = preferences,
                    audioLinkageActions = audioLinkageActions
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 2.5 沉浸场景与自定义壁纸
                SettingsSceneWallpaperSection(
                    preferences = preferences,
                    shellActions = shellActions
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 3. 专注音乐台开屏默认音源
                SettingsDefaultMusicSourceSection(
                    defaultMusicSource = preferences.defaultMusicSource,
                    onUpdateDefaultMusicSource = musicActions::updateDefaultMusicSource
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
                                onClick = musicActions::rescanFolders,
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
                                onClick = musicActions::importSingleMusicFiles,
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
                                onClick = musicActions::importMusicFolder,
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
                                    onRemove = { musicActions.removeFolder(folder.uri) }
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
                    neteaseActions = neteaseActions
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 5. Phase 6 & PRD #8 数据备份与恢复（脱敏 JSON + 自动静默本地备份 + 便签冲突解决）
                SettingsBackupRestoreSection(
                    preferences = preferences,
                    isBackupBusy = isBackupBusy,
                    backupStatusMessage = backupStatusMessage,
                    pendingNoteConflictMerge = pendingNoteConflictMerge,
                    insightsBackupActions = insightsBackupActions
                )

                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))

                // 6. Phase 6 问题反馈与诊断
                SettingsDiagnosticsSection(
                    insightsBackupActions = insightsBackupActions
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
internal fun SettingsSwitchRow(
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
                                DeskSurface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onUpdateDefaultMusicSource(source) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) deskColors.surfaceCardElevated else Color.Transparent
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
