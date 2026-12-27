package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 轻量悬浮顶部栏（拆分为 3 枚独立暖色磨砂胶囊，留白透出背后书房窗景）：
 * - 左胶囊：昼夜场景切换（午后暖阳 / 雨夜台灯）
 * - 中胶囊：番茄钟模式切换（专注 / 短休 / 长休 / 正计时）
 * - 右胶囊：专注音乐台开关 / 待办速览开关 / 屏幕常亮开关
 */
@Composable
fun FloatingTopBar(
    themeMode: ThemeMode,
    pomodoroMode: PomodoroMode,
    isMusicDrawerOpen: Boolean,
    isQuickPlannerOpen: Boolean,
    isKeepScreenOn: Boolean,
    activeTaskCount: Int,
    onToggleTheme: () -> Unit,
    onSelectPomodoroMode: (PomodoroMode) -> Unit,
    onToggleMusicDrawer: () -> Unit,
    onToggleQuickPlanner: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val showFullLabels = maxWidth >= 700.dp
        val showCompactLabels = maxWidth >= 540.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. 左胶囊：昼夜场景切换
            Surface(
                onClick = onToggleTheme,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (showCompactLabels) 14.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = if (themeMode == ThemeMode.DAY) {
                            Icons.Rounded.WbSunny
                        } else {
                            Icons.Rounded.Bedtime
                        },
                        contentDescription = "切换昼夜场景",
                        tint = deskColors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    if (showCompactLabels) {
                        Text(
                            text = themeMode.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = deskColors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 2. 中胶囊：番茄钟 4 模式切换
            Surface(
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    PomodoroMode.entries.forEach { mode ->
                        val selected = pomodoroMode == mode
                        val accent = if (mode.isBreak) {
                            deskColors.secondaryAccent
                        } else {
                            deskColors.primaryAccent
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelectPomodoroMode(mode) },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                            border = if (selected) {
                                BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            } else {
                                null
                            },
                            shadowElevation = if (selected) 2.dp else 0.dp
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = if (showCompactLabels) 13.dp else 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) accent else deskColors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. 右胶囊：专注音乐台 / 待办速览 / 屏幕常亮
            Surface(
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TopCapsuleActionChip(
                        icon = Icons.Rounded.Headphones,
                        label = when {
                            showFullLabels -> "专注音乐台"
                            showCompactLabels -> "音乐台"
                            else -> null
                        },
                        contentDescription = "专注音乐台",
                        isActive = isMusicDrawerOpen,
                        activeColor = deskColors.primaryAccent,
                        onClick = onToggleMusicDrawer
                    )

                    TopCapsuleActionChip(
                        icon = Icons.Rounded.Checklist,
                        label = when {
                            showFullLabels -> "待办速览"
                            showCompactLabels -> "待办"
                            else -> null
                        },
                        badgeCount = activeTaskCount,
                        contentDescription = "待办速览",
                        isActive = isQuickPlannerOpen,
                        activeColor = deskColors.secondaryAccent,
                        onClick = onToggleQuickPlanner
                    )

                    TopCapsuleActionChip(
                        icon = Icons.Rounded.Lightbulb,
                        label = if (showFullLabels) "屏幕常亮" else null,
                        contentDescription = if (isKeepScreenOn) "屏幕常亮：已开启" else "屏幕常亮：已关闭",
                        isActive = isKeepScreenOn,
                        activeColor = deskColors.primaryAccent,
                        onClick = onToggleKeepScreenOn
                    )
                }
            }
        }
    }
}

@Composable
private fun TopCapsuleActionChip(
    icon: ImageVector,
    label: String?,
    contentDescription: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    badgeCount: Int = 0
) {
    val deskColors = CozyDeskTheme.colors
    val containerColor = if (isActive) {
        activeColor.copy(alpha = 0.18f)
    } else {
        Color.Transparent
    }
    val tint = if (isActive) activeColor else deskColors.textSecondary

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = if (isActive) BorderStroke(1.dp, activeColor.copy(alpha = 0.38f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 11.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
            if (label != null) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActive) deskColors.textPrimary else deskColors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badgeCount > 0 && label != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = badgeCount.toString(),
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = tint
                )
            }
        }
    }
}
