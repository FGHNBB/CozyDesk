package com.cozydesk.app.ui.workspace.panels

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.cozydesk.app.domain.model.PlaylistSearchFilter
import com.cozydesk.app.domain.model.formatAudioDuration
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.MusicActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * 专注音乐台上区：双源书桌音乐播放器（圆形黑胶封面旋转、进度条、播控与独立音量）。
 */
@Composable
internal fun MusicPlayerSection(
    musicState: MusicPlayerState,
    musicActions: MusicActions
) {
    val deskColors = CozyDeskTheme.colors
    val motionConfig = LocalDeskMotionConfig.current
    val currentTrack = musicState.currentTrack

    // 播放态唱片缓慢顺滑旋转，暂停时平滑停留在当前角度不回弹（尊重系统「移除动画」）
    val coverRotation = remember { Animatable(0f) }
    LaunchedEffect(musicState.isPlaying, motionConfig.allowMicroAnimations) {
        if (musicState.isPlaying && motionConfig.allowMicroAnimations) {
            while (true) {
                val start = coverRotation.value % 360f
                coverRotation.snapTo(start)
                coverRotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 18_000, easing = LinearEasing)
                )
            }
        }
    }

    // 后台线程安全解码专辑封面，缺失或解码失败时优雅降级为暖色唱片图标
    val artworkBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = currentTrack?.artworkPath
    ) {
        val path = currentTrack?.artworkPath
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    if (file.exists() && file.canRead()) {
                        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                    } else {
                        null
                    }
                }.getOrNull()
            }
        }
    }

    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val sliderValue = if (isSeeking) seekFraction else musicState.progress
    val displayedPositionMs = if (isSeeking && musicState.durationMs > 0L) {
        (seekFraction * musicState.durationMs).toLong()
    } else {
        musicState.positionMs
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 封面（圆形黑胶微旋转）+ 曲名/歌手
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier
                    .size(56.dp)
                    .graphicsLayer { rotationZ = coverRotation.value },
                shape = CircleShape,
                color = deskColors.primaryAccent.copy(alpha = 0.16f),
                border = BorderStroke(
                    width = if (musicState.isPlaying) 1.5.dp else 1.dp,
                    color = if (musicState.isPlaying) {
                        deskColors.primaryAccent.copy(alpha = 0.65f)
                    } else {
                        deskColors.cardBorder
                    }
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val coverUrl = currentTrack?.coverUrl
                    val bitmap = artworkBitmap
                    when {
                        !coverUrl.isNullOrBlank() -> {
                            WarmCoverImage(
                                coverUrl = coverUrl,
                                contentDescription = currentTrack?.title ?: "专辑封面",
                                iconSize = 28.dp
                            )
                        }

                        bitmap != null -> {
                            Image(
                                bitmap = bitmap,
                                contentDescription = currentTrack?.title ?: "专辑封面",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = deskColors.primaryAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // 中心温润黑胶轴心小点
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(deskColors.surfaceCardElevated, CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentTrack?.title ?: if (musicState.source == MusicSourceType.NETEASE) {
                        "尚未选择网易云曲目"
                    } else {
                        "尚未选择本地曲目"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = deskColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = currentTrack?.artist ?: if (musicState.source == MusicSourceType.NETEASE) {
                        "在下方选择歌单曲目即可开始播放"
                    } else {
                        "点击下方「+ 导入音乐」添加书桌曲库"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 可拖拽播放进度条 + tnum 等宽时间戳
        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = sliderValue.coerceIn(0f, 1f),
                onValueChange = { fraction ->
                    isSeeking = true
                    seekFraction = fraction
                },
                onValueChangeFinished = {
                    if (musicState.durationMs > 0L) {
                        musicActions.seekTo((seekFraction * musicState.durationMs).toLong())
                    }
                    isSeeking = false
                },
                enabled = currentTrack != null && musicState.durationMs > 0L,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                colors = SliderDefaults.colors(
                    thumbColor = deskColors.primaryAccent,
                    activeTrackColor = deskColors.primaryAccent,
                    inactiveTrackColor = deskColors.trackInactive,
                    disabledThumbColor = deskColors.textSecondary.copy(alpha = 0.4f),
                    disabledActiveTrackColor = deskColors.trackInactive,
                    disabledInactiveTrackColor = deskColors.trackInactive.copy(alpha = 0.6f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatAudioDuration(displayedPositionMs),
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = deskColors.textSecondary
                )
                Text(
                    text = musicState.formattedDuration,
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = deskColors.textSecondary
                )
            }
        }

        // 播放控制栏：循环模式 / 上一曲 / 播放暂停主圆钮 / 下一曲
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val repeatIcon = when (musicState.repeatMode) {
                PlaybackRepeatMode.LIST_LOOP -> Icons.Rounded.Repeat
                PlaybackRepeatMode.SINGLE_LOOP -> Icons.Rounded.RepeatOne
                PlaybackRepeatMode.SHUFFLE -> Icons.Rounded.Shuffle
            }
            Surface(
                onClick = musicActions::cycleRepeatMode,
                modifier = Modifier.size(34.dp),
                shape = CircleShape,
                color = deskColors.trackInactive.copy(alpha = 0.55f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = musicState.repeatMode.label,
                        tint = deskColors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    onClick = musicActions::skipPrevious,
                    enabled = musicState.hasActiveQueue,
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.58f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "上一曲",
                            tint = if (musicState.hasActiveQueue) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = musicActions::togglePlayPause,
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = deskColors.primaryAccent,
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (musicState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (musicState.isPlaying) "暂停" else "播放",
                            tint = deskColors.onPrimaryAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Surface(
                    onClick = musicActions::skipNext,
                    enabled = musicState.hasActiveQueue,
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.58f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "下一曲",
                            tint = if (musicState.hasActiveQueue) deskColors.textPrimary else deskColors.textSecondary.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 右侧平衡显示当前循环模式简标
            Text(
                text = when (musicState.repeatMode) {
                    PlaybackRepeatMode.LIST_LOOP -> "循环"
                    PlaybackRepeatMode.SINGLE_LOOP -> "单曲"
                    PlaybackRepeatMode.SHUFFLE -> "随机"
                },
                style = MaterialTheme.typography.labelSmall,
                color = deskColors.textSecondary
            )
        }

        // 音乐独立音量调节条
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val volIcon = when {
                musicState.volume <= 0.01f -> Icons.AutoMirrored.Rounded.VolumeOff
                musicState.volume < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            Icon(
                imageVector = volIcon,
                contentDescription = "音乐音量",
                tint = deskColors.textSecondary,
                modifier = Modifier.size(17.dp)
            )
            Slider(
                value = musicState.volume.coerceIn(0f, 1f),
                onValueChange = musicActions::setVolume,
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp),
                colors = SliderDefaults.colors(
                    thumbColor = deskColors.primaryAccent,
                    activeTrackColor = deskColors.primaryAccent,
                    inactiveTrackColor = deskColors.trackInactive
                )
            )
            Text(
                text = "${(musicState.volume * 100).roundToInt()}%",
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                ),
                color = deskColors.textSecondary,
                modifier = Modifier.width(34.dp)
            )
        }
    }
}

/**
 * 专注音乐台下区（本地歌源）：SAF 目录筛选、单曲/目录导入、扫描态与本地曲目列表。
 */
internal fun LazyListScope.localMusicPlaylistSection(
    musicState: MusicPlayerState,
    musicActions: MusicActions,
    isSearchOpen: Boolean = false,
    searchQuery: String = "",
    onToggleSearch: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onClearSearch: () -> Unit = {}
) {
    val folderFilteredTracks = musicState.filteredPlaylist
    val displayedTracks = PlaylistSearchFilter.filterTracks(folderFilteredTracks, searchQuery)
    val isFilteringBySearch = searchQuery.isNotBlank()

    item(key = "playlist_header") {
        val deskColors = CozyDeskTheme.colors
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFilteringBySearch) {
                        "本地歌单 (${displayedTracks.size}/${folderFilteredTracks.size})"
                    } else {
                        "本地歌单 (${folderFilteredTracks.size})"
                    },
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.titleSmall.fontSize
                    ),
                    color = deskColors.textPrimary,
                    modifier = Modifier.weight(1f)
                )

                // 歌单内搜歌折叠按钮
                Surface(
                    onClick = onToggleSearch,
                    modifier = Modifier.size(28.dp),
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSearchOpen || isFilteringBySearch) {
                        deskColors.primaryAccent.copy(alpha = 0.18f)
                    } else {
                        deskColors.surfaceCardElevated.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSearchOpen || isFilteringBySearch) {
                            deskColors.primaryAccent.copy(alpha = 0.50f)
                        } else {
                            deskColors.cardBorder
                        }
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜索本地歌单",
                            tint = if (isSearchOpen || isFilteringBySearch) {
                                deskColors.primaryAccent
                            } else {
                                deskColors.textSecondary
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // 次要按钮：导入单曲
                Surface(
                    onClick = musicActions::importSingleMusicFiles,
                    shape = RoundedCornerShape(10.dp),
                    color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = "导入单曲文件",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "单曲",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // 高亮主按钮：+ 导入音乐（SAF 文件夹选择）
                Surface(
                    onClick = musicActions::importMusicFolder,
                    shape = RoundedCornerShape(10.dp),
                    color = deskColors.primaryAccent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.50f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "导入音乐文件夹",
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "导入音乐",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.primaryAccent
                        )
                    }
                }
            }

            if (isSearchOpen) {
                PlaylistSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    onClear = onClearSearch,
                    placeholder = "搜索本地曲名或歌手…"
                )
            }

            // 文件夹筛选横向胶囊（已授权目录 >= 1 时显示）
            if (musicState.authorizedFolders.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "folder_all") {
                        FolderFilterChip(
                            label = "全部",
                            selected = musicState.selectedFolderUri == null,
                            onClick = { musicActions.selectFolderFilter(null) }
                        )
                    }
                    items(musicState.authorizedFolders, key = { it.uri }) { folder ->
                        FolderFilterChip(
                            label = folder.displayName,
                            selected = musicState.selectedFolderUri == folder.uri,
                            onClick = { musicActions.selectFolderFilter(folder.uri) }
                        )
                    }
                }
            }
        }
    }

    if (musicState.isScanning) {
        item(key = "playlist_scanning") {
            val deskColors = CozyDeskTheme.colors
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = deskColors.surfaceCardElevated.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, deskColors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = deskColors.primaryAccent,
                        trackColor = deskColors.trackInactive
                    )
                    Text(
                        text = "正在扫描本地音频与专辑封面…",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
            }
        }
    }

    if (folderFilteredTracks.isEmpty() && !musicState.isScanning) {
        item(key = "playlist_empty") {
            EmptyLocalPlaylistCard(
                hasAuthorizedFolders = musicState.authorizedFolders.isNotEmpty(),
                onImportFolder = musicActions::importMusicFolder,
                onImportSingleFiles = musicActions::importSingleMusicFiles
            )
        }
    } else if (displayedTracks.isEmpty() && isFilteringBySearch) {
        item(key = "local_search_empty") {
            EmptySearchMatchCard(
                query = searchQuery,
                onClearSearch = onClearSearch
            )
        }
    } else {
        itemsIndexed(
            items = displayedTracks,
            key = { index, track -> "${track.id}_${track.uri}_$index" }
        ) { index, track ->
            val isCurrent = musicState.currentTrack?.let { current ->
                current.uri == track.uri || (current.id != 0L && current.id == track.id)
            } == true
            LocalTrackRow(
                index = index + 1,
                track = track,
                isCurrent = isCurrent,
                isPlaying = isCurrent && musicState.isPlaying,
                onClick = { musicActions.playTrack(track) },
                onPlayNext = { musicActions.playNext(track) },
                onDelete = { musicActions.deleteLocalTrack(track) }
            )
        }
    }
}

@Composable
internal fun WarmCoverImage(
    coverUrl: String?,
    contentDescription: String,
    iconSize: Dp = 28.dp
) {
    val deskColors = CozyDeskTheme.colors
    var isLoaded by remember(coverUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (!isLoaded) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = deskColors.primaryAccent,
                modifier = Modifier.size(iconSize)
            )
        }
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverUrl)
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
private fun FolderFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            deskColors.primaryAccent.copy(alpha = 0.20f)
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            1.dp,
            if (selected) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder.copy(alpha = 0.7f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun EmptyLocalPlaylistCard(
    hasAuthorizedFolders: Boolean,
    onImportFolder: () -> Unit,
    onImportSingleFiles: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = deskColors.primaryAccent.copy(alpha = 0.8f),
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAuthorizedFolders) "当前筛选目录下暂无音频" else "还没有本地专注歌单",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "支持 MP3 / FLAC / WAV / M4A / OGG，选择文件夹后离线持久播放",
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onImportFolder,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = deskColors.primaryAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("导入音乐文件夹", style = MaterialTheme.typography.labelMedium)
                }

                Surface(
                    onClick = onImportSingleFiles,
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.surfaceCard,
                    border = BorderStroke(1.dp, deskColors.cardBorder)
                ) {
                    Text(
                        text = "选单曲",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalTrackRow(
    index: Int,
    track: AudioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onDelete: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val bgColor = if (isCurrent) {
        deskColors.primaryAccent.copy(alpha = 0.14f)
    } else {
        deskColors.surfaceCardElevated.copy(alpha = 0.44f)
    }
    val borderColor = if (isCurrent) {
        deskColors.primaryAccent.copy(alpha = 0.48f)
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
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCurrent) deskColors.primaryAccent else deskColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = track.formattedDuration,
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                ),
                color = if (isCurrent) deskColors.primaryAccent else deskColors.textSecondary
            )

            Spacer(modifier = Modifier.width(4.dp))

            Surface(
                onClick = onPlayNext,
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = Color.Transparent
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "下一首播放",
                        tint = deskColors.textSecondary.copy(alpha = 0.82f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            Surface(
                onClick = onDelete,
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = Color.Transparent
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "删除单曲",
                        tint = deskColors.textSecondary.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
