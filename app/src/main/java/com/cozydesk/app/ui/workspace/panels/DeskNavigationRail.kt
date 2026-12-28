package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.WorkspaceDestination
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 左侧可折叠暖色半透导航栏：
 * - 展开态（180.dp）：CozyDesk 暖灯品牌头 + 5 项一级分区 + 底部「今日 X 轮」轻统计徽章；
 * - 收起态：平滑折叠为左上角纤巧边缘胶囊按钮，释放最大窗景视野。
 * - 分屏/紧凑高度：中间分区列表自动支持纵向滚动，极矮窗口隐藏底部统计徽章防止溢出。
 */
@Composable
fun DeskNavigationRail(
    selectedDestination: WorkspaceDestination,
    isCollapsed: Boolean,
    todayStats: TodayFocusStats,
    activeTaskCount: Int,
    onSelectDestination: (WorkspaceDestination) -> Unit,
    onToggleCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val targetWidth by animateDpAsState(
        targetValue = if (isCollapsed) 52.dp else 180.dp,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "navRailWidth"
    )

    Box(
        modifier = modifier
            .width(targetWidth)
            .fillMaxHeight(),
        contentAlignment = Alignment.TopStart
    ) {
        AnimatedContent(
            targetState = isCollapsed,
            transitionSpec = {
                fadeIn(tween(220, delayMillis = 50)) togetherWith fadeOut(tween(160))
            },
            label = "navRailCollapsedContent"
        ) { collapsed ->
            if (collapsed) {
                CollapsedNavEdgePill(onExpand = onToggleCollapse)
            } else {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(22.dp),
                    color = deskColors.surfaceCard,
                    border = BorderStroke(1.dp, deskColors.cardBorder),
                    shadowElevation = 4.dp
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val showFullFooter = maxHeight >= 410.dp
                        val compactVertical = maxHeight < 460.dp

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    horizontal = 11.dp,
                                    vertical = if (compactVertical) 10.dp else 14.dp
                                )
                        ) {
                            // 顶部品牌头 + 折叠按钮
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(30.dp),
                                    shape = CircleShape,
                                    color = deskColors.primaryAccent.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.35f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lightbulb,
                                            contentDescription = null,
                                            tint = deskColors.primaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Text(
                                    text = "CozyDesk",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = deskColors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Surface(
                                    onClick = onToggleCollapse,
                                    modifier = Modifier.size(28.dp),
                                    shape = CircleShape,
                                    color = deskColors.trackInactive.copy(alpha = 0.65f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronLeft,
                                            contentDescription = "收起侧边导航栏",
                                            tint = deskColors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(if (compactVertical) 10.dp else 14.dp))
                            HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))
                            Spacer(modifier = Modifier.height(if (compactVertical) 10.dp else 14.dp))

                            // 5 项一级分区导航（紧凑高度下可纵向滚动）
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(if (compactVertical) 4.dp else 6.dp)
                            ) {
                                WorkspaceDestination.entries.forEach { destination ->
                                    NavDestinationItem(
                                        destination = destination,
                                        selected = selectedDestination == destination,
                                        badgeCount = if (destination == WorkspaceDestination.PLANNER) activeTaskCount else 0,
                                        onClick = { onSelectDestination(destination) }
                                    )
                                }
                            }

                            if (showFullFooter) {
                                Spacer(modifier = Modifier.height(10.dp))

                                // 底部极简今日专注统计徽章
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = deskColors.primaryAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "今日 ${todayStats.completedPomodoros} 轮",
                                                style = TabularNumberTextStyle.copy(
                                                    fontSize = MaterialTheme.typography.labelLarge.fontSize
                                                ),
                                                color = deskColors.textPrimary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Text(
                                            text = "已累计专注 ${todayStats.totalFocusMinutes} 分钟",
                                            style = TabularNumberTextStyle.copy(
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize
                                            ),
                                            color = deskColors.textSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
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
private fun CollapsedNavEdgePill(
    onExpand: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onExpand,
        modifier = Modifier
            .width(52.dp)
            .height(44.dp),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = "展开导航栏",
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = deskColors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun NavDestinationItem(
    destination: WorkspaceDestination,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val containerColor = if (selected) {
        deskColors.primaryAccent.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }
    val border = if (selected) {
        BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.42f))
    } else {
        null
    }
    val contentColor = if (selected) deskColors.primaryAccent else deskColors.textSecondary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(deskColors.primaryAccent)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                imageVector = destinationIcon(destination),
                contentDescription = destination.label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )

            Spacer(modifier = Modifier.width(7.dp))

            Text(
                text = destination.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (badgeCount > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) {
                        deskColors.primaryAccent.copy(alpha = 0.22f)
                    } else {
                        deskColors.trackInactive.copy(alpha = 0.85f)
                    }
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                        ),
                        color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

private fun destinationIcon(destination: WorkspaceDestination): ImageVector = when (destination) {
    WorkspaceDestination.FOCUS_SPACE -> Icons.Rounded.Timer
    WorkspaceDestination.DASHBOARD -> Icons.Rounded.SpaceDashboard
    WorkspaceDestination.PLANNER -> Icons.Rounded.Checklist
    WorkspaceDestination.CHECK_IN -> Icons.Rounded.EventAvailable
    WorkspaceDestination.SETTINGS -> Icons.Rounded.Settings
}
