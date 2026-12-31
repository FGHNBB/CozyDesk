package com.cozydesk.app.ui.workspace.panels

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.BreakAudioBehavior
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.AudioLinkageActions
import kotlin.math.roundToInt

/**
 * 设置页「专注音频联动」卡片（PRD #4）。
 */
@Composable
internal fun SettingsAudioLinkageSection(
    preferences: UserPreferences,
    audioLinkageActions: AudioLinkageActions
) {
    val deskColors = CozyDeskTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "专注音频联动",
                style = MaterialTheme.typography.titleSmall,
                color = deskColors.primaryAccent
            )
            Text(
                text = "默认全部关闭，开启后仅在阶段切换时平滑过渡，并优先尊重你的手动操作",
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textSecondary
            )
        }

        SettingsSwitchRow(
            label = "开始专注时自动开启白噪音",
            subtitle = "自动恢复上次关闭前或当前预设槽位的白噪音混音快照",
            checked = preferences.autoStartWhiteNoiseOnFocus,
            onCheckedChange = audioLinkageActions.onSetAutoStartWhiteNoiseOnFocus
        )

        SettingsSwitchRow(
            label = "开始专注时自动恢复音乐",
            subtitle = "仅在当前已有活跃播放队列时平滑淡入恢复",
            checked = preferences.autoResumeMusicOnFocus,
            onCheckedChange = audioLinkageActions.onSetAutoResumeMusicOnFocus
        )

        // 休息时段音频策略三段胶囊
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.75f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "休息时段音频行为",
                        style = MaterialTheme.typography.bodyMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = preferences.breakAudioBehavior.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = deskColors.trackInactive.copy(alpha = 0.68f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BreakAudioBehavior.entries.forEach { behavior ->
                            val selected = preferences.breakAudioBehavior == behavior
                            DeskSurface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        audioLinkageActions.onSetBreakAudioBehavior(behavior)
                                    },
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) deskColors.surfaceCardElevated else Color.Transparent
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = behavior.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = preferences.breakAudioBehavior == BreakAudioBehavior.DUCK_VOLUME
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val ratioPercent = (preferences.breakDuckVolumeRatio * 100f).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "休息压低至",
                                style = MaterialTheme.typography.bodySmall,
                                color = deskColors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$ratioPercent%",
                                style = TabularNumberTextStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = deskColors.primaryAccent
                            )
                        }
                        Slider(
                            value = preferences.breakDuckVolumeRatio.coerceIn(
                                BreakAudioBehavior.MIN_DUCK_VOLUME_RATIO,
                                BreakAudioBehavior.MAX_DUCK_VOLUME_RATIO
                            ),
                            onValueChange = audioLinkageActions.onSetBreakDuckVolumeRatio,
                            valueRange = BreakAudioBehavior.MIN_DUCK_VOLUME_RATIO..BreakAudioBehavior.MAX_DUCK_VOLUME_RATIO,
                            colors = SliderDefaults.colors(
                                thumbColor = deskColors.primaryAccent,
                                activeTrackColor = deskColors.primaryAccent,
                                inactiveTrackColor = deskColors.trackInactive
                            )
                        )
                        Text(
                            text = "仅临时压低实际输出音量，不会修改你的音量滑块设置",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        SettingsSwitchRow(
            label = "专注结束自动开始休息",
            subtitle = "专注倒计时归零后自动切入短休或长休计时",
            checked = preferences.autoStartBreakAfterFocus,
            onCheckedChange = audioLinkageActions.onSetAutoStartBreakAfterFocus
        )

        SettingsSwitchRow(
            label = "休息结束自动开始下一轮专注",
            subtitle = "休息倒计时归零后自动开始新一轮专注计时",
            checked = preferences.autoStartNextFocusAfterBreak,
            onCheckedChange = audioLinkageActions.onSetAutoStartNextFocusAfterBreak
        )

        Text(
            text = "提示：纯音频「定时淡出」到期后拥有最高优先级，不会被番茄钟音频联动重新拉起。",
            style = MaterialTheme.typography.labelSmall,
            color = deskColors.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}
