package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.cozydesk.app.ui.theme.WindowLayoutPolicy
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cozydesk.app.data.remote.netease.NeteaseResponseParser
import com.cozydesk.app.domain.model.LyricColorPreset
import com.cozydesk.app.domain.model.LyricFontFamily
import com.cozydesk.app.domain.model.LyricFontWeight
import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TodayFocusStats
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.ui.components.FrostedGlassSurface
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.PomodoroTimerTextStyle
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import kotlin.math.roundToInt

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
    val shouldShowLyricsCard = effectiveStyle.enabled && isNeteaseTrack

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
                val lyricsPillHighlighted = isLyricStylePanelOpen || (isNeteaseTrack && effectiveStyle.enabled)
                val showHiddenRestoreLabel = isNeteaseTrack && !effectiveStyle.enabled
                Surface(
                    onClick = {
                        val next = resolveLyricsPillAction(
                            isLyricsEnabled = effectiveStyle.enabled,
                            isNeteaseTrack = isNeteaseTrack,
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
                    ),
                    shadowElevation = 0.dp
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

                Surface(
                    onClick = onExitPureFullscreen,
                    shape = RoundedCornerShape(20.dp),
                    color = deskColors.surfaceCard.copy(alpha = 0.76f),
                    border = BorderStroke(1.dp, deskColors.cardBorder),
                    shadowElevation = 0.dp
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
                        isNeteaseTrack = isNeteaseTrack,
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
                            isNeteaseTrack = isNeteaseTrack,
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
            Surface(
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
                border = BorderStroke(1.dp, deskColors.cardBorder),
                shadowElevation = 0.dp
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

@Composable
private fun FullscreenLyricsCard(
    trackTitle: String,
    trackArtist: String,
    positionMs: Long,
    lyrics: SongLyrics?,
    isLoading: Boolean,
    errorMessage: String?,
    style: LyricStyleConfig,
    allowMotion: Boolean,
    onHideLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val safeStyle = style.sanitized()
    // 若昼间模式用户显式选择了「暖象牙」，使用暖可可半透衬底保证护眼对比度
    val useWarmDarkBacking = !deskColors.isNight && safeStyle.colorPreset == LyricColorPreset.WARM_IVORY

    val cardColor = when {
        useWarmDarkBacking -> Color(0xFF28211C).copy(alpha = (0.64f * safeStyle.alpha).coerceIn(0.32f, 0.78f))
        deskColors.isNight -> deskColors.surfaceCard.copy(alpha = (0.58f * safeStyle.alpha).coerceIn(0.28f, 0.76f))
        else -> deskColors.surfaceCard.copy(alpha = (0.68f * safeStyle.alpha).coerceIn(0.32f, 0.82f))
    }
    val cardBorderColor = if (useWarmDarkBacking) {
        Color(0xFF5C4B3E).copy(alpha = (0.55f * safeStyle.alpha).coerceIn(0.24f, 0.65f))
    } else {
        deskColors.cardBorder.copy(alpha = (0.85f * safeStyle.alpha).coerceIn(0.24f, 0.85f))
    }
    val metaTextColor = if (useWarmDarkBacking) {
        Color(0xFFD9CCBE)
    } else {
        deskColors.textSecondary
    }
    val activeTextColor = when (safeStyle.colorPreset) {
        LyricColorPreset.THEME_PRIMARY -> deskColors.primaryAccent
        else -> Color(if (deskColors.isNight) safeStyle.colorPreset.nightHex else safeStyle.colorPreset.dayHex)
    }
    val inactiveTextColor = if (useWarmDarkBacking) {
        Color(0xFFD9CCBE)
    } else {
        deskColors.textPrimary
    }
    val fontFamily = safeStyle.fontFamily.toComposeFontFamily()
    val fontWeight = safeStyle.fontWeight.toComposeFontWeight()
    val translationFontSize = (safeStyle.fontSizeSp - 2.5f).coerceAtLeast(11f)
    val contextFontSize = (safeStyle.fontSizeSp - 3f).coerceAtLeast(11f)

    Surface(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel = "隐藏歌词",
            onClick = onHideLyrics
        ),
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(1.dp, cardBorderColor),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 极简曲目轻提示
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = metaTextColor.copy(alpha = (0.82f * safeStyle.alpha).coerceIn(0.35f, 0.90f)),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (trackArtist.isBlank()) trackTitle else "$trackTitle · $trackArtist",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                    color = metaTextColor.copy(alpha = (0.85f * safeStyle.alpha).coerceIn(0.35f, 0.92f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }

            when {
                isLoading -> {
                    Text(
                        text = "正在获取歌词...",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = contextFontSize.sp,
                            fontFamily = fontFamily
                        ),
                        color = metaTextColor.copy(alpha = safeStyle.alpha),
                        textAlign = TextAlign.End
                    )
                }

                !errorMessage.isNullOrBlank() -> {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = contextFontSize.sp,
                            fontFamily = fontFamily
                        ),
                        color = metaTextColor.copy(alpha = safeStyle.alpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                }

                lyrics == null || lyrics.isInstrumental || lyrics.lines.isEmpty() -> {
                    Text(
                        text = if (lyrics?.isInstrumental == true) "纯音乐，请欣赏" else "暂无歌词",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = safeStyle.fontSizeSp.sp,
                            fontFamily = fontFamily,
                            fontWeight = fontWeight
                        ),
                        color = inactiveTextColor.copy(alpha = (0.76f * safeStyle.alpha).coerceIn(0.30f, 0.88f)),
                        textAlign = TextAlign.End
                    )
                }

                else -> {
                    val lines = lyrics.lines
                    val activeIndex = remember(lines, positionMs) {
                        NeteaseResponseParser.findActiveLyricIndex(lines, positionMs)
                    }

                    val contentKey = activeIndex
                    if (allowMotion) {
                        AnimatedContent(
                            targetState = contentKey,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 5 }) togetherWith
                                    (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 5 })
                            },
                            label = "fullscreenLyricsLine"
                        ) { idx ->
                            LyricWindowColumn(
                                lines = lines,
                                activeIndex = idx,
                                showBilingual = safeStyle.showBilingual,
                                fontSizeSp = safeStyle.fontSizeSp,
                                translationFontSizeSp = translationFontSize,
                                contextFontSizeSp = contextFontSize,
                                fontFamily = fontFamily,
                                fontWeight = fontWeight,
                                activeColor = activeTextColor,
                                inactiveColor = inactiveTextColor,
                                alpha = safeStyle.alpha
                            )
                        }
                    } else {
                        LyricWindowColumn(
                            lines = lines,
                            activeIndex = activeIndex,
                            showBilingual = safeStyle.showBilingual,
                            fontSizeSp = safeStyle.fontSizeSp,
                            translationFontSizeSp = translationFontSize,
                            contextFontSizeSp = contextFontSize,
                            fontFamily = fontFamily,
                            fontWeight = fontWeight,
                            activeColor = activeTextColor,
                            inactiveColor = inactiveTextColor,
                            alpha = safeStyle.alpha
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricWindowColumn(
    lines: List<LyricLine>,
    activeIndex: Int,
    showBilingual: Boolean,
    fontSizeSp: Float,
    translationFontSizeSp: Float,
    contextFontSizeSp: Float,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    activeColor: Color,
    inactiveColor: Color,
    alpha: Float
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (activeIndex < 0) {
            // 前奏阶段轻柔预览前两句歌词
            lines.take(2).forEachIndexed { idx, line ->
                Text(
                    text = line.text,
                    fontSize = contextFontSizeSp.sp,
                    lineHeight = (contextFontSizeSp * 1.32f).sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Normal,
                    color = inactiveColor.copy(alpha = (if (idx == 0) 0.62f else 0.42f) * alpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }
        } else {
            // 上一句
            if (activeIndex > 0) {
                val prevLine = lines[activeIndex - 1]
                Text(
                    text = prevLine.text,
                    fontSize = contextFontSizeSp.sp,
                    lineHeight = (contextFontSizeSp * 1.3f).sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Normal,
                    color = inactiveColor.copy(alpha = 0.50f * alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }

            // 当前高亮句 + 可选双语译文
            val currentLine = lines[activeIndex]
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = currentLine.text,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.32f).sp,
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    color = activeColor.copy(alpha = alpha),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
                if (showBilingual && !currentLine.translation.isNullOrBlank()) {
                    Text(
                        text = currentLine.translation,
                        fontSize = translationFontSizeSp.sp,
                        lineHeight = (translationFontSizeSp * 1.30f).sp,
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Normal,
                        color = activeColor.copy(alpha = (0.80f * alpha).coerceIn(0.28f, 0.92f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                }
            }

            // 后 1~2 句预览
            val next1 = lines.getOrNull(activeIndex + 1)
            if (next1 != null) {
                Text(
                    text = next1.text,
                    fontSize = contextFontSizeSp.sp,
                    lineHeight = (contextFontSizeSp * 1.30f).sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Normal,
                    color = inactiveColor.copy(alpha = 0.52f * alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }
            val next2 = lines.getOrNull(activeIndex + 2)
            if (next2 != null) {
                Text(
                    text = next2.text,
                    fontSize = contextFontSizeSp.sp,
                    lineHeight = (contextFontSizeSp * 1.30f).sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Normal,
                    color = inactiveColor.copy(alpha = 0.34f * alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun LyricStylePanel(
    style: LyricStyleConfig,
    hasTranslation: Boolean,
    isNeteaseTrack: Boolean,
    activeAccent: Color,
    onFontSizePreview: (Float) -> Unit,
    onFontSizeCommit: () -> Unit,
    onAlphaPreview: (Float) -> Unit,
    onAlphaCommit: () -> Unit,
    onUpdateStyle: (LyricStyleConfig) -> Unit,
    onResetDefault: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors

    FrostedGlassSurface(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {}
        ),
        shape = RoundedCornerShape(20.dp),
        tintColor = deskColors.surfaceCardElevated.copy(alpha = 0.78f),
        fallbackColor = deskColors.surfaceCardElevated.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, deskColors.cardBorder),
        blurRadius = 22.dp
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 标题栏 + 重置 + 收起
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = activeAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "歌词样式",
                        style = MaterialTheme.typography.titleSmall,
                        color = deskColors.textPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onResetDefault,
                        shape = RoundedCornerShape(12.dp),
                        color = deskColors.trackInactive.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "重置默认",
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "重置默认",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.textSecondary
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "收起样式面板",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (!isNeteaseTrack) {
                Text(
                    text = "播放网易云曲目后自动获取并显示同步歌词，当前调整会自动保存。",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
            }

            // 显示歌词 / 双语字幕开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StyleSwitchChip(
                    label = "显示歌词",
                    checked = style.enabled,
                    activeAccent = activeAccent,
                    onCheckedChange = { onUpdateStyle(style.copy(enabled = it)) },
                    modifier = Modifier.weight(1f)
                )
                StyleSwitchChip(
                    label = if (hasTranslation) "双语字幕" else "双语(自动)",
                    checked = style.showBilingual,
                    activeAccent = activeAccent,
                    onCheckedChange = { onUpdateStyle(style.copy(showBilingual = it)) },
                    modifier = Modifier.weight(1f)
                )
            }

            // 字号滑块 (12–28sp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "字号",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary
                    )
                    Text(
                        text = "${style.fontSizeSp.roundToInt()} sp",
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = deskColors.textPrimary
                    )
                }
                Slider(
                    value = style.fontSizeSp,
                    onValueChange = onFontSizePreview,
                    onValueChangeFinished = onFontSizeCommit,
                    valueRange = LyricStyleConfig.MIN_FONT_SIZE_SP..LyricStyleConfig.MAX_FONT_SIZE_SP,
                    colors = SliderDefaults.colors(
                        thumbColor = activeAccent,
                        activeTrackColor = activeAccent,
                        inactiveTrackColor = deskColors.trackInactive
                    ),
                    modifier = Modifier.height(28.dp)
                )
            }

            // 字体 4 档
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "字体",
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LyricFontFamily.entries.forEach { family ->
                        StyleOptionChip(
                            label = family.displayName,
                            selected = style.fontFamily == family,
                            activeAccent = activeAccent,
                            fontFamily = family.toComposeFontFamily(),
                            onClick = { onUpdateStyle(style.copy(fontFamily = family)) }
                        )
                    }
                }
            }

            // 颜色 6 档暖色圆点
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "颜色",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary
                    )
                    Text(
                        text = style.colorPreset.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = deskColors.textPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LyricColorPreset.entries.forEach { preset ->
                        val selected = style.colorPreset == preset
                        val dotColor = if (preset == LyricColorPreset.THEME_PRIMARY) {
                            deskColors.primaryAccent
                        } else {
                            Color(preset.swatchHex)
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, activeAccent, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onUpdateStyle(style.copy(colorPreset = preset)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(1.dp, deskColors.cardBorder, CircleShape)
                            )
                        }
                    }
                }
            }

            // 粗细 4 档
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "粗细",
                    style = MaterialTheme.typography.labelMedium,
                    color = deskColors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LyricFontWeight.entries.forEach { weight ->
                        StyleOptionChip(
                            label = weight.displayName,
                            selected = style.fontWeight == weight,
                            activeAccent = activeAccent,
                            fontWeight = weight.toComposeFontWeight(),
                            onClick = { onUpdateStyle(style.copy(fontWeight = weight)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 透明度滑块 (35%–100%)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "透明度",
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textSecondary
                    )
                    Text(
                        text = "${(style.alpha * 100f).roundToInt()}%",
                        style = TabularNumberTextStyle.copy(
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = deskColors.textPrimary
                    )
                }
                Slider(
                    value = style.alpha,
                    onValueChange = onAlphaPreview,
                    onValueChangeFinished = onAlphaCommit,
                    valueRange = LyricStyleConfig.MIN_ALPHA..LyricStyleConfig.MAX_ALPHA,
                    colors = SliderDefaults.colors(
                        thumbColor = activeAccent,
                        activeTrackColor = activeAccent,
                        inactiveTrackColor = deskColors.trackInactive
                    ),
                    modifier = Modifier.height(28.dp)
                )
            }
        }
    }
}

@Composable
private fun StyleSwitchChip(
    label: String,
    checked: Boolean,
    activeAccent: Color,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (checked) activeAccent.copy(alpha = 0.14f) else deskColors.trackInactive.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (checked) activeAccent.copy(alpha = 0.45f) else deskColors.cardBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (checked) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (checked) activeAccent else deskColors.trackInactive)
                    .border(
                        width = 1.dp,
                        color = if (checked) activeAccent else deskColors.cardBorder,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(2.dp),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (checked) deskColors.onPrimaryAccent else deskColors.textSecondary)
                )
            }
        }
    }
}

@Composable
private fun StyleOptionChip(
    label: String,
    selected: Boolean,
    activeAccent: Color,
    fontFamily: FontFamily = FontFamily.Default,
    fontWeight: FontWeight = FontWeight.Medium,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeAccent.copy(alpha = 0.18f) else deskColors.trackInactive.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (selected) activeAccent.copy(alpha = 0.65f) else deskColors.cardBorder
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fontFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else fontWeight
                ),
                color = if (selected) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1
            )
        }
    }
}

private fun LyricFontFamily.toComposeFontFamily(): FontFamily = when (this) {
    LyricFontFamily.DEFAULT -> FontFamily.Default
    LyricFontFamily.SANS_SERIF -> FontFamily.SansSerif
    LyricFontFamily.SERIF -> FontFamily.Serif
    LyricFontFamily.MONOSPACE -> FontFamily.Monospace
}

private fun LyricFontWeight.toComposeFontWeight(): FontWeight = when (this) {
    LyricFontWeight.LIGHT -> FontWeight.Light
    LyricFontWeight.NORMAL -> FontWeight.Normal
    LyricFontWeight.MEDIUM -> FontWeight.Medium
    LyricFontWeight.BOLD -> FontWeight.Bold
}

internal data class LyricsPillAction(
    val enableLyrics: Boolean,
    val nextPanelOpen: Boolean
)

internal fun resolveLyricsPillAction(
    isLyricsEnabled: Boolean,
    isNeteaseTrack: Boolean,
    isPanelOpen: Boolean
): LyricsPillAction {
    return if (!isLyricsEnabled) {
        LyricsPillAction(
            enableLyrics = true,
            nextPanelOpen = if (!isNeteaseTrack) true else isPanelOpen
        )
    } else {
        LyricsPillAction(
            enableLyrics = false,
            nextPanelOpen = !isPanelOpen
        )
    }
}
