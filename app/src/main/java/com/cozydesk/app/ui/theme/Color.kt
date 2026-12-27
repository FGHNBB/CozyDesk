package com.cozydesk.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * CozyDesk 昼夜全套语义色值常量。
 * 严格遵循设计规范：全应用严禁使用纯白 (#FFFFFF) 与纯黑 (#000000)。
 */
object CozyPalette {
    // 午后暖阳 (Day Mode)
    val DayBackgroundFallback = Color(0xFFF3E9DC)
    val DaySurfaceCard = Color(0xC7FFFBF5)           // 78% 暖白半透
    val DaySurfaceCardElevated = Color(0xEBFFFDF9)   // 92% 暖白高亮层
    val DayCardBorder = Color(0xA6E6D5C3)            // 65% 1dp 描边
    val DayPrimaryAccent = Color(0xFFC87D55)         // 焦糖暖木
    val DaySecondaryAccent = Color(0xFF7A9A7E)       // 鼠尾草绿
    val DayTextPrimary = Color(0xFF3D2E24)           // 深可可棕
    val DayTextSecondary = Color(0xFF7A6A5F)
    val DayTrackInactive = Color(0xFFE8DDD0)
    val DayOnPrimary = Color(0xFFFFFBF5)
    val DayVignetteEdge = Color(0x2E3D2E24)          // 18% 暖棕柔光暗角

    // 雨夜台灯 (Night Mode)
    val NightBackgroundFallback = Color(0xFF1C1714)
    val NightSurfaceCard = Color(0xC228211C)         // 76% 深咖半透
    val NightSurfaceCardElevated = Color(0xEB322923) // 92% 深咖高亮层
    val NightCardBorder = Color(0x735C4B3E)          // 45% 1dp 微光描边
    val NightPrimaryAccent = Color(0xFFE5A967)       // 钨丝暖琥珀
    val NightSecondaryAccent = Color(0xFF86A88A)     // 柔月光绿
    val NightTextPrimary = Color(0xFFF2E8DC)         // 暖象牙白
    val NightTextSecondary = Color(0xFFA8998B)
    val NightTrackInactive = Color(0xFF3E332B)
    val NightOnPrimary = Color(0xFF28211C)
    val NightVignetteEdge = Color(0x2E120E0B)        // 18% 深咖柔光暗角
}
