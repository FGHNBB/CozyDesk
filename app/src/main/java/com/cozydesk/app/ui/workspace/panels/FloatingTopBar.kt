package com.cozydesk.app.ui.workspace.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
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
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.ui.components.LocalOverlayMenuController
import com.cozydesk.app.ui.components.OverlayMenuRequest
import com.cozydesk.app.ui.theme.CozyDeskTheme
import com.cozydesk.app.ui.theme.TabularNumberTextStyle
import kotlin.math.roundToInt

/**
 * 轻量悬浮顶部栏（拆分为 3 枚独立暖色磨砂胶囊，留白透出背后书房窗景）：
 * - 左胶囊：4 套内置场景 + SAF 自定义壁纸切换弹出菜单（含暗角与明暗色板快捷调节）
 * - 中胶囊：番茄钟模式切换（专注 / 短休 / 长休 / 正计时）
 * - 右胶囊：专注音乐台开关 / 待办速览开关 / 屏幕常亮开关
 */
@Composable
fun FloatingTopBar(
    currentScene: DeskScene,
    hasCustomWallpaper: Boolean,
    customWallpaperScrimAlpha: Float,
    customWallpaperUseDarkTheme: Boolean,
    pomodoroMode: PomodoroMode,
    isMusicDrawerOpen: Boolean,
    isQuickPlannerOpen: Boolean,
    isKeepScreenOn: Boolean,
    activeTaskCount: Int,
    onSelectScene: (DeskScene) -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onCustomWallpaperScrimChange: (Float) -> Unit,
    onCustomWallpaperDarkThemeChange: (Boolean) -> Unit,
    onSelectPomodoroMode: (PomodoroMode) -> Unit,
    onToggleMusicDrawer: () -> Unit,
    onToggleQuickPlanner: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    val overlayMenuController = LocalOverlayMenuController.current
    val sceneMenuId = "floating_top_bar_scene_menu"
    var sceneAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    val sceneMenuExpanded = overlayMenuController?.activeRequest?.id == sceneMenuId

    val latestCurrentScene by rememberUpdatedState(currentScene)
    val latestHasCustomWallpaper by rememberUpdatedState(hasCustomWallpaper)
    val latestScrimAlpha by rememberUpdatedState(customWallpaperScrimAlpha)
    val latestUseDarkTheme by rememberUpdatedState(customWallpaperUseDarkTheme)
    val latestOnSelectScene by rememberUpdatedState(onSelectScene)
    val latestOnPickCustomWallpaper by rememberUpdatedState(onPickCustomWallpaper)
    val latestOnScrimChange by rememberUpdatedState(onCustomWallpaperScrimChange)
    val latestOnDarkThemeChange by rememberUpdatedState(onCustomWallpaperDarkThemeChange)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val showFullLabels = maxWidth >= 700.dp
        val showCompactLabels = maxWidth >= 520.dp
        val isVeryNarrow = maxWidth < 430.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. 左胶囊：多场景与自定义壁纸选择器（点击展开同窗口毛玻璃二级菜单）
            Box {
                Surface(
                    onClick = {
                        val controller = overlayMenuController ?: return@Surface
                        if (sceneMenuExpanded) {
                            controller.dismiss(sceneMenuId)
                        } else {
                            controller.show(
                                OverlayMenuRequest(
                                    id = sceneMenuId,
                                    anchorBoundsInRoot = sceneAnchorBounds,
                                    width = 276.dp,
                                    alignEnd = false,
                                    offsetY = 8.dp
                                ) { dismiss ->
                                    val menuColors = CozyDeskTheme.colors
                                    val activeScene = latestCurrentScene
                                    val hasCustom = latestHasCustomWallpaper
                                    val scrimAlpha = latestScrimAlpha
                                    val useDark = latestUseDarkTheme
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "书房沉浸场景",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = menuColors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )

                                        DeskScene.builtInScenes.forEach { scene ->
                                            SceneMenuOptionRow(
                                                icon = sceneIcon(scene),
                                                title = scene.displayName,
                                                subtitle = scene.shortDescription,
                                                selected = activeScene == scene,
                                                onClick = {
                                                    latestOnSelectScene(scene)
                                                    dismiss()
                                                }
                                            )
                                        }

                                        HorizontalDivider(
                                            color = menuColors.cardBorder.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        )

                                        if (hasCustom) {
                                            SceneMenuOptionRow(
                                                icon = Icons.Rounded.Wallpaper,
                                                title = DeskScene.CUSTOM_WALLPAPER.displayName,
                                                subtitle = "已保存在本地，随时可调暗角与色板",
                                                selected = activeScene == DeskScene.CUSTOM_WALLPAPER,
                                                onClick = {
                                                    latestOnSelectScene(DeskScene.CUSTOM_WALLPAPER)
                                                    dismiss()
                                                }
                                            )
                                        }

                                        Surface(
                                            onClick = {
                                                dismiss()
                                                latestOnPickCustomWallpaper()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            color = menuColors.primaryAccent.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, menuColors.primaryAccent.copy(alpha = 0.42f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                                    contentDescription = null,
                                                    tint = menuColors.primaryAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = if (hasCustom) "更换自定义壁纸" else "+ 自定义壁纸",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = menuColors.primaryAccent
                                                )
                                            }
                                        }

                                        if (hasCustom && activeScene == DeskScene.CUSTOM_WALLPAPER) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(14.dp),
                                                color = menuColors.surfaceCardElevated.copy(alpha = 0.56f),
                                                border = BorderStroke(1.dp, menuColors.cardBorder.copy(alpha = 0.7f))
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "壁纸暗角遮罩",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = menuColors.textSecondary
                                                        )
                                                        Text(
                                                            text = "${(scrimAlpha * 100f).roundToInt()}%",
                                                            style = TabularNumberTextStyle.copy(
                                                                fontSize = MaterialTheme.typography.labelSmall.fontSize
                                                            ),
                                                            color = menuColors.primaryAccent
                                                        )
                                                    }
                                                    Slider(
                                                        value = scrimAlpha.coerceIn(0f, 0.40f),
                                                        onValueChange = latestOnScrimChange,
                                                        valueRange = 0f..0.40f,
                                                        modifier = Modifier.height(22.dp),
                                                        colors = SliderDefaults.colors(
                                                            thumbColor = menuColors.primaryAccent,
                                                            activeTrackColor = menuColors.primaryAccent,
                                                            inactiveTrackColor = menuColors.trackInactive
                                                        )
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        PaletteTogglePill(
                                                            label = "浅色暖阳面板",
                                                            selected = !useDark,
                                                            onClick = { latestOnDarkThemeChange(false) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        PaletteTogglePill(
                                                            label = "深色夜灯面板",
                                                            selected = useDark,
                                                            onClick = { latestOnDarkThemeChange(true) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .height(44.dp)
                        .onGloballyPositioned { coords ->
                            val bounds = coords.boundsInRoot()
                            sceneAnchorBounds = bounds
                            overlayMenuController?.updateAnchorIfActive(sceneMenuId, bounds)
                        },
                    shape = RoundedCornerShape(22.dp),
                    color = deskColors.surfaceCard,
                    border = BorderStroke(
                        1.dp,
                        if (sceneMenuExpanded) deskColors.primaryAccent.copy(alpha = 0.65f) else deskColors.cardBorder
                    ),
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (showCompactLabels) 13.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = sceneIcon(currentScene),
                            contentDescription = "切换书房场景",
                            tint = deskColors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        if (showCompactLabels) {
                            Text(
                                text = currentScene.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = deskColors.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (!isVeryNarrow) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = deskColors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 2. 中胶囊：番茄钟 4 模式切换
            Surface(
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder),
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isVeryNarrow) 2.dp else 3.dp)
                ) {
                    PomodoroMode.entries.forEach { mode ->
                        val selected = pomodoroMode == mode
                        val accent = if (mode.isBreak) {
                            deskColors.secondaryAccent
                        } else {
                            deskColors.primaryAccent
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelectPomodoroMode(mode) },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) deskColors.surfaceCardElevated else Color.Transparent,
                            border = if (selected) {
                                BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            } else {
                                null
                            },
                            shadowElevation = 0.dp
                        ) {
                            Box(
                                modifier = Modifier.padding(
                                    horizontal = when {
                                        showCompactLabels -> 13.dp
                                        isVeryNarrow -> 7.dp
                                        else -> 9.dp
                                    }
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) accent else deskColors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. 右胶囊：专注音乐台 / 待办速览 / 屏幕常亮
            Surface(
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = deskColors.surfaceCard,
                border = BorderStroke(1.dp, deskColors.cardBorder),
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isVeryNarrow) 2.dp else 4.dp)
                ) {
                    TopCapsuleActionChip(
                        icon = Icons.Rounded.Headphones,
                        label = when {
                            showFullLabels -> "专注音乐台"
                            showCompactLabels -> "音乐台"
                            else -> null
                        },
                        contentDescription = "专注音乐台",
                        isActive = isMusicDrawerOpen,
                        activeColor = deskColors.primaryAccent,
                        onClick = onToggleMusicDrawer
                    )

                    TopCapsuleActionChip(
                        icon = Icons.Rounded.Checklist,
                        label = when {
                            showFullLabels -> "待办速览"
                            showCompactLabels -> "待办"
                            else -> null
                        },
                        badgeCount = activeTaskCount,
                        contentDescription = "待办速览",
                        isActive = isQuickPlannerOpen,
                        activeColor = deskColors.secondaryAccent,
                        onClick = onToggleQuickPlanner
                    )

                    TopCapsuleActionChip(
                        icon = Icons.Rounded.Lightbulb,
                        label = if (showFullLabels) "屏幕常亮" else null,
                        contentDescription = if (isKeepScreenOn) "屏幕常亮：已开启" else "屏幕常亮：已关闭",
                        isActive = isKeepScreenOn,
                        activeColor = deskColors.primaryAccent,
                        onClick = onToggleKeepScreenOn
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneMenuOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) deskColors.primaryAccent.copy(alpha = 0.18f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, deskColors.primaryAccent.copy(alpha = 0.48f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) deskColors.primaryAccent else deskColors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = deskColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "当前场景",
                    tint = deskColors.primaryAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PaletteTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deskColors = CozyDeskTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) deskColors.primaryAccent.copy(alpha = 0.18f) else deskColors.surfaceCardElevated,
        border = BorderStroke(
            1.dp,
            if (selected) deskColors.primaryAccent.copy(alpha = 0.5f) else deskColors.cardBorder
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) deskColors.primaryAccent else deskColors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TopCapsuleActionChip(
    icon: ImageVector,
    label: String?,
    contentDescription: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    badgeCount: Int = 0
) {
    val deskColors = CozyDeskTheme.colors
    val containerColor = if (isActive) {
        activeColor.copy(alpha = 0.18f)
    } else {
        Color.Transparent
    }
    val tint = if (isActive) activeColor else deskColors.textSecondary

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = if (isActive) BorderStroke(1.dp, activeColor.copy(alpha = 0.38f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 11.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
            if (label != null) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActive) deskColors.textPrimary else deskColors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badgeCount > 0 && label != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = badgeCount.toString(),
                    style = TabularNumberTextStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize
                    ),
                    color = tint
                )
            }
        }
    }
}

private fun sceneIcon(scene: DeskScene): ImageVector = when (scene) {
    DeskScene.AFTERNOON_SUN -> Icons.Rounded.WbSunny
    DeskScene.RAINY_LAMP -> Icons.Rounded.Bedtime
    DeskScene.SNOW_CABIN -> Icons.Rounded.AcUnit
    DeskScene.MIDNIGHT_LIBRARY -> Icons.Rounded.LocalLibrary
    DeskScene.CUSTOM_WALLPAPER -> Icons.Rounded.Wallpaper
}
