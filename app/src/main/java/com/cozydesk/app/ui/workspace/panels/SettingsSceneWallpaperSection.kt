package com.cozydesk.app.ui.workspace.panels

import android.annotation.SuppressLint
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import com.cozydesk.app.ui.workspace.coordinator.ShellActions
import java.io.File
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

private data class AssetStatusItem(
    val label: String,
    val resHint: String,
    val isCustomAsset: Boolean,
    val customBadgeText: String,
    val fallbackBadgeText: String
)

@SuppressLint("DiscouragedApi")
@Composable
internal fun ReadOnlyAssetStatusCard(
    customWallpaperPath: String?
) {
    val context = LocalContext.current
    val deskColors = CozyDeskTheme.colors

    val sceneStatuses = remember(context, customWallpaperPath) {
        val builtIn = DeskScene.builtInScenes.map { scene ->
            val resName = scene.drawableResName.orEmpty()
            val exists = resName.isNotBlank() &&
                context.resources.getIdentifier(resName, "drawable", context.packageName) != 0
            AssetStatusItem(
                label = scene.displayName,
                resHint = "drawable-nodpi/$resName",
                isCustomAsset = exists,
                customBadgeText = "自定义素材",
                fallbackBadgeText = "内置 Canvas 兜底"
            )
        }
        val customExists = !customWallpaperPath.isNullOrBlank() && File(customWallpaperPath).exists()
        builtIn + AssetStatusItem(
            label = "自定义壁纸",
            resHint = "filesDir/custom_wallpapers/",
            isCustomAsset = customExists,
            customBadgeText = "已导入本地图片",
            fallbackBadgeText = "未导入"
        )
    }

    val audioStatuses = remember(context) {
        val sfx = listOf(
            "专注结束音效" to "sfx_timer_focus_end",
            "休息结束音效" to "sfx_timer_break_end"
        ).map { (label, resName) ->
            val exists = context.resources.getIdentifier(resName, "raw", context.packageName) != 0
            AssetStatusItem(
                label = label,
                resHint = "raw/$resName",
                isCustomAsset = exists,
                customBadgeText = "自定义音效",
                fallbackBadgeText = "内置合成风铃兜底"
            )
        }
        val noises = WhiteNoiseId.entries.map { id ->
            val exists = context.resources.getIdentifier(id.rawResName, "raw", context.packageName) != 0
            AssetStatusItem(
                label = id.displayName,
                resHint = "raw/${id.rawResName}",
                isCustomAsset = exists,
                customBadgeText = "自定义音轨",
                fallbackBadgeText = "程序化环境音兜底"
            )
        }
        sfx + noises
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "场景与音频素材状态（只读）",
            style = MaterialTheme.typography.titleSmall,
            color = deskColors.primaryAccent
        )
        Text(
            text = "放入对应资源文件即可零代码自动替换内置兜底，详见项目 README.md",
            style = MaterialTheme.typography.bodySmall,
            color = deskColors.textSecondary
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = deskColors.surfaceCardElevated.copy(alpha = 0.54f),
            border = BorderStroke(1.dp, deskColors.cardBorder.copy(alpha = 0.78f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "视觉场景素材",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                sceneStatuses.forEach { item ->
                    AssetStatusRow(item = item)
                }

                HorizontalDivider(
                    color = deskColors.cardBorder.copy(alpha = 0.45f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Text(
                    text = "提示音与白噪音素材",
                    style = MaterialTheme.typography.labelLarge,
                    color = deskColors.textPrimary
                )
                audioStatuses.forEach { item ->
                    AssetStatusRow(item = item)
                }

                HorizontalDivider(
                    color = deskColors.cardBorder.copy(alpha = 0.45f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Text(
                    text = "素材致谢：内置壁纸源自 Unsplash License，提示音与白噪音源自 Freesound CC0 1.0，完整署名见仓库 ATTRIBUTION.md。",
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun AssetStatusRow(item: AssetStatusItem) {
    val deskColors = CozyDeskTheme.colors
    val badgeColor = if (item.isCustomAsset) {
        deskColors.secondaryAccent
    } else {
        deskColors.textSecondary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodySmall,
                color = deskColors.textPrimary,
                maxLines = 1
            )
            Text(
                text = item.resHint,
                style = MaterialTheme.typography.labelSmall,
                color = deskColors.textSecondary.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
        ) {
            Text(
                text = if (item.isCustomAsset) item.customBadgeText else item.fallbackBadgeText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
