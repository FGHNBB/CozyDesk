package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.theme.WindowLayoutPolicy

/**
 * 纯净全屏专注覆盖层：
 * - 隐藏导航栏、顶栏与音乐台，仅保留底层完整温馨书房场景；
 * - 右上角自动呈现播放中网易云歌曲的同步双语歌词，轻点歌词即可隐藏，隐藏后点右上角「显示歌词」按钮即可恢复；
 * - 底部书桌处呈现极简半透倒计时卡片，轻点背景空白处即可平滑恢复完整工作台。
 */
@Composable
fun PureFullscreenOverlay(
    state: PomodoroTimerState,
    todayStats: TodayFocusStats,
    onToggleStartPause: () -> Unit,
    onExitPureFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    musicState: MusicPlayerState = MusicPlayerState(),
    currentLyrics: SongLyrics? = null,
    isLoadingLyrics: Boolean = false,
    lyricsErrorMessage: String? = null,
    lyricStyle: LyricStyleConfig = LyricStyleConfig(),
    onUpdateLyricStyle: (LyricStyleConfig) -> Unit = {}
) {
    val deskColors = CozyDeskTheme.colors
    val motionConfig = LocalDeskMotionConfig.current
    val activeAccent = if (state.mode.isBreak) {
        deskColors.secondaryAccent
    } else {
        deskColors.primaryAccent
    }

    var isLyricStylePanelOpen by remember { mutableStateOf(false) }
    var draggingFontSizeSp by remember(lyricStyle.fontSizeSp) { mutableStateOf<Float?>(null) }
    var draggingAlpha by remember(lyricStyle.alpha) { mutableStateOf<Float?>(null) }

    val effectiveStyle = remember(lyricStyle, draggingFontSizeSp, draggingAlpha) {
        lyricStyle.copy(
            fontSizeSp = draggingFontSizeSp ?: lyricStyle.fontSizeSp,
            alpha = draggingAlpha ?: lyricStyle.alpha
        ).sanitized()
    }

    val currentTrack = musicState.currentTrack
    val isNeteaseTrack = currentTrack?.source == TrackSource.NETEASE
    val hasLocalLyrics = currentTrack?.source == TrackSource.LOCAL &&
        currentLyrics != null &&
        currentLyrics.lines.isNotEmpty()
    val hasActiveLyricsSource = isNeteaseTrack || hasLocalLyrics
    val shouldShowLyricsCard = effectiveStyle.enabled && hasActiveLyricsSource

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onExitPureFullscreen
            )
    ) {
        val isCompact = WindowLayoutPolicy.isCompactWindow(maxWidth, maxHeight)
        val outerPadding = if (isCompact) 14.dp else 20.dp
        val topControlsClearance = 46.dp
        val bottomCardClearance = if (isCompact) 148.dp else 168.dp
        val availableTopRightHeight = (maxHeight - outerPadding * 2 - topControlsClearance - bottomCardClearance)
            .coerceAtLeast(116.dp)
        val lyricsCardMaxWidth = if (maxWidth < WindowLayoutPolicy.COMPACT_MIN_WIDTH) {
            (maxWidth - outerPadding * 2).coerceAtMost(380.dp)
        } else {
            (maxWidth * 0.40f).coerceIn(300.dp, 440.dp)
        }
        val canShowSideBySide = maxWidth >= 860.dp && maxHeight >= 520.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding)
        ) {
            // 右上角胶囊组：歌词样式开关 + 退出全屏
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val lyricsPillHighlighted = isLyricStylePanelOpen || (hasActiveLyricsSource && effectiveStyle.enabled)
                val showHiddenRestoreLabel = hasActiveLyricsSource && !effectiveStyle.enabled
                DeskSurface(
                    onClick = {
                        val next = resolveLyricsPillAction(
                            isLyricsEnabled = effectiveStyle.enabled,
                            isNeteaseTrack = hasActiveLyricsSource,
                            isPanelOpen = isLyricStylePanelOpen
                        )
                        if (next.enableLyrics) {
                            onUpdateLyricStyle(lyricStyle.copy(enabled = true).sanitized())
                        }
                        isLyricStylePanelOpen = next.nextPanelOpen
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = if (isLyricStylePanelOpen) {
                        deskColors.surfaceCardElevated.copy(alpha = 0.92f)
                    } else {
                        deskColors.surfaceCard.copy(alpha = 0.76f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isLyricStylePanelOpen) activeAccent.copy(alpha = 0.72f) else deskColors.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = if (showHiddenRestoreLabel) "显示歌词" else "歌词与样式设置",
                            tint = if (lyricsPillHighlighted) activeAccent else deskColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (showHiddenRestoreLabel) "显示歌词" else "歌词",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLyricStylePanelOpen) deskColors.textPrimary else deskColors.textSecondary
                        )
                    }
                }

                DeskSurface(
                    onClick = onExitPureFullscreen,
                    shape = RoundedCornerShape(20.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.76f),
                    border = BorderStroke(1.dp, deskColors.cardBorder)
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
            }

            // 右上角歌词显示区 & 样式调节浮卡（严格避让底部番茄钟卡片）
            val hideLyricsAction: () -> Unit = {
                draggingFontSizeSp = null
                draggingAlpha = null
                isLyricStylePanelOpen = false
                onUpdateLyricStyle(lyricStyle.copy(enabled = false).sanitized())
            }
            val lyricsEnter = if (motionConfig.allowMicroAnimations) {
                fadeIn(tween(180)) + slideInVertically(tween(180)) { -it / 8 }
            } else {
                fadeIn(tween(0))
            }
            val lyricsExit = if (motionConfig.allowMicroAnimations) {
                fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 8 }
            } else {
                fadeOut(tween(0))
            }
            val topRightContentModifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topControlsClearance)

            if (canShowSideBySide && isLyricStylePanelOpen) {
                Row(
                    modifier = topRightContentModifier,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    LyricStylePanel(
                        style = effectiveStyle,
                        hasTranslation = currentLyrics?.hasTranslation == true,
                        isNeteaseTrack = hasActiveLyricsSource,
                        activeAccent = activeAccent,
                        onFontSizePreview = { draggingFontSizeSp = it },
                        onFontSizeCommit = {
                            val next = (draggingFontSizeSp ?: lyricStyle.fontSizeSp)
                            draggingFontSizeSp = null
                            onUpdateLyricStyle(lyricStyle.copy(fontSizeSp = next).sanitized())
                        },
                        onAlphaPreview = { draggingAlpha = it },
                        onAlphaCommit = {
                            val next = (draggingAlpha ?: lyricStyle.alpha)
                            draggingAlpha = null
                            onUpdateLyricStyle(lyricStyle.copy(alpha = next).sanitized())
                        },
                        onUpdateStyle = { updated ->
                            draggingFontSizeSp = null
                            draggingAlpha = null
                            onUpdateLyricStyle(updated.sanitized())
                        },
                        onResetDefault = {
                            draggingFontSizeSp = null
                            draggingAlpha = null
                            onUpdateLyricStyle(LyricStyleConfig())
                        },
                        onClose = { isLyricStylePanelOpen = false },
                        modifier = Modifier
                            .width(324.dp)
                            .heightIn(max = availableTopRightHeight)
                    )

                    AnimatedVisibility(
                        visible = shouldShowLyricsCard,
                        enter = lyricsEnter,
                        exit = lyricsExit
                    ) {
                        if (currentTrack != null) {
                            FullscreenLyricsCard(
                                trackTitle = currentTrack.title,
                                trackArtist = currentTrack.artist,
                                positionMs = musicState.positionMs,
                                lyrics = currentLyrics,
                                isLoading = isLoadingLyrics,
                                errorMessage = lyricsErrorMessage,
                                style = effectiveStyle,
                                allowMotion = motionConfig.allowMicroAnimations,
                                onHideLyrics = hideLyricsAction,
                                modifier = Modifier
                                    .widthIn(min = 240.dp, max = lyricsCardMaxWidth.coerceAtMost(380.dp))
                                    .heightIn(max = availableTopRightHeight)
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = topRightContentModifier.heightIn(max = availableTopRightHeight),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = shouldShowLyricsCard,
                        enter = lyricsEnter,
                        exit = lyricsExit
                    ) {
                        if (currentTrack != null) {
                            FullscreenLyricsCard(
                                trackTitle = currentTrack.title,
                                trackArtist = currentTrack.artist,
                                positionMs = musicState.positionMs,
                                lyrics = currentLyrics,
                                isLoading = isLoadingLyrics,
                                errorMessage = lyricsErrorMessage,
                                style = effectiveStyle,
                                allowMotion = motionConfig.allowMicroAnimations,
                                onHideLyrics = hideLyricsAction,
                                modifier = Modifier
                                    .widthIn(max = lyricsCardMaxWidth)
                                    .let { mod ->
                                        if (isLyricStylePanelOpen) mod else mod.heightIn(max = availableTopRightHeight)
                                    }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isLyricStylePanelOpen,
                        enter = if (motionConfig.allowMicroAnimations) {
                            fadeIn(tween(180)) + slideInVertically(tween(180)) { -it / 6 }
                        } else {
                            fadeIn(tween(0))
                        },
                        exit = if (motionConfig.allowMicroAnimations) {
                            fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 6 }
                        } else {
                            fadeOut(tween(0))
                        }
                    ) {
                        LyricStylePanel(
                            style = effectiveStyle,
                            hasTranslation = currentLyrics?.hasTranslation == true,
                            isNeteaseTrack = hasActiveLyricsSource,
                            activeAccent = activeAccent,
                            onFontSizePreview = { draggingFontSizeSp = it },
                            onFontSizeCommit = {
                                val next = (draggingFontSizeSp ?: lyricStyle.fontSizeSp)
                                draggingFontSizeSp = null
                                onUpdateLyricStyle(lyricStyle.copy(fontSizeSp = next).sanitized())
                            },
                            onAlphaPreview = { draggingAlpha = it },
                            onAlphaCommit = {
                                val next = (draggingAlpha ?: lyricStyle.alpha)
                                draggingAlpha = null
                                onUpdateLyricStyle(lyricStyle.copy(alpha = next).sanitized())
                            },
                            onUpdateStyle = { updated ->
                                draggingFontSizeSp = null
                                draggingAlpha = null
                                onUpdateLyricStyle(updated.sanitized())
                            },
                            onResetDefault = {
                                draggingFontSizeSp = null
                                draggingAlpha = null
                                onUpdateLyricStyle(LyricStyleConfig())
                            },
                            onClose = { isLyricStylePanelOpen = false },
                            modifier = Modifier
                                .widthIn(max = lyricsCardMaxWidth.coerceAtMost(356.dp))
                                .weight(1f, fill = false)
                        )
                    }
                }
            }

            // 书桌中下区极简半透倒计时卡片（拦截卡片本身点击，不误触退出）
            DeskSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .widthIn(min = 300.dp, max = 440.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(24.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder)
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
}
