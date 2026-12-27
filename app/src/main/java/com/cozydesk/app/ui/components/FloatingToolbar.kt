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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cozydesk.app.domain.model.CardUiState
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.ui.theme.CozyDeskTheme

/**
 * 顶层极简悬浮控制栏（高 44.dp 暖色半透胶囊），包含 4 个快捷控制按钮：
 * 1. 昼/夜场景切换
 * 2. 卡片显隐面板
 * 3. 屏幕常亮开关
 * 4. 设置弹窗占位（Phase 4 网易云自建 API 配置入口）
 */
@Composable
fun FloatingToolbar(
    themeMode: ThemeMode,
    isKeepScreenOn: Boolean,
    cardStates: Map<DeskCardType, CardUiState>,
    onToggleTheme: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onSetCardVisible: (DeskCardType, Boolean) -> Unit,
    onRestoreAllCards: () -> Unit,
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
                icon = if (themeMode == ThemeMode.DAY) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime,
                contentDescription = "切换昼夜氛围（当前：${themeMode.displayName}）",
                isActive = themeMode == ThemeMode.NIGHT,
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
                contentDescription = if (isKeepScreenOn) "屏幕常亮：已开启" else "屏幕常亮：已关闭",
                isActive = isKeepScreenOn,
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
        SettingsPlaceholderDialog(
            themeMode = themeMode,
            isKeepScreenOn = isKeepScreenOn,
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
                    text = "自由勾选要在书桌上保留的卡片模块",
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
private fun SettingsPlaceholderDialog(
    themeMode: ThemeMode,
    isKeepScreenOn: Boolean,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(420.dp),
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

                Spacer(modifier = Modifier.height(12.dp))

                SettingPreviewRow(label = "当前氛围场景", value = themeMode.displayName)
                SettingPreviewRow(
                    label = "学习屏幕常亮",
                    value = if (isKeepScreenOn) "已开启 (FLAG_KEEP_SCREEN_ON)" else "已关闭"
                )
                SettingPreviewRow(label = "数据模式", value = "纯本地优先 · 零账号零干扰")

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = deskColors.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "网易云自建 API 配置（Phase 4 预留）",
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.primaryAccent
                )
                Spacer(modifier = Modifier.height(8.dp))

                PlaceholderConfigField(title = "API Base URL", hint = "例如：https://music-api.yourdomain.com")
                Spacer(modifier = Modifier.height(8.dp))
                PlaceholderConfigField(title = "网易云 UID", hint = "用于同步个人歌单（支持断网自动降级本地）")
                Spacer(modifier = Modifier.height(8.dp))
                PlaceholderConfigField(title = "Cookie（可选）", hint = "仅存本地加密存储，用于无损/会员曲目流")

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "知道了", color = deskColors.primaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingPreviewRow(
    label: String,
    value: String
) {
    val deskColors = CozyDeskTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = deskColors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = deskColors.textPrimary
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
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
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
