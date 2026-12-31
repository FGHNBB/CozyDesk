package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.cozydesk.app.core.audio.SleepTimerState
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.MusicActions
import com.cozydesk.app.ui.workspace.coordinator.NeteaseActions
import com.cozydesk.app.ui.workspace.coordinator.SleepTimerActions
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoiseActions

/**
 * 右侧一体化磨砂专注音乐台抽屉（宽 368.dp，整栏统一 LazyColumn 顺滑滚动）：
 * 1. 上区：双源书桌音乐播放器（[MusicPlayerSection]）；
 * 2. 中区：6 路自然白噪音混音器（[WhiteNoiseMixerSection]）；
 * 3. 下区：双源歌单列表（[localMusicPlaylistSection] / [neteaseDrawerSection]）。
 */
@Composable
fun MusicStationDrawer(
    musicState: MusicPlayerState,
    whiteNoiseState: WhiteNoiseState,
    neteaseState: NeteaseUiState,
    whiteNoisePresets: List<WhiteNoisePresetSlot>,
    activeWhiteNoisePresetSlot: Int?,
    lastWhiteNoiseToggleSnapshot: WhiteNoiseSnapshot?,
    musicActions: MusicActions,
    whiteNoiseActions: WhiteNoiseActions,
    neteaseActions: NeteaseActions,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    sleepTimerState: SleepTimerState = SleepTimerState(),
    sleepTimerActions: SleepTimerActions = SleepTimerActions.NoOp
) {
    val deskColors = CozyDeskTheme.colors
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    val neteaseAccount = neteaseState.account
    val isNeteaseConnected = neteaseAccount.isLoggedIn ||
        neteaseAccount.isPublicUidOnly ||
        neteaseAccount.uid != null

    var lowerTab by remember { mutableStateOf(DrawerLowerTab.PLAYLIST) }
    var isLocalSearchOpen by rememberSaveable { mutableStateOf(false) }
    var localSearchQuery by rememberSaveable { mutableStateOf("") }
    var isNeteaseSearchOpen by rememberSaveable { mutableStateOf(false) }
    var neteaseSearchQuery by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(neteaseState.selectedPlaylistId) {
        neteaseSearchQuery = ""
    }

    LaunchedEffect(neteaseSearchQuery, neteaseState.selectedPlaylistId) {
        if (neteaseSearchQuery.isNotBlank()) {
            neteaseActions.ensureFullPlaylistLoadedForSearch()
        }
    }

    DeskSurface(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(22.dp),
        color = deskColors.surfaceCard,
        border = BorderStroke(1.dp, deskColors.cardBorder)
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
                        // PRD #9: 纯音频定时淡出入口按钮（关闭时低调，运行时显示剩余 MM:SS）
                        if (sleepTimerState.isRunning) {
                            Surface(
                                onClick = { showSleepTimerDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                color = deskColors.primaryAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = "定时淡出运行中",
                                        tint = deskColors.primaryAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = sleepTimerState.formattedRemaining,
                                        style = TabularNumberTextStyle.copy(
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                                        ),
                                        color = deskColors.primaryAccent,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = { showSleepTimerDialog = true },
                                modifier = Modifier.size(28.dp),
                                shape = CircleShape,
                                color = deskColors.trackInactive.copy(alpha = 0.55f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = "定时淡出",
                                        tint = deskColors.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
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
                        onSelectSource = musicActions::selectMusicSource
                    )
                }
            }

            // === 上区：双源播放器正文 ===
            item(key = "music_player_section") {
                MusicPlayerSection(
                    musicState = musicState,
                    musicActions = musicActions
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
                    whiteNoiseActions = whiteNoiseActions
                )
            }

            // === 下区：模式切换（「歌单」/「当前队列」）===
            item(key = "divider_playlist") {
                HorizontalDivider(color = deskColors.cardBorder.copy(alpha = 0.55f))
            }

            item(key = "drawer_list_mode_toggle") {
                DrawerListModeToggle(
                    selectedTab = lowerTab,
                    queueSize = musicState.activeQueue.size,
                    onSelectTab = { lowerTab = it }
                )
            }

            if (lowerTab == DrawerLowerTab.QUEUE) {
                activePlaybackQueueSection(
                    musicState = musicState,
                    musicActions = musicActions
                )
            } else if (musicState.source == MusicSourceType.LOCAL) {
                localMusicPlaylistSection(
                    musicState = musicState,
                    musicActions = musicActions,
                    isSearchOpen = isLocalSearchOpen,
                    searchQuery = localSearchQuery,
                    onToggleSearch = {
                        isLocalSearchOpen = !isLocalSearchOpen
                        if (!isLocalSearchOpen) {
                            localSearchQuery = ""
                        }
                    },
                    onSearchQueryChange = { localSearchQuery = it },
                    onClearSearch = { localSearchQuery = "" }
                )
            } else {
                neteaseDrawerSection(
                    musicState = musicState,
                    neteaseState = neteaseState,
                    isNeteaseConnected = isNeteaseConnected,
                    neteaseActions = neteaseActions,
                    onPlayNext = musicActions::playNext,
                    onOpenSettings = onOpenSettings,
                    isSearchOpen = isNeteaseSearchOpen,
                    searchQuery = neteaseSearchQuery,
                    onToggleSearch = {
                        isNeteaseSearchOpen = !isNeteaseSearchOpen
                        if (!isNeteaseSearchOpen) {
                            neteaseSearchQuery = ""
                        }
                    },
                    onSearchQueryChange = { neteaseSearchQuery = it },
                    onClearSearch = { neteaseSearchQuery = "" }
                )
            }
        }
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            state = sleepTimerState,
            actions = sleepTimerActions,
            onDismiss = { showSleepTimerDialog = false }
        )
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
                DeskSurface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelectSource(source) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) deskColors.surfaceCardElevated else Color.Transparent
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
internal fun PlayingEqualizerIndicator(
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
