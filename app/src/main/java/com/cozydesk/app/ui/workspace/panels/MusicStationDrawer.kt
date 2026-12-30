package com.cozydesk.app.ui.workspace.panels

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.PlaybackRepeatMode
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.domain.model.WhiteNoiseTrack
import com.cozydesk.app.domain.model.formatAudioDuration
import com.cozydesk.app.ui.components.LocalOverlayMenuController
import com.cozydesk.app.ui.components.OverlayMenuRequest
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 右侧一体化磨砂专注音乐台抽屉（宽 368.dp，整栏统一 LazyColumn 顺滑滚动）：
 * 1. 上区：双源书桌音乐播放器（本地 SAF 与网易云直连共用播放控制与封面展示）；
 * 2. 中区：6 路自然白噪音混音器（2x3 紧凑独立滑块网格 + 白噪音总音量 + 一键关闭）；
 * 3. 下区：双源歌单列表（本地歌源 SAF 筛选与导入 / 网易云扫码登录、横向歌单与曲目列表）。
 */
@Composable
fun MusicStationDrawer(
    musicState: MusicPlayerState,
    whiteNoiseState: WhiteNoiseState,
    neteaseState: NeteaseUiState,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectMusicSource: (MusicSourceType) -> Unit,
    onImportMusicFolder: () -> Unit,
    onImportSingleMusicFiles: () -> Unit,
    onSelectFolderFilter: (String?) -> Unit,
    onPlayTrack: (AudioTrack) -> Unit,
    onDeleteLocalTrack: (AudioTrack) -> Unit,
    onToggleMusicPlayPause: () -> Unit,
    onSeekMusic: (Long) -> Unit,
    onSkipMusicNext: () -> Unit,
    onSkipMusicPrevious: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onToggleWhiteNoise: (WhiteNoiseId) -> Unit,
    onWhiteNoiseVolumeChange: (WhiteNoiseId, Float) -> Unit,
    onWhiteNoiseMasterVolumeChange: (Float) -> Unit,
    onToggleAllWhiteNoise: () -> Unit,
    whiteNoisePresets: List<WhiteNoisePresetSlot>,
    activeWhiteNoisePresetSlot: Int?,
    lastWhiteNoiseToggleSnapshot: WhiteNoiseSnapshot?,
    onSelectWhiteNoisePreset: (Int) -> Unit,
    onSaveWhiteNoisePreset: (Int) -> Unit,
    onClearWhiteNoisePreset: (Int) -> Unit,
    onOpenNeteaseQrLogin: () -> Unit,
    onSelectNeteasePlaylist: (Long) -> Unit,
    onRefreshNeteasePlaylists: () -> Unit,
    onPlayNeteaseTrack: (AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val filteredTracks = musicState.filteredPlaylist
    val neteaseAccount = neteaseState.account
    val isNeteaseConnected = neteaseAccount.isLoggedIn ||
        neteaseAccount.isPublicUidOnly ||
        neteaseAccount.uid != null

    Surface(
        modifier = modifier
            .fillMaxHeight(),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder),
        shadowElevation = 0.dp
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // === 顶部标题 + 关闭 + 双源切换 ===
            item(key = "drawer_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(30.dp),
                            shape = CircleShape,
                            color = deskColors.primaryAccent.copy(alpha = 0.16f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = deskColors.primaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "专注音乐台",
                            style = MaterialTheme.typography.titleMedium,
                            color = deskColors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = onClose,
                            modifier = Modifier.size(28.dp),
                            shape = CircleShape,
                            color = deskColors.trackInactive.copy(alpha = 0.65f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "收起专注音乐台",
                                    tint = deskColors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // 双源切换胶囊：网易云音乐 | 本地歌源
                    SourceSwitcherCapsule(
                        selectedSource = musicState.source,
                        onSelectSource = onSelectMusicSource
                    )
                }
            }

            // === 上区：双源播放器正文 ===
            item(key = "music_player_section") {
                LocalMusicPlayerSection(
                    musicState = musicState,
                    onTogglePlayPause = onToggleMusicPlayPause,
                    onSeekMusic = onSeekMusic,
                    onSkipNext = onSkipMusicNext,
                    onSkipPrevious = onSkipMusicPrevious,
                    onCycleRepeatMode = onCycleRepeatMode,
                    onVolumeChange = onMusicVolumeChange
                )
            }

            item(key = "divider_mixer") {
                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))
            }

            // === 中区：自然白噪音混音器（2x3 网格 + 总音量）===
            item(key = "white_noise_section") {
                WhiteNoiseMixerSection(
                    state = whiteNoiseState,
                    presets = whiteNoisePresets,
                    activePresetSlot = activeWhiteNoisePresetSlot,
                    lastToggleSnapshot = lastWhiteNoiseToggleSnapshot,
                    onToggleNoise = onToggleWhiteNoise,
                    onVolumeChange = onWhiteNoiseVolumeChange,
                    onMasterVolumeChange = onWhiteNoiseMasterVolumeChange,
                    onToggleAll = onToggleAllWhiteNoise,
                    onSelectPreset = onSelectWhiteNoisePreset,
                    onSavePreset = onSaveWhiteNoisePreset,
                    onClearPreset = onClearWhiteNoisePreset
                )
            }

            // === 下区：按当前音源展示本地歌单或网易云直连体验 ===
            item(key = "divider_playlist") {
                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))
            }

            if (musicState.source == MusicSourceType.LOCAL) {
                item(key = "playlist_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "本地歌单 (${filteredTracks.size})",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.titleSmall.fontSize
                                ),
                                color = deskColors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )

                            // 次要按钮：导入单曲
                            Surface(
                                onClick = onImportSingleMusicFiles,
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
                                onClick = onImportMusicFolder,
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
                                        onClick = { onSelectFolderFilter(null) }
                                    )
                                }
                                items(musicState.authorizedFolders, key = { it.uri }) { folder ->
                                    FolderFilterChip(
                                        label = folder.displayName,
                                        selected = musicState.selectedFolderUri == folder.uri,
                                        onClick = { onSelectFolderFilter(folder.uri) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (musicState.isScanning) {
                    item(key = "playlist_scanning") {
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

                if (filteredTracks.isEmpty() && !musicState.isScanning) {
                    item(key = "playlist_empty") {
                        EmptyLocalPlaylistCard(
                            hasAuthorizedFolders = musicState.authorizedFolders.isNotEmpty(),
                            onImportFolder = onImportMusicFolder,
                            onImportSingleFiles = onImportSingleMusicFiles
                        )
                    }
                } else {
                    itemsIndexed(
                        items = filteredTracks,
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
                            onClick = { onPlayTrack(track) },
                            onDelete = { onDeleteLocalTrack(track) }
                        )
                    }
                }
            } else {
                // === 网易云直连体验 ===
                if (!isNeteaseConnected) {
                    if (!neteaseState.errorMessage.isNullOrBlank()) {
                        item(key = "netease_disconnected_error") {
                            NeteaseErrorBannerCard(
                                message = neteaseState.errorMessage,
                                isRiskControl = neteaseState.isRiskControlError,
                                onRetry = onOpenNeteaseQrLogin,
                                onOpenSettings = onOpenSettings
                            )
                        }
                    }

                    item(key = "netease_onboarding") {
                        NeteaseOnboardingCard(
                            onOpenQrLogin = onOpenNeteaseQrLogin,
                            onOpenSettings = onOpenSettings
                        )
                    }
                } else {
                    item(key = "netease_account_header") {
                        NeteaseAccountHeaderBar(
                            neteaseState = neteaseState,
                            onRefreshPlaylists = onRefreshNeteasePlaylists
                        )
                    }

                    if (!neteaseState.errorMessage.isNullOrBlank()) {
                        item(key = "netease_error_banner") {
                            NeteaseErrorBannerCard(
                                message = neteaseState.errorMessage,
                                isRiskControl = neteaseState.isRiskControlError,
                                onRetry = {
                                    val selectedId = neteaseState.selectedPlaylistId
                                    if (neteaseState.playlists.isEmpty() || selectedId == null) {
                                        onRefreshNeteasePlaylists()
                                    } else {
                                        onSelectNeteasePlaylist(selectedId)
                                    }
                                },
                                onOpenSettings = onOpenSettings
                            )
                        }
                    }

                    // 横向用户歌单卡片区
                    item(key = "netease_playlists_strip") {
                        when {
                            neteaseState.isLoadingPlaylists && neteaseState.playlists.isEmpty() -> {
                                NeteaseLoadingRowCard(message = "正在同步网易云歌单…")
                            }

                            neteaseState.playlists.isEmpty() -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
                                    border = BorderStroke(1.dp, deskColors.cardBorder)
                                ) {
                                    Text(
                                        text = "暂未获取到可展示歌单，可点击上方刷新或前往设置检查账号状态。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = deskColors.textSecondary,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }

                            else -> {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = neteaseState.playlists,
                                        key = { it.id }
                                    ) { playlist ->
                                        NeteasePlaylistCard(
                                            playlist = playlist,
                                            isSelected = playlist.id == neteaseState.selectedPlaylistId,
                                            onClick = { onSelectNeteasePlaylist(playlist.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 当前选中歌单标题与曲目计数
                    item(key = "netease_tracks_header") {
                        val selectedName = neteaseState.playlists
                            .firstOrNull { it.id == neteaseState.selectedPlaylistId }
                            ?.name
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedName ?: "歌单曲目",
                                style = MaterialTheme.typography.titleSmall,
                                color = deskColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (
                                    neteaseState.isLoadingMoreTracks &&
                                    neteaseState.totalPlaylistTrackCount > neteaseState.tracks.size
                                ) {
                                    "${neteaseState.tracks.size}/${neteaseState.totalPlaylistTrackCount} 首"
                                } else {
                                    "${neteaseState.tracks.size} 首"
                                },
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = deskColors.textSecondary
                            )
                        }
                    }

                    if (neteaseState.isLoadingTracks) {
                        item(key = "netease_tracks_loading") {
                            NeteaseLoadingRowCard(message = "正在加载歌单曲目…")
                        }
                    } else if (neteaseState.tracks.isEmpty()) {
                        item(key = "netease_tracks_empty") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = deskColors.surfaceCardElevated.copy(alpha = 0.56f),
                                border = BorderStroke(1.dp, deskColors.cardBorder)
                            ) {
                                Text(
                                    text = if (neteaseState.selectedPlaylistId == null) {
                                        "请选择上方歌单查看曲目"
                                    } else {
                                        "该歌单暂无可播放曲目"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = deskColors.textSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = neteaseState.tracks,
                            key = { index, track -> "netease_${track.neteaseId ?: track.id}_$index" }
                        ) { index, track ->
                            val isCurrent = musicState.currentTrack?.let { current ->
                                (track.neteaseId != null && current.neteaseId == track.neteaseId) ||
                                    (current.uri.isNotBlank() && current.uri == track.uri)
                            } == true
                            NeteaseTrackRow(
                                index = index + 1,
                                track = track,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && musicState.isPlaying,
                                onClick = { onPlayNeteaseTrack(track) }
                            )
                        }
                        if (neteaseState.isLoadingMoreTracks) {
                            item(key = "netease_tracks_loading_more") {
                                val message = if (
                                    neteaseState.totalPlaylistTrackCount > neteaseState.tracks.size
                                ) {
                                    "正在后台加载剩余曲目 (${neteaseState.tracks.size}/${neteaseState.totalPlaylistTrackCount})…"
                                } else {
                                    "正在后台加载剩余曲目…"
                                }
                                NeteaseLoadingRowCard(message = message)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceSwitcherCapsule(
    selectedSource: MusicSourceType,
    onSelectSource: (MusicSourceType) -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        shape = RoundedCornerShape(12.dp),
        color = deskColors.trackInactive.copy(alpha = 0.68f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                MusicSourceType.NETEASE to "网易云音乐",
                MusicSourceType.LOCAL to "本地歌源"
            ).forEach { (source, label) ->
                val selected = selectedSource == source
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelectSource(source) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                    shadowElevation = 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NeteaseOnboardingCard(
    onOpenQrLogin: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, deskColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = deskColors.primaryAccent.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CloudQueue,
                        contentDescription = null,
                        tint = deskColors.primaryAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "网易云音乐直连",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "客户端直连同步你的学习歌单，无需自建服务器；断网或受限时本地歌源与白噪音混音不受影响。",
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenQrLogin,
                modifier = Modifier.fillMaxWidth(),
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
                Text(
                    text = "网易云扫码登录",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "填 UID / 手动 Cookie",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun NeteaseAccountHeaderBar(
    neteaseState: NeteaseUiState,
    onRefreshPlaylists: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val account = neteaseState.account
    val displayTitle = when {
        !account.nickname.isNullOrBlank() -> account.nickname
        account.uid != null -> "公开 UID: ${account.uid}"
        else -> "网易云歌单"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(30.dp),
            shape = CircleShape,
            color = deskColors.primaryAccent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            WarmAvatarImage(
                url = account.avatarUrl,
                contentDescription = displayTitle
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = if (account.nickname.isNullOrBlank()) {
                    TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize)
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = deskColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (account.isLoggedIn) {
                    "已登录 · ${neteaseState.playlists.size} 个歌单"
                } else {
                    "公开只读 · ${neteaseState.playlists.size} 个歌单"
                },
                style = TabularNumberTextStyle.copy(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                ),
                color = deskColors.textSecondary
            )
        }
        Surface(
            onClick = onRefreshPlaylists,
            enabled = !neteaseState.isLoadingPlaylists,
            shape = RoundedCornerShape(10.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, deskColors.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (neteaseState.isLoadingPlaylists) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = deskColors.primaryAccent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "刷新网易云歌单",
                        tint = deskColors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = if (neteaseState.isLoadingPlaylists) "刷新中" else "刷新",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun NeteaseErrorBannerCard(
    message: String,
    isRiskControl: Boolean,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = deskColors.primaryAccent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = deskColors.primaryAccent,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "本地歌源与白噪音混音不受影响",
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRiskControl) {
                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(9.dp),
                        color = deskColors.surfaceCardElevated,
                        border = BorderStroke(1.dp, deskColors.cardBorder)
                    ) {
                        Text(
                            text = "备选登录设置",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Surface(
                    onClick = onRetry,
                    shape = RoundedCornerShape(9.dp),
                    color = deskColors.primaryAccent.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "重试",
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "重试",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.primaryAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NeteaseLoadingRowCard(message: String) {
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
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary
            )
        }
    }
}

@Composable
private fun NeteasePlaylistCard(
    playlist: NeteasePlaylist,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.width(176.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) {
            deskColors.primaryAccent.copy(alpha = 0.14f)
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.56f)
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) deskColors.primaryAccent else deskColors.cardBorder.copy(alpha = 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(10.dp),
                color = deskColors.primaryAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.7f))
            ) {
                WarmCoverImage(
                    coverUrl = playlist.coverUrl,
                    contentDescription = playlist.name,
                    iconSize = 24.dp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) deskColors.primaryAccent else deskColors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${playlist.trackCount} 首",
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = deskColors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NeteaseTrackRow(
    index: Int,
    track: AudioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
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
                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                    if (track.isVipOnly) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = deskColors.primaryAccent.copy(alpha = 0.18f),
                            border = BorderStroke(0.8.dp, deskColors.primaryAccent.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "VIP",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = deskColors.primaryAccent,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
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
        }
    }
}

@Composable
private fun WarmCoverImage(
    coverUrl: String?,
    contentDescription: String,
    iconSize: androidx.compose.ui.unit.Dp = 28.dp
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
private fun WarmAvatarImage(
    url: String?,
    contentDescription: String
) {
    val deskColors = CozyDeskTheme.colors
    var isLoaded by remember(url) { mutableStateOf(false) }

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
                modifier = Modifier.size(16.dp)
            )
        }
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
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
private fun LocalMusicPlayerSection(
    musicState: MusicPlayerState,
    onTogglePlayPause: () -> Unit,
    onSeekMusic: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onVolumeChange: (Float) -> Unit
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
                        onSeekMusic((seekFraction * musicState.durationMs).toLong())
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
                onClick = onCycleRepeatMode,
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
                    onClick = onSkipPrevious,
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
                    onClick = onTogglePlayPause,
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
                    onClick = onSkipNext,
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
                onValueChange = onVolumeChange,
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

@Composable
private fun WhiteNoiseMixerSection(
    state: WhiteNoiseState,
    presets: List<WhiteNoisePresetSlot>,
    activePresetSlot: Int?,
    lastToggleSnapshot: WhiteNoiseSnapshot?,
    onToggleNoise: (WhiteNoiseId) -> Unit,
    onVolumeChange: (WhiteNoiseId, Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onToggleAll: () -> Unit,
    onSelectPreset: (Int) -> Unit,
    onSavePreset: (Int) -> Unit,
    onClearPreset: (Int) -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    val orderedTracks = remember(state.tracks) {
        WhiteNoiseId.entries.map { id -> state.trackOf(id) }
    }
    val overlayMenuController = LocalOverlayMenuController.current
    val presetMenuId = "white_noise_preset_menu"
    var presetAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    val presetMenuExpanded = overlayMenuController?.activeRequest?.id == presetMenuId

    val latestPresets by rememberUpdatedState(presets)
    val latestActivePresetSlot by rememberUpdatedState(activePresetSlot)
    val latestHasActiveTrack by rememberUpdatedState(state.hasActiveTrack)
    val latestOnSelectPreset by rememberUpdatedState(onSelectPreset)
    val latestOnSavePreset by rememberUpdatedState(onSavePreset)
    val latestOnClearPreset by rememberUpdatedState(onClearPreset)

    val activeSlot = activePresetSlot?.let { idx -> presets.getOrNull(idx) }
    val canRestore = lastToggleSnapshot?.hasActiveTrack == true || (activeSlot != null && !activeSlot.isEmpty)
    val toggleEnabled = state.hasActiveTrack || canRestore

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = deskColors.secondaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "自然白噪音",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // 紧凑型 5 槽位预设菜单按钮（位于一键切换按钮左侧，展开同窗口毛玻璃二级菜单）
            Box {
                val presetHighlighted = presetMenuExpanded || activePresetSlot != null
                Surface(
                    onClick = {
                        val controller = overlayMenuController ?: return@Surface
                        if (presetMenuExpanded) {
                            controller.dismiss(presetMenuId)
                        } else {
                            controller.show(
                                OverlayMenuRequest(
                                    id = presetMenuId,
                                    anchorBoundsInRoot = presetAnchorBounds,
                                    width = 276.dp,
                                    alignEnd = true,
                                    offsetY = 6.dp
                                ) { dismiss ->
                                    val menuColors = CozyDeskTheme.colors
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "白噪音预设 · 手动保存",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = menuColors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                        latestPresets.forEach { slot ->
                                            WhiteNoisePresetMenuRow(
                                                slot = slot,
                                                isSelected = latestActivePresetSlot == slot.index,
                                                canSaveCurrent = latestHasActiveTrack,
                                                onSelect = {
                                                    latestOnSelectPreset(slot.index)
                                                    if (!slot.isEmpty) {
                                                        dismiss()
                                                    }
                                                },
                                                onSave = { latestOnSavePreset(slot.index) },
                                                onClear = { latestOnClearPreset(slot.index) }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier.onGloballyPositioned { coords ->
                        val bounds = coords.boundsInRoot()
                        presetAnchorBounds = bounds
                        overlayMenuController?.updateAnchorIfActive(presetMenuId, bounds)
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (presetHighlighted) {
                        deskColors.surfaceCardElevated
                    } else {
                        deskColors.trackInactive.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (presetMenuExpanded) {
                            deskColors.secondaryAccent.copy(alpha = 0.65f)
                        } else {
                            deskColors.cardBorder.copy(alpha = 0.72f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(start = 7.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmarks,
                            contentDescription = "白噪音预设",
                            tint = if (presetHighlighted) deskColors.secondaryAccent else deskColors.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = activePresetSlot?.let { "预设${it + 1}" } ?: "预设",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (presetHighlighted) deskColors.textPrimary else deskColors.textSecondary,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = null,
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // 一键切换：有播放 -> 一键关闭并记忆快照；静音 -> 一键恢复上次状态
            Surface(
                onClick = onToggleAll,
                enabled = toggleEnabled,
                shape = RoundedCornerShape(10.dp),
                color = when {
                    state.hasActiveTrack -> deskColors.secondaryAccent.copy(alpha = 0.18f)
                    canRestore -> deskColors.primaryAccent.copy(alpha = 0.16f)
                    else -> deskColors.trackInactive.copy(alpha = 0.50f)
                }
            ) {
                val contentTint = when {
                    state.hasActiveTrack -> deskColors.secondaryAccent
                    canRestore -> deskColors.primaryAccent
                    else -> deskColors.textSecondary.copy(alpha = 0.55f)
                }
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (state.hasActiveTrack) {
                            Icons.Rounded.PowerSettingsNew
                        } else {
                            Icons.Rounded.Restore
                        },
                        contentDescription = if (state.hasActiveTrack) "一键关闭白噪音" else "一键恢复白噪音",
                        tint = contentTint,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (state.hasActiveTrack) "关闭" else "恢复",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentTint,
                        maxLines = 1
                    )
                }
            }
        }

        // 2 列 × 3 行 紧凑白噪音卡片网格
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            orderedTracks.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { track ->
                        WhiteNoiseMixerTile(
                            track = track,
                            onToggle = { onToggleNoise(track.id) },
                            onVolumeChange = { volume -> onVolumeChange(track.id, volume) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // 白噪音总音量
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "白噪音总音量",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
                Slider(
                    value = state.masterVolume.coerceIn(0f, 1f),
                    onValueChange = onMasterVolumeChange,
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = deskColors.secondaryAccent,
                        activeTrackColor = deskColors.secondaryAccent,
                        inactiveTrackColor = deskColors.trackInactive
                    )
                )
                Text(
                    text = "${(state.masterVolume * 100).roundToInt()}%",
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = deskColors.textSecondary,
                    modifier = Modifier.width(34.dp)
                )
            }
        }
    }
}

@Composable
private fun WhiteNoiseMixerTile(
    track: WhiteNoiseTrack,
    onToggle: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val motionConfig = LocalDeskMotionConfig.current

    // 白噪音激活态微光呼吸边框（尊重系统「移除动画」）
    val activeBorderAlpha = if (track.isEnabled && motionConfig.allowMicroAnimations) {
        val transition = rememberInfiniteTransition(label = "noiseGlow_${track.id.id}")
        val animated by transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.84f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "noiseBorderAlpha_${track.id.id}"
        )
        animated
    } else {
        0.58f
    }

    val containerColor = if (track.isEnabled) {
        deskColors.secondaryAccent.copy(alpha = 0.16f)
    } else {
        deskColors.surfaceCardElevated.copy(alpha = 0.52f)
    }
    val borderColor = if (track.isEnabled) {
        deskColors.secondaryAccent.copy(alpha = activeBorderAlpha)
    } else {
        deskColors.cardBorder.copy(alpha = 0.7f)
    }
    val displayedVol = if (track.isEnabled) track.volume.coerceIn(0f, 1f) else 0f

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(13.dp),
        color = containerColor,
        border = BorderStroke(if (track.isEnabled) 1.25.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggle)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = whiteNoiseIcon(track.id),
                    contentDescription = track.id.displayName,
                    tint = if (track.isEnabled) deskColors.secondaryAccent else deskColors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = track.id.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (track.isEnabled) deskColors.textPrimary else deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(displayedVol * 100).roundToInt()}%",
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = if (track.isEnabled) deskColors.secondaryAccent else deskColors.textSecondary.copy(alpha = 0.72f)
                )
            }

            Slider(
                value = displayedVol,
                onValueChange = onVolumeChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                colors = SliderDefaults.colors(
                    thumbColor = if (track.isEnabled) deskColors.secondaryAccent else deskColors.textSecondary,
                    activeTrackColor = deskColors.secondaryAccent,
                    inactiveTrackColor = deskColors.trackInactive
                )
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
                onClick = onDelete,
                modifier = Modifier.size(32.dp),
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

@Composable
private fun PlayingEqualizerIndicator(
    isAnimating: Boolean,
    barColor: Color
) {
    val allowMotion = LocalDeskMotionConfig.current.allowMicroAnimations
    if (!isAnimating || !allowMotion) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = "当前曲目",
            tint = barColor,
            modifier = Modifier.size(16.dp)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "eqBars")
    val h1 by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqBar1"
    )
    val h2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqBar2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(470, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqBar3"
    )

    Row(
        modifier = Modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(h1, h2, h3).forEach { ratio ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(ratio)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

private fun whiteNoiseIcon(id: WhiteNoiseId): ImageVector = when (id) {
    WhiteNoiseId.RAIN -> Icons.Rounded.WaterDrop
    WhiteNoiseId.FIREPLACE -> Icons.Rounded.LocalFireDepartment
    WhiteNoiseId.WIND -> Icons.Rounded.Air
    WhiteNoiseId.PENCIL -> Icons.Rounded.Edit
    WhiteNoiseId.NIGHT_CRICKETS -> Icons.Rounded.NightsStay
    WhiteNoiseId.CAFE -> Icons.Rounded.LocalCafe
}

@Composable
private fun WhiteNoisePresetMenuRow(
    slot: WhiteNoisePresetSlot,
    isSelected: Boolean,
    canSaveCurrent: Boolean,
    onSelect: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = if (isSelected) {
            deskColors.secondaryAccent.copy(alpha = 0.14f)
        } else {
            deskColors.surfaceCardElevated.copy(alpha = 0.52f)
        },
        border = BorderStroke(
            1.dp,
            if (isSelected) {
                deskColors.secondaryAccent.copy(alpha = 0.55f)
            } else {
                deskColors.cardBorder.copy(alpha = 0.65f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(
                modifier = Modifier.size(22.dp),
                shape = CircleShape,
                color = if (isSelected) {
                    deskColors.secondaryAccent
                } else {
                    deskColors.trackInactive.copy(alpha = 0.78f)
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${slot.index + 1}",
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                        ),
                        color = if (isSelected) deskColors.onPrimaryAccent else deskColors.textSecondary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slot.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = slot.summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (slot.isEmpty) {
                        deskColors.textSecondary.copy(alpha = 0.68f)
                    } else {
                        deskColors.textSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 手动保存按钮
            Surface(
                onClick = onSave,
                enabled = canSaveCurrent,
                shape = RoundedCornerShape(8.dp),
                color = if (canSaveCurrent) {
                    deskColors.primaryAccent.copy(alpha = 0.16f)
                } else {
                    deskColors.trackInactive.copy(alpha = 0.45f)
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = "保存到${slot.label}",
                        tint = if (canSaveCurrent) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.textSecondary.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "保存",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canSaveCurrent) {
                            deskColors.primaryAccent
                        } else {
                            deskColors.textSecondary.copy(alpha = 0.45f)
                        },
                        maxLines = 1
                    )
                }
            }

            // 手动清空按钮
            Surface(
                onClick = onClear,
                enabled = !slot.isEmpty,
                modifier = Modifier.size(26.dp),
                shape = RoundedCornerShape(8.dp),
                color = if (!slot.isEmpty) {
                    deskColors.trackInactive.copy(alpha = 0.72f)
                } else {
                    Color.Transparent
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "清空${slot.label}",
                        tint = if (!slot.isEmpty) {
                            deskColors.textSecondary
                        } else {
                            deskColors.textSecondary.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
