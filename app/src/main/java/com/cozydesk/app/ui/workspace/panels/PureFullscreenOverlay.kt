package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 纯净全屏专注覆盖层：
 * - 隐藏导航栏、顶栏与音乐台，仅保留底层完整温馨书房场景；
 * - 底部书桌处呈现极简半透倒计时卡片，右上角轻置退出胶囊；
 * - 轻点背景空白处即可平滑恢复完整工作台。
 */
@Composable
fun PureFullscreenOverlay(
    state: PomodoroTimerState,
    todayStats: TodayFocusStats,
    onToggleStartPause: () -> Unit,
    onExitPureFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val activeAccent = if (state.mode.isBreak) {
        deskColors.secondaryAccent
    } else {
        deskColors.primaryAccent
    }

    val statusText = remember(state.mode, state.isRunning, state.completedFocusInCycle) {
        when (state.mode) {
            PomodoroMode.FOCUS -> {
                val round = state.completedFocusInCycle + 1
                if (state.isRunning) "· 纯净专注中 · 第 $round 轮" else "· 已暂停 · 第 $round 轮"
            }
            PomodoroMode.SHORT_BREAK -> if (state.isRunning) "· 短暂休息中" else "· 短暂休息 · 已暂停"
            PomodoroMode.LONG_BREAK -> if (state.isRunning) "· 深度长休中" else "· 深度长休 · 已暂停"
            PomodoroMode.STOPWATCH -> if (state.isRunning) "· 沉浸正计时中" else "· 正计时 · 已暂停"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onExitPureFullscreen
            )
            .padding(20.dp)
    ) {
        // 右上角轻退出胶囊
        Surface(
            onClick = onExitPureFullscreen,
            modifier = Modifier.align(Alignment.TopEnd),
            shape = RoundedCornerShape(20.dp),
            color = deskColors.surfaceCard.copy(alpha = 0.76f),
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FullscreenExit,
                    contentDescription = "退出纯净全屏",
                    tint = deskColors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "退出全屏",
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textSecondary
                )
            }
        }

        // 书桌中下区极简半透倒计时卡片（拦截卡片本身点击，不误触退出）
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .widthIn(min = 320.dp, max = 440.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            color = deskColors.surfaceCard,
            border = BorderStroke(1.dp, deskColors.cardBorder),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    color = if (state.isRunning) activeAccent else deskColors.textSecondary,
                                    shape = CircleShape
                                )
                        )
                        Text(
                            text = statusText,
                            style = TabularNumberTextStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize
                            ),
                            color = deskColors.textSecondary,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = state.formattedTime,
                        style = PomodoroTimerTextStyle.copy(
                            fontSize = if (state.formattedTime.length > 5) 42.sp else 56.sp,
                            lineHeight = if (state.formattedTime.length > 5) 48.sp else 62.sp
                        ),
                        color = deskColors.textPrimary,
                        maxLines = 1
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${state.activeTaskTitle ?: "自由专注"}  ·  今日 ${todayStats.completedPomodoros} 轮",
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                        ),
                        color = deskColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 右侧极简操作按钮组：播放/暂停 + 退出全屏
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onToggleStartPause,
                        modifier = Modifier.size(46.dp),
                        shape = CircleShape,
                        color = activeAccent,
                        shadowElevation = 2.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isRunning) "暂停" else "继续",
                                tint = deskColors.onPrimaryAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onExitPureFullscreen,
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = deskColors.surfaceCardElevated.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, deskColors.cardBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "恢复工作台界面",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // 底部微弱操作提示
        Text(
            text = "轻点背景空白处恢复完整工作台",
            style = MaterialTheme.typography.labelSmall,
            color = deskColors.textSecondary.copy(alpha = 0.65f),
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}
