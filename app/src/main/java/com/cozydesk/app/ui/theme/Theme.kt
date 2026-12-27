package com.cozydesk.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import com.cozydesk.app.domain.model.ThemeMode

private const val THEME_TRANSITION_DURATION_MS = 520

/**
 * CozyDesk 主题入口。
 * 对昼夜两套语义色板全部应用 animateColorAsState，实现丝滑的「午后暖阳 <-> 雨夜台灯」过渡。
 */
@Composable
fun CozyDeskTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val target = if (themeMode == ThemeMode.NIGHT) NightStudyDeskColors else DayStudyDeskColors
    val spec = tween<androidx.compose.ui.graphics.Color>(durationMillis = THEME_TRANSITION_DURATION_MS)

    val backgroundFallback by animateColorAsState(target.backgroundFallback, spec, label = "bgFallback")
    val surfaceCard by animateColorAsState(target.surfaceCard, spec, label = "surfaceCard")
    val surfaceCardElevated by animateColorAsState(target.surfaceCardElevated, spec, label = "surfaceCardElevated")
    val cardBorder by animateColorAsState(target.cardBorder, spec, label = "cardBorder")
    val primaryAccent by animateColorAsState(target.primaryAccent, spec, label = "primaryAccent")
    val secondaryAccent by animateColorAsState(target.secondaryAccent, spec, label = "secondaryAccent")
    val textPrimary by animateColorAsState(target.textPrimary, spec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, spec, label = "textSecondary")
    val trackInactive by animateColorAsState(target.trackInactive, spec, label = "trackInactive")
    val onPrimaryAccent by animateColorAsState(target.onPrimaryAccent, spec, label = "onPrimaryAccent")
    val vignetteEdge by animateColorAsState(target.vignetteEdge, spec, label = "vignetteEdge")

    val animatedDeskColors = StudyDeskColors(
        backgroundFallback = backgroundFallback,
        surfaceCard = surfaceCard,
        surfaceCardElevated = surfaceCardElevated,
        cardBorder = cardBorder,
        primaryAccent = primaryAccent,
        secondaryAccent = secondaryAccent,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        trackInactive = trackInactive,
        onPrimaryAccent = onPrimaryAccent,
        vignetteEdge = vignetteEdge,
        isNight = target.isNight
    )

    val materialColorScheme = if (themeMode == ThemeMode.NIGHT) {
        darkColorScheme(
            primary = primaryAccent,
            onPrimary = onPrimaryAccent,
            secondary = secondaryAccent,
            onSecondary = onPrimaryAccent,
            background = backgroundFallback,
            onBackground = textPrimary,
            surface = surfaceCardElevated,
            onSurface = textPrimary,
            surfaceVariant = trackInactive,
            onSurfaceVariant = textSecondary,
            outline = cardBorder
        )
    } else {
        lightColorScheme(
            primary = primaryAccent,
            onPrimary = onPrimaryAccent,
            secondary = secondaryAccent,
            onSecondary = onPrimaryAccent,
            background = backgroundFallback,
            onBackground = textPrimary,
            surface = surfaceCardElevated,
            onSurface = textPrimary,
            surfaceVariant = trackInactive,
            onSurfaceVariant = textSecondary,
            outline = cardBorder
        )
    }

    CompositionLocalProvider(LocalStudyDeskColors provides animatedDeskColors) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = CozyDeskTypography,
            content = content
        )
    }
}

object CozyDeskTheme {
    val colors: StudyDeskColors
        @Composable
        @ReadOnlyComposable
        get() = LocalStudyDeskColors.current
}
