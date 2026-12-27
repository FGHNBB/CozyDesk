package com.cozydesk.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 顶层极简悬浮控制栏（高 44.dp 暖色半透胶囊，居中悬停于中栏顶部），包含 4 个快捷控制按钮：
 * 1. 昼/夜场景切换
 * 2. 卡片显隐面板
 * 3. 屏幕常亮开关
 * 4. 设置弹窗（Phase 2 番茄时长与提示音/震动开关 + Phase 4 网易云自建 API 占位）
 */
@Composable
fun FloatingToolbar(
    preferences: UserPreferences,
    cardStates: Map<DeskCardType, CardUiState>,
    onToggleTheme: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onSetCardVisible: (DeskCardType, Boolean) -> Unit,
    onRestoreAllCards: () -> Unit,
    onUpdateFocusMinutes: (Int) -> Unit,
    onUpdateShortBreakMinutes: (Int) -> Unit,
    onUpdateLongBreakMinutes: (Int) -> Unit,
    onSetEnableSoundAlert: (Boolean) -> Unit,
    onSetEnableVibration: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    var showVisibilityDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCardElevated,
        border = BorderStroke(1.dp, deskColors.cardBorder),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ToolbarIconButton(
                icon = if (preferences.themeMode == ThemeMode.DAY) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime,
                contentDescription = "切换昼夜氛围（当前：${preferences.themeMode.displayName}）",
                isActive = preferences.themeMode == ThemeMode.NIGHT,
                onClick = onToggleTheme
            )

            ToolbarIconButton(
                icon = Icons.Rounded.DashboardCustomize,
                contentDescription = "卡片显隐面板",
                isActive = cardStates.values.any { !it.isVisible },
                onClick = { showVisibilityDialog = true }
            )

            ToolbarIconButton(
                icon = Icons.Rounded.Lightbulb,
                contentDescription = if (preferences.keepScreenOn) "屏幕常亮：已开启" else "屏幕常亮：已关闭",
                isActive = preferences.keepScreenOn,
                onClick = onToggleKeepScreenOn
            )

            ToolbarIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "工作台设置",
                isActive = false,
                onClick = { showSettingsDialog = true }
            )
        }
    }

    if (showVisibilityDialog) {
        CardVisibilityDialog(
            cardStates = cardStates,
            onSetCardVisible = onSetCardVisible,
            onRestoreAll = onRestoreAllCards,
            onDismiss = { showVisibilityDialog = false }
        )
    }

    if (showSettingsDialog) {
        WorkspaceSettingsDialog(
            preferences = preferences,
            onUpdateFocusMinutes = onUpdateFocusMinutes,
            onUpdateShortBreakMinutes = onUpdateShortBreakMinutes,
            onUpdateLongBreakMinutes = onUpdateLongBreakMinutes,
            onSetEnableSoundAlert = onSetEnableSoundAlert,
            onSetEnableVibration = onSetEnableVibration,
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val containerColor = if (isActive) {
        deskColors.primaryAccent.copy(alpha = 0.20f)
    } else {
        deskColors.surfaceCard.copy(alpha = 0f)
    }
    val iconTint = if (isActive) deskColors.primaryAccent else deskColors.textSecondary

    Surface(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun CardVisibilityDialog(
    cardStates: Map<DeskCardType, CardUiState>,
    onSetCardVisible: (DeskCardType, Boolean) -> Unit,
    onRestoreAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(380.dp),
            shape = RoundedCornerShape(20.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "桌面模块显隐",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.6f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "自由勾选要在书桌上保留的卡片模块（自动持久保存）",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                DeskCardType.entries.forEach { cardType ->
                    val isChecked = cardStates[cardType]?.isVisible ?: true
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetCardVisible(cardType, !isChecked) },
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.surfaceCard
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onSetCardVisible(cardType, it) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = deskColors.primaryAccent,
                                    uncheckedColor = deskColors.textSecondary,
                                    checkmarkColor = deskColors.onPrimaryAccent
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cardType.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = deskColors.textPrimary
                                )
                                Text(
                                    text = cardType.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = deskColors.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onRestoreAll) {
                        Text(
                            text = "全部恢复展开",
                            color = deskColors.secondaryAccent
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "完成",
                            color = deskColors.primaryAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceSettingsDialog(
    preferences: UserPreferences,
    onUpdateFocusMinutes: (Int) -> Unit,
    onUpdateShortBreakMinutes: (Int) -> Unit,
    onUpdateLongBreakMinutes: (Int) -> Unit,
    onSetEnableSoundAlert: (Boolean) -> Unit,
    onSetEnableVibration: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(460.dp),
            shape = RoundedCornerShape(20.dp),
            color = deskColors.surfaceCardElevated,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "工作台设置",
                        style = MaterialTheme.typography.titleLarge,
                        color = deskColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.6f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "番茄钟默认时长",
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.primaryAccent
                )
                Spacer(modifier = Modifier.height(8.dp))

                DurationStepperRow(
                    label = "专注时长",
                    minutes = preferences.focusMinutes,
                    minMinutes = 5,
                    maxMinutes = 90,
                    step = 5,
                    onValueChange = onUpdateFocusMinutes
                )
                Spacer(modifier = Modifier.height(6.dp))
                DurationStepperRow(
                    label = "短休息时长",
                    minutes = preferences.shortBreakMinutes,
                    minMinutes = 1,
                    maxMinutes = 30,
                    step = 1,
                    onValueChange = onUpdateShortBreakMinutes
                )
                Spacer(modifier = Modifier.height(6.dp))
                DurationStepperRow(
                    label = "长休息时长",
                    minutes = preferences.longBreakMinutes,
                    minMinutes = 5,
                    maxMinutes = 60,
                    step = 5,
                    onValueChange = onUpdateLongBreakMinutes
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = deskColors.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "计时结束反馈",
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.primaryAccent
                )
                Spacer(modifier = Modifier.height(6.dp))

                SettingSwitchRow(
                    label = "柔和提示音",
                    subtitle = "优先播放内置音效，未配置时使用轻柔风铃合成音",
                    checked = preferences.enableSoundAlert,
                    onCheckedChange = onSetEnableSoundAlert
                )
                Spacer(modifier = Modifier.height(4.dp))
                SettingSwitchRow(
                    label = "轻柔双脉冲震动",
                    subtitle = "专注或休息结束时触发短促无打扰触觉反馈",
                    checked = preferences.enableVibration,
                    onCheckedChange = onSetEnableVibration
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = deskColors.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "网易云自建 API 配置（Phase 4 预留）",
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))

                PlaceholderConfigField(title = "API Base URL", hint = "例如：https://music-api.yourdomain.com")
                Spacer(modifier = Modifier.height(6.dp))
                PlaceholderConfigField(title = "网易云 UID & Cookie", hint = "将在 Phase 4 接入自建服务与断网降级本地播放")

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "完成", color = deskColors.primaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepperRow(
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
        shape = RoundedCornerShape(12.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.75f)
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
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Surface(
                onClick = { onValueChange((minutes + step).coerceAtMost(maxMinutes)) },
                enabled = minutes < maxMinutes,
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.75f)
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
private fun SettingSwitchRow(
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
            .padding(horizontal = 4.dp, vertical = 6.dp),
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
private fun PlaceholderConfigField(
    title: String,
    hint: String
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = deskColors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary
            )
        }
    }
}
