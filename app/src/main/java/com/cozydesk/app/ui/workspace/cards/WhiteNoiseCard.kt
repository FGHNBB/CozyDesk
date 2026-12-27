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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview
import com.cozydesk.app.ui.components.DeskCardContainer
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import kotlin.math.roundToInt

/**
 * 白噪音混音台卡片（Phase 1 交互占位，6 路氛围网格 + 独立音量调节条）。
 * Phase 3 将绑定 Media3 多音轨无缝循环混音引擎。
 */
@Composable
fun WhiteNoiseCard(
    channels: List<WhiteNoiseChannelPreview>,
    selectedChannelId: String,
    collapsedSummary: String,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleChannel: (String) -> Unit,
    onVolumeChange: (String, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val activeCount = channels.count { it.isActive }
    val focusedChannel = channels.firstOrNull { it.id == selectedChannelId }
        ?: channels.firstOrNull { it.isActive }
        ?: channels.firstOrNull()

    DeskCardContainer(
        title = "白噪音混音",
        icon = Icons.Rounded.GraphicEq,
        collapsedSummary = collapsedSummary,
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded,
        accentColor = deskColors.secondaryAccent,
        headerAction = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (activeCount > 0) {
                    deskColors.secondaryAccent.copy(alpha = 0.18f)
                } else {
                    deskColors.trackInactive.copy(alpha = 0.65f)
                }
            ) {
                Text(
                    text = if (activeCount > 0) "$activeCount 路混音" else "静音",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activeCount > 0) deskColors.secondaryAccent else deskColors.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 3x2 白噪音开关网格（支持多路独立点亮）
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                channels.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { channel ->
                            WhiteNoiseTile(
                                channel = channel,
                                isFocused = channel.id == focusedChannel?.id,
                                onClick = { onToggleChannel(channel.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
            }

            if (focusedChannel != null) {
                Spacer(modifier = Modifier.height(8.dp))

                // 当前选中音轨的独立音量微调条
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = focusedChannel.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = deskColors.textPrimary,
                        maxLines = 1
                    )

                    Slider(
                        value = if (focusedChannel.isActive) focusedChannel.volume else 0f,
                        onValueChange = { onVolumeChange(focusedChannel.id, it) },
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = deskColors.secondaryAccent,
                            activeTrackColor = deskColors.secondaryAccent,
                            inactiveTrackColor = deskColors.trackInactive
                        )
                    )

                    val percent = if (focusedChannel.isActive) {
                        (focusedChannel.volume * 100).roundToInt()
                    } else {
                        0
                    }
                    Text(
                        text = "$percent%",
                        style = TabularNumberTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = deskColors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun WhiteNoiseTile(
    channel: WhiteNoiseChannelPreview,
    isFocused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val containerColor = if (channel.isActive) {
        deskColors.secondaryAccent.copy(alpha = 0.20f)
    } else {
        deskColors.surfaceCard.copy(alpha = 0.55f)
    }
    val borderColor = when {
        channel.isActive && isFocused -> deskColors.secondaryAccent
        channel.isActive -> deskColors.secondaryAccent.copy(alpha = 0.55f)
        else -> deskColors.cardBorder.copy(alpha = 0.7f)
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = noiseIconFor(channel.id),
                contentDescription = channel.name,
                tint = if (channel.isActive) deskColors.secondaryAccent else deskColors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = channel.name,
                style = MaterialTheme.typography.labelSmall,
                color = if (channel.isActive) deskColors.textPrimary else deskColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun noiseIconFor(channelId: String): ImageVector = when (channelId) {
    "rain" -> Icons.Rounded.WaterDrop
    "fireplace" -> Icons.Rounded.LocalFireDepartment
    "cafe" -> Icons.Rounded.LocalCafe
    "library" -> Icons.Rounded.AutoStories
    "wind" -> Icons.Rounded.Air
    "clock" -> Icons.Rounded.Schedule
    else -> Icons.Rounded.GraphicEq
}
