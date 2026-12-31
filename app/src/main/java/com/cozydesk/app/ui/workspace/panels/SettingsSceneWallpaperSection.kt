package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.ShellActions
import kotlin.math.roundToInt

@Composable
internal fun SettingsSceneWallpaperSection(
    preferences: UserPreferences,
    shellActions: ShellActions
) {
    val deskColors = CozyDeskTheme.colors
    val currentScene = preferences.deskScene
    val hasCustomWallpaper = !preferences.customWallpaperPath.isNullOrBlank()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "书房场景与自定义壁纸",
                    style = MaterialTheme.typography.titleSmall,
                    color = deskColors.primaryAccent
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "支持 4 套内置氛围场景与本地高清壁纸持久化（可调暗角遮罩与明暗色板）",
                    style = MaterialTheme.typography.bodySmall,
                    color = deskColors.textSecondary
                )
            }
            Button(
                onClick = shellActions.onPickCustomWallpaper,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = deskColors.primaryAccent,
                    contentColor = deskColors.onPrimaryAccent
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (hasCustomWallpaper) "更换壁纸" else "+ 自定义壁纸",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // 4 套内置场景快捷胶囊
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeskScene.builtInScenes.forEach { scene ->
                val selected = currentScene == scene
                Surface(
                    onClick = { shellActions.onSelectScene(scene) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        deskColors.primaryAccent.copy(alpha = 0.18f)
                    } else {
                        deskColors.surfaceCardElevated.copy(alpha = 0.56f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) deskColors.primaryAccent.copy(alpha = 0.55f) else deskColors.cardBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = scene.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) deskColors.primaryAccent else deskColors.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (scene.defaultIsNight) "暖暗色板" else "暖亮色板",
                            style = MaterialTheme.typography.labelSmall,
                            color = deskColors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 已导入自定义壁纸时提供暗角滑块、明暗切换与清除入口
        if (hasCustomWallpaper) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = deskColors.surfaceCardElevated.copy(alpha = 0.58f),
                border = BorderStroke(
                    1.dp,
                    if (currentScene == DeskScene.CUSTOM_WALLPAPER) {
                        deskColors.primaryAccent.copy(alpha = 0.55f)
                    } else {
                        deskColors.cardBorder
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentScene == DeskScene.CUSTOM_WALLPAPER) {
                                    "自定义壁纸 · 当前生效"
                                } else {
                                    "自定义壁纸 · 已保存在本地"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = deskColors.textPrimary
                            )
                            Text(
                                text = "已安全拷贝至应用私有目录，重启或清理相册后不失效",
                                style = MaterialTheme.typography.labelSmall,
                                color = deskColors.textSecondary
                            )
                        }
                        if (currentScene != DeskScene.CUSTOM_WALLPAPER) {
                            Surface(
                                onClick = { shellActions.onSelectScene(DeskScene.CUSTOM_WALLPAPER) },
                                shape = RoundedCornerShape(10.dp),
                                color = deskColors.primaryAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "启用",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = deskColors.primaryAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Surface(
                            onClick = shellActions.onClearCustomWallpaper,
                            shape = RoundedCornerShape(10.dp),
                            color = deskColors.trackInactive.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "清除",
                                style = MaterialTheme.typography.labelMedium,
                                color = deskColors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "暗角遮罩",
                            style = MaterialTheme.typography.labelMedium,
                            color = deskColors.textSecondary
                        )
                        Slider(
                            value = preferences.customWallpaperScrimAlpha.coerceIn(0f, 0.40f),
                            onValueChange = shellActions.onCustomWallpaperScrimChange,
                            valueRange = 0f..0.40f,
                            modifier = Modifier
                                .weight(1f)
                                .height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = deskColors.primaryAccent,
                                activeTrackColor = deskColors.primaryAccent,
                                inactiveTrackColor = deskColors.trackInactive
                            )
                        )
                        Text(
                            text = "${(preferences.customWallpaperScrimAlpha * 100f).roundToInt()}%",
                            style = TabularNumberTextStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize
                            ),
                            color = deskColors.primaryAccent,
                            modifier = Modifier.width(38.dp)
                        )
                    }

                    SettingsSwitchRow(
                        label = "自定义壁纸使用深色夜灯色板",
                        subtitle = "关闭后切换为浅色暖阳卡片，适配明亮壁纸",
                        checked = preferences.customWallpaperUseDarkTheme,
                        onCheckedChange = shellActions.onCustomWallpaperDarkThemeChange
                    )
                }
            }
        }
    }
}
