package com.cozydesk.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * OPPO Pad 5 Pro 13.8" 横屏与分屏响应式断点及布局尺寸的单一可信源。
 */
object WindowLayoutPolicy {
    val WIDE_SCREEN_MIN_WIDTH: Dp = 1100.dp
    val COMPACT_MIN_WIDTH: Dp = 720.dp
    val COMPACT_MIN_HEIGHT: Dp = 580.dp

    val WIDE_DRAWER_WIDTH: Dp = 368.dp
    val MEDIUM_DRAWER_WIDTH: Dp = 340.dp
    val RAIL_EXPANDED_WIDTH: Dp = 180.dp
    val RAIL_COLLAPSED_WIDTH: Dp = 52.dp

    val POMODORO_INLINE_TASK_MIN_WIDTH: Dp = 700.dp
    val POMODORO_WIDE_BANNER_MIN_WIDTH: Dp = 600.dp
    val POMODORO_ULTRA_NARROW_MAX_WIDTH: Dp = 360.dp
    val FOCUS_WIDE_BANNER_MAX_WIDTH: Dp = 760.dp
    val FOCUS_COMPACT_BANNER_MAX_WIDTH: Dp = 560.dp

    fun isWideScreen(maxWidth: Dp, maxHeight: Dp): Boolean =
        maxWidth >= WIDE_SCREEN_MIN_WIDTH && maxHeight >= COMPACT_MIN_HEIGHT

    fun isCompactWindow(maxWidth: Dp, maxHeight: Dp): Boolean =
        maxWidth < COMPACT_MIN_WIDTH || maxHeight < COMPACT_MIN_HEIGHT

    fun sideDrawerWidth(maxWidth: Dp): Dp = when {
        maxWidth >= WIDE_SCREEN_MIN_WIDTH -> WIDE_DRAWER_WIDTH
        maxWidth >= COMPACT_MIN_WIDTH -> MEDIUM_DRAWER_WIDTH
        else -> (maxWidth - 28.dp).coerceIn(290.dp, WIDE_DRAWER_WIDTH)
    }

    fun focusBannerMaxWidth(centralWidth: Dp): Dp =
        if (centralWidth >= POMODORO_WIDE_BANNER_MIN_WIDTH) {
            FOCUS_WIDE_BANNER_MAX_WIDTH
        } else {
            FOCUS_COMPACT_BANNER_MAX_WIDTH
        }

    fun estimatedPomodoroBannerHeight(centralWidth: Dp): Dp = when {
        centralWidth >= POMODORO_INLINE_TASK_MIN_WIDTH -> 78.dp
        centralWidth >= POMODORO_WIDE_BANNER_MIN_WIDTH -> 96.dp
        centralWidth >= POMODORO_ULTRA_NARROW_MAX_WIDTH -> 114.dp
        else -> 142.dp
    }
}
