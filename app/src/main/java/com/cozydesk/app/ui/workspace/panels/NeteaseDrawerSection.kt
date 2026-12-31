package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.PlaylistSearchFilter
import com.cozydesk.app.ui.components.WarmAvatarImage
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.NeteaseActions

/**
 * 专注音乐台下区（网易云直连）：登录引导、账号栏、风控/错误提示、横向歌单与分批曲目列表。
 */
internal fun LazyListScope.neteaseDrawerSection(
    musicState: MusicPlayerState,
    neteaseState: NeteaseUiState,
    isNeteaseConnected: Boolean,
    neteaseActions: NeteaseActions,
    onPlayNext: (AudioTrack) -> Unit = {},
    onOpenSettings: () -> Unit,
    isSearchOpen: Boolean = false,
    searchQuery: String = "",
    onToggleSearch: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onClearSearch: () -> Unit = {}
) {
    if (!isNeteaseConnected) {
        if (!neteaseState.errorMessage.isNullOrBlank()) {
            item(key = "netease_disconnected_error") {
                NeteaseErrorBannerCard(
                    message = neteaseState.errorMessage,
                    isRiskControl = neteaseState.isRiskControlError,
                    onRetry = neteaseActions::openQrLogin,
                    onOpenSettings = onOpenSettings
                )
            }
        }

        item(key = "netease_onboarding") {
            NeteaseOnboardingCard(
                onOpenQrLogin = neteaseActions::openQrLogin,
                onOpenSettings = onOpenSettings
            )
        }
    } else {
        item(key = "netease_account_header") {
            NeteaseAccountHeaderBar(
                neteaseState = neteaseState,
                onRefreshPlaylists = neteaseActions::refreshPlaylists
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
                            neteaseActions.refreshPlaylists()
                        } else {
                            neteaseActions.selectPlaylist(selectedId)
                        }
                    },
                    onOpenSettings = onOpenSettings
                )
            }
        }

        // 横向用户歌单卡片区
        item(key = "netease_playlists_strip") {
            val deskColors = CozyDeskTheme.colors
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
                                onClick = { neteaseActions.selectPlaylist(playlist.id) }
                            )
                        }
                    }
                }
            }
        }

        val selectedPlaylist = neteaseState.playlists
            .firstOrNull { it.id == neteaseState.selectedPlaylistId }
        val expectedTotalTracks = maxOf(
            neteaseState.totalPlaylistTrackCount,
            selectedPlaylist?.trackCount ?: 0
        )
        val displayedTracks = PlaylistSearchFilter.filterTracks(neteaseState.tracks, searchQuery)
        val isFilteringBySearch = searchQuery.isNotBlank()
        val showSearchAutoComplete = PlaylistSearchFilter.shouldShowAutoCompleteProgress(
            query = searchQuery,
            loadedCount = neteaseState.tracks.size,
            totalCount = expectedTotalTracks,
            isLoadingMore = neteaseState.isLoadingMoreTracks
        )

        // 当前选中歌单标题、搜歌折叠按钮与曲目计数
        item(key = "netease_tracks_header") {
            val deskColors = CozyDeskTheme.colors
            val selectedName = selectedPlaylist?.name
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Spacer(modifier = Modifier.width(6.dp))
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
                                contentDescription = "搜索网易云歌单",
                                tint = if (isSearchOpen || isFilteringBySearch) {
                                    deskColors.primaryAccent
                                } else {
                                    deskColors.textSecondary
                                },
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isFilteringBySearch -> "${displayedTracks.size}/${neteaseState.tracks.size} 首"
                            neteaseState.isLoadingMoreTracks &&
                                expectedTotalTracks > neteaseState.tracks.size ->
                                "${neteaseState.tracks.size}/$expectedTotalTracks 首"
                            else -> "${neteaseState.tracks.size} 首"
                        },
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                        ),
                        color = deskColors.textSecondary
                    )
                }

                if (isSearchOpen) {
                    PlaylistSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        onClear = onClearSearch,
                        placeholder = "搜索歌单内歌名或歌手…",
                        autoCompleteLoaded = neteaseState.tracks.size,
                        autoCompleteTotal = expectedTotalTracks,
                        showAutoCompleteProgress = showSearchAutoComplete
                    )
                }
            }
        }

        if (neteaseState.isLoadingTracks) {
            item(key = "netease_tracks_loading") {
                NeteaseLoadingRowCard(message = "正在加载歌单曲目…")
            }
        } else if (neteaseState.tracks.isEmpty()) {
            item(key = "netease_tracks_empty") {
                val deskColors = CozyDeskTheme.colors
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
        } else if (displayedTracks.isEmpty() && isFilteringBySearch) {
            item(key = "netease_search_empty") {
                EmptySearchMatchCard(
                    query = searchQuery,
                    onClearSearch = onClearSearch
                )
            }
        } else {
            itemsIndexed(
                items = displayedTracks,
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
                    onClick = { neteaseActions.playTrack(track) },
                    onPlayNext = { onPlayNext(track) }
                )
            }
            if (neteaseState.isLoadingMoreTracks && !showSearchAutoComplete) {
                item(key = "netease_tracks_loading_more") {
                    val message = if (
                        expectedTotalTracks > neteaseState.tracks.size
                    ) {
                        "正在后台加载剩余曲目 (${neteaseState.tracks.size}/$expectedTotalTracks)…"
                    } else {
                        "正在后台加载剩余曲目…"
                    }
                    NeteaseLoadingRowCard(message = message)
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
    onClick: () -> Unit,
    onPlayNext: () -> Unit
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
        }
    }
}
