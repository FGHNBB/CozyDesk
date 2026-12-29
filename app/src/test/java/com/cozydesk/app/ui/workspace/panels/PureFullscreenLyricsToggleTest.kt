package com.cozydesk.app.ui.workspace.panels

import org.junit.Assert.assertEquals
import org.junit.Test

class PureFullscreenLyricsToggleTest {

    @Test
    fun clickingLyricsPillWhileHiddenOnNeteaseTrack_showsLyricsWithoutOpeningStylePanel() {
        val action = resolveLyricsPillAction(
            isLyricsEnabled = false,
            isNeteaseTrack = true,
            isPanelOpen = false
        )
        assertEquals(LyricsPillAction(enableLyrics = true, nextPanelOpen = false), action)
    }

    @Test
    fun clickingLyricsPillWhileVisible_togglesStylePanel() {
        val openAction = resolveLyricsPillAction(
            isLyricsEnabled = true,
            isNeteaseTrack = true,
            isPanelOpen = false
        )
        assertEquals(LyricsPillAction(enableLyrics = false, nextPanelOpen = true), openAction)

        val closeAction = resolveLyricsPillAction(
            isLyricsEnabled = true,
            isNeteaseTrack = true,
            isPanelOpen = true
        )
        assertEquals(LyricsPillAction(enableLyrics = false, nextPanelOpen = false), closeAction)
    }

    @Test
    fun clickingLyricsPillWhileHiddenOnNonNeteaseTrack_reEnablesLyricsAndOpensPanel() {
        val action = resolveLyricsPillAction(
            isLyricsEnabled = false,
            isNeteaseTrack = false,
            isPanelOpen = false
        )
        assertEquals(LyricsPillAction(enableLyrics = true, nextPanelOpen = true), action)
    }
}
