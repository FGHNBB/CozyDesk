package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.MusicActions

internal enum class DrawerLowerTab {
    PLAYLIST,
    QUEUE
}

/**
 * 音乐台抽屉下区模式切换胶囊：「歌单」与「当前队列」。
 */
@Composable
internal fun DrawerListModeToggle(
    selectedTab: DrawerLowerTab,
    queueSize: Int,
    onSelectTab: (DrawerLowerTab) -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp),
        shape = RoundedCornerShape(11.dp),
        color = deskColors.trackInactive.copy(alpha = 0.56f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                DrawerLowerTab.PLAYLIST to "歌单",
                DrawerLowerTab.QUEUE to "当前队列 ($queueSize)"
            ).forEach { (tab, label) ->
                val selected = selectedTab == tab
                DeskSurface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectTab(tab) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) deskColors.surfaceCardElevated else Color.Transparent
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = TabularNumberTextStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize
                            ),
                            color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 歌单内可折叠搜索框（支持清空与网易云大歌单后台补全细进度提示）。
 */
@Composable
internal fun PlaylistSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    placeholder: String = "搜索歌名或歌手…",
    autoCompleteLoaded: Int = 0,
    autoCompleteTotal: Int = 0,
    showAutoCompleteProgress: Boolean = false
) {
    val deskColors = CozyDeskTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        DeskSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(11.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
            border = BorderStroke(
                1.dp,
                if (query.isNotBlank()) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索曲目",
                    tint = if (query.isNotBlank()) deskColors.primaryAccent else deskColors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            color = deskColors.textPrimary
                        ),
                        cursorBrush = SolidColor(deskColors.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Surface(
                        onClick = onClear,
                        modifier = Modifier.size(22.dp),
                        shape = CircleShape,
                        color = deskColors.trackInactive.copy(alpha = 0.7f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清空搜索词",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showAutoCompleteProgress && autoCompleteTotal > 0) {
            val fraction = (autoCompleteLoaded.toFloat() / autoCompleteTotal.toFloat()).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = deskColors.primaryAccent,
                    trackColor = deskColors.trackInactive.copy(alpha = 0.65f)
                )
                Text(
                    text = "正在补全歌单 $autoCompleteLoaded/$autoCompleteTotal…",
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = deskColors.textSecondary
                )
            }
        }
    }
}

/**
 * 歌单搜索无匹配时的轻量空状态提示 + 一键清空按钮。
 */
@Composable
internal fun EmptySearchMatchCard(
    query: String,
    onClearSearch: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "未找到与「${query.trim()}」匹配的曲目",
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                onClick = onClearSearch,
                shape = RoundedCornerShape(10.dp),
                color = deskColors.primaryAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.48f))
            ) {
                Text(
                    text = "清空搜索",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.primaryAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

/**
 * 专注音乐台下区：「当前播放队列」视图（高亮当前曲目、插播徽标、点选跳转、单曲移出队列与一键清空）。
 */
internal fun LazyListScope.activePlaybackQueueSection(
    musicState: MusicPlayerState,
    musicActions: MusicActions
) {
    val queue = musicState.activeQueue
    val activeIndex = musicState.activeQueueIndex
    val priorityEndIndex = if (activeIndex >= 0 && musicState.priorityNextCount > 0) {
        activeIndex + musicState.priorityNextCount
    } else {
        -1
    }

    item(key = "active_queue_header") {
        val deskColors = CozyDeskTheme.colors
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "当前播放队列 (${queue.size})",
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.titleSmall.fontSize
                ),
                color = deskColors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (queue.isNotEmpty()) {
                Surface(
                    onClick = musicActions::clearQueue,
                    shape = RoundedCornerShape(10.dp),
                    color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "清空队列",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "清空队列",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (queue.isEmpty()) {
        item(key = "active_queue_empty") {
            val deskColors = CozyDeskTheme.colors
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
                border = BorderStroke(1.dp, deskColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = deskColors.primaryAccent.copy(alpha = 0.75f),
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "当前播放队列为空",
                        style = MaterialTheme.typography.titleSmall,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "在歌单中点击曲目播放，或点「下一首播放」加入插播队列",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
            }
        }
    } else {
        itemsIndexed(
            items = queue,
            key = { index, track -> "queue_${track.source.name}_${track.neteaseId ?: track.id}_${track.uri}_$index" }
        ) { index, track ->
            val isCurrent = index == activeIndex
            val isPriorityNext = activeIndex >= 0 && index in (activeIndex + 1)..priorityEndIndex
            PlaybackQueueTrackRow(
                index = index + 1,
                track = track,
                isCurrent = isCurrent,
                isPlaying = isCurrent && musicState.isPlaying,
                isPriorityNext = isPriorityNext,
                onClick = { musicActions.playQueueItemAt(index) },
                onRemove = { musicActions.removeFromQueueAt(index) }
            )
        }
    }
}

@Composable
private fun PlaybackQueueTrackRow(
    index: Int,
    track: AudioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPriorityNext: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val bgColor = if (isCurrent) {
        deskColors.primaryAccent.copy(alpha = 0.14f)
    } else {
        deskColors.surfaceCardElevated.copy(alpha = 0.44f)
    }
    val borderColor = if (isCurrent) {
        deskColors.primaryAccent.copy(alpha = 0.48f)
    } else if (isPriorityNext) {
        deskColors.secondaryAccent.copy(alpha = 0.42f)
    } else {
        deskColors.cardBorder.copy(alpha = 0.55f)
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isCurrent) {
                    PlayingEqualizerIndicator(
                        isAnimating = isPlaying,
                        barColor = deskColors.primaryAccent
                    )
                } else {
                    Text(
                        text = index.toString(),
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                        ),
                        color = deskColors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCurrent) deskColors.primaryAccent else deskColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPriorityNext) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = deskColors.secondaryAccent.copy(alpha = 0.18f),
                            border = BorderStroke(0.8.dp, deskColors.secondaryAccent.copy(alpha = 0.52f))
                        ) {
                            Text(
                                text = "插播",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = deskColors.secondaryAccent,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${track.artist} · ${if (track.source == TrackSource.NETEASE) "网易云" else "本地"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = track.formattedDuration,
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                ),
                color = if (isCurrent) deskColors.primaryAccent else deskColors.textSecondary
            )

            Spacer(modifier = Modifier.width(4.dp))

            Surface(
                onClick = onRemove,
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = Color.Transparent
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "移出当前队列",
                        tint = deskColors.textSecondary.copy(alpha = 0.78f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
