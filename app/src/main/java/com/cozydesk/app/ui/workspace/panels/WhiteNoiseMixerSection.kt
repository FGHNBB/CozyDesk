package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.domain.model.WhiteNoiseTrack
import com.cozydesk.app.ui.components.LocalDeskMotionConfig
import com.cozydesk.app.ui.components.LocalOverlayMenuController
import com.cozydesk.app.ui.components.OverlayMenuRequest
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoiseActions
import kotlin.math.roundToInt

/**
 * 专注音乐台中区：6 路自然白噪音混音器（2x3 网格 + 总音量 + 一键切换 + 同窗口 5 槽位预设菜单）。
 */
@Composable
internal fun WhiteNoiseMixerSection(
    state: WhiteNoiseState,
    presets: List<WhiteNoisePresetSlot>,
    activePresetSlot: Int?,
    lastToggleSnapshot: WhiteNoiseSnapshot?,
    whiteNoiseActions: WhiteNoiseActions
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
    val latestWhiteNoiseActions by rememberUpdatedState(whiteNoiseActions)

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
                                                    latestWhiteNoiseActions.selectPreset(slot.index)
                                                    if (!slot.isEmpty) {
                                                        dismiss()
                                                    }
                                                },
                                                onSave = { latestWhiteNoiseActions.savePreset(slot.index) },
                                                onClear = { latestWhiteNoiseActions.clearPreset(slot.index) }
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
                onClick = whiteNoiseActions::toggleAll,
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
                            onToggle = { whiteNoiseActions.toggleTrack(track.id) },
                            onVolumeChange = { volume -> whiteNoiseActions.setTrackVolume(track.id, volume) },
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
                    onValueChange = whiteNoiseActions::setMasterVolume,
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
