package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.ui.components.FrostedGlassSurface
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import kotlin.math.roundToInt

@Composable
internal fun FullscreenLyricsCard(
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

    DeskSurface(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel = "隐藏歌词",
            onClick = onHideLyrics
        ),
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(1.dp, cardBorderColor)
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
internal fun LyricStylePanel(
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
