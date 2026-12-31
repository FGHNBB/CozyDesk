package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cozydesk.app.core.audio.AudioSleepTimerEngine
import com.cozydesk.app.core.audio.SleepTimerScope
import com.cozydesk.app.core.audio.SleepTimerState
import com.cozydesk.app.ui.components.DeskDialog
import com.cozydesk.app.ui.components.DeskSurface
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.SleepTimerActions

/**
 * 纯音频定时淡出毛玻璃对话框（PRD #9）。
 * 统一经由 [DeskDialog] 渲染窗后模糊与零阴影圆角容器。
 */
@Composable
internal fun SleepTimerDialog(
    state: SleepTimerState,
    actions: SleepTimerActions,
    onDismiss: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    var selectedScope by remember(state.scope, state.isRunning) {
        mutableStateOf(state.scope)
    }
    var customMinutesText by remember { mutableStateOf("") }

    DeskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 340.dp, max = 440.dp),
        cornerRadius = 22.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    color = deskColors.primaryAccent.copy(alpha = 0.16f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "定时淡出",
                        style = MaterialTheme.typography.titleMedium,
                        color = deskColors.textPrimary
                    )
                    Text(
                        text = "结束前 3 秒平滑淡出，不改动你的音量滑块",
                        style = MaterialTheme.typography.bodySmall,
                        color = deskColors.textSecondary
                    )
                }
                Surface(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                    shape = CircleShape,
                    color = deskColors.trackInactive.copy(alpha = 0.65f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = deskColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 运行中倒计时卡片
            if (state.isRunning) {
                DeskSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = deskColors.primaryAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = state.formattedRemaining,
                            style = TabularNumberTextStyle.copy(
                                fontSize = MaterialTheme.typography.headlineLarge.fontSize
                            ),
                            color = deskColors.primaryAccent
                        )
                        Text(
                            text = if (state.isFadingOut) {
                                "正在平滑淡出…（${state.scope.label}）"
                            } else {
                                "运行中 · ${state.scope.label}（熄屏依然精准计时）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = actions.onExtend15Minutes,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 8.dp),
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
                                Text("延长 +15 分钟", style = MaterialTheme.typography.labelMedium)
                            }
                            Surface(
                                onClick = actions.onCancel,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = deskColors.surfaceCard,
                                border = BorderStroke(1.dp, deskColors.cardBorder)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "取消定时",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = deskColors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 作用范围选择器：全部淡出 / 只淡出白噪音 / 只淡出音乐
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "作用范围",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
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
                        SleepTimerScope.entries.forEach { scope ->
                            val selected = selectedScope == scope
                            DeskSurface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        selectedScope = scope
                                        if (state.isRunning) {
                                            actions.onSelectScope(scope)
                                        }
                                    },
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) deskColors.surfaceCardElevated else Color.Transparent
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = scope.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 预设时长按钮（15 / 30 / 45 / 60 分钟）
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (state.isRunning) "重新设定时长" else "快捷时长",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioSleepTimerEngine.PRESET_MINUTES.forEach { minutes ->
                        DeskSurface(
                            onClick = {
                                actions.onStart(minutes, selectedScope)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = deskColors.surfaceCard.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, deskColors.cardBorder)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${minutes}m",
                                    style = TabularNumberTextStyle.copy(
                                        fontSize = MaterialTheme.typography.labelLarge.fontSize
                                    ),
                                    color = deskColors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 自定义分钟输入（1..240）
            val parsedCustomMinutes = customMinutesText.toIntOrNull()
            val canStartCustom = parsedCustomMinutes != null &&
                parsedCustomMinutes in AudioSleepTimerEngine.MIN_MINUTES..AudioSleepTimerEngine.MAX_MINUTES

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        customMinutesText = raw.filter { it.isDigit() }.take(3)
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "自定义分钟（1–240）",
                            style = MaterialTheme.typography.bodySmall,
                            color = deskColors.textSecondary
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = deskColors.primaryAccent,
                        unfocusedBorderColor = deskColors.cardBorder,
                        focusedTextColor = deskColors.textPrimary,
                        unfocusedTextColor = deskColors.textPrimary,
                        cursorColor = deskColors.primaryAccent
                    )
                )
                Button(
                    onClick = {
                        val minutes = parsedCustomMinutes ?: return@Button
                        actions.onStart(
                            minutes.coerceIn(
                                AudioSleepTimerEngine.MIN_MINUTES,
                                AudioSleepTimerEngine.MAX_MINUTES
                            ),
                            selectedScope
                        )
                        onDismiss()
                    },
                    enabled = canStartCustom,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = deskColors.primaryAccent,
                        contentColor = deskColors.onPrimaryAccent
                    )
                ) {
                    Text("开始", style = MaterialTheme.typography.labelLarge)
                }
            }

            Text(
                text = "到期停止优先级高于番茄钟音频联动；取消定时会平滑恢复音量。",
                style = MaterialTheme.typography.labelSmall,
                color = deskColors.textSecondary
            )
        }
    }
}
