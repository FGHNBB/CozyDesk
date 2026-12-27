package com.cozydesk.app.ui.workspace.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.ui.components.DeskCardContainer
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle

/**
 * 双源音乐播放器卡片（Phase 1 交互占位）。
 * 支持「本地音乐 (SAF)」与「网易云 (自建 API)」双源切换预览。
 */
@Composable
fun MusicPlayerCard(
    state: MusicPlayerPreviewState,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSwitchSource: (MusicSourceType) -> Unit,
    onTogglePlaying: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    DeskCardContainer(
        title = "书桌音乐",
        icon = Icons.Rounded.MusicNote,
        collapsedSummary = if (state.isPlaying) state.trackTitle else "未播放",
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded,
        accentColor = deskColors.primaryAccent,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部双源切换分段胶囊（圆角 12.dp）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                shape = RoundedCornerShape(12.dp),
                color = deskColors.trackInactive.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MusicSourceType.entries.forEach { source ->
                        val selected = state.source == source
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onSwitchSource(source) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) deskColors.surfaceCardElevated else deskColors.trackInactive.copy(alpha = 0f),
                            shadowElevation = if (selected) 1.dp else 0.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = source.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) deskColors.textPrimary else deskColors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 封面与曲目信息
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.primaryAccent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.trackTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = state.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 进度条与等宽时间戳
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = deskColors.primaryAccent,
                    trackColor = deskColors.trackInactive,
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(5.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.currentTimeText,
                        style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = deskColors.textSecondary
                    )
                    Text(
                        text = state.durationText,
                        style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = deskColors.textSecondary
                    )
                }
            }

            // 播控按钮组
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { /* Phase 3 接入上一曲 */ },
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.55f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "上一曲",
                            tint = deskColors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(18.dp))

                Surface(
                    onClick = onTogglePlaying,
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = deskColors.primaryAccent,
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停音乐" else "播放音乐",
                            tint = deskColors.onPrimaryAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(18.dp))

                Surface(
                    onClick = { /* Phase 3 接入下一曲 */ },
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.55f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "下一曲",
                            tint = deskColors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
