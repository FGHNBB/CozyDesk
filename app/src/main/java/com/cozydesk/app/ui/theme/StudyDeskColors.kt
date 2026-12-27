package com.cozydesk.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 通过 CompositionLocal 暴露的工作台语义色板。
 */
@Immutable
data class StudyDeskColors(
    val backgroundFallback: Color,
    val surfaceCard: Color,
    val surfaceCardElevated: Color,
    val cardBorder: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val trackInactive: Color,
    val onPrimaryAccent: Color,
    val vignetteEdge: Color,
    val isNight: Boolean
)

val DayStudyDeskColors = StudyDeskColors(
    backgroundFallback = CozyPalette.DayBackgroundFallback,
    surfaceCard = CozyPalette.DaySurfaceCard,
    surfaceCardElevated = CozyPalette.DaySurfaceCardElevated,
    cardBorder = CozyPalette.DayCardBorder,
    primaryAccent = CozyPalette.DayPrimaryAccent,
    secondaryAccent = CozyPalette.DaySecondaryAccent,
    textPrimary = CozyPalette.DayTextPrimary,
    textSecondary = CozyPalette.DayTextSecondary,
    trackInactive = CozyPalette.DayTrackInactive,
    onPrimaryAccent = CozyPalette.DayOnPrimary,
    vignetteEdge = CozyPalette.DayVignetteEdge,
    isNight = false
)

val NightStudyDeskColors = StudyDeskColors(
    backgroundFallback = CozyPalette.NightBackgroundFallback,
    surfaceCard = CozyPalette.NightSurfaceCard,
    surfaceCardElevated = CozyPalette.NightSurfaceCardElevated,
    cardBorder = CozyPalette.NightCardBorder,
    primaryAccent = CozyPalette.NightPrimaryAccent,
    secondaryAccent = CozyPalette.NightSecondaryAccent,
    textPrimary = CozyPalette.NightTextPrimary,
    textSecondary = CozyPalette.NightTextSecondary,
    trackInactive = CozyPalette.NightTrackInactive,
    onPrimaryAccent = CozyPalette.NightOnPrimary,
    vignetteEdge = CozyPalette.NightVignetteEdge,
    isNight = true
)

val LocalStudyDeskColors = staticCompositionLocalOf<StudyDeskColors> {
    DayStudyDeskColors
}
