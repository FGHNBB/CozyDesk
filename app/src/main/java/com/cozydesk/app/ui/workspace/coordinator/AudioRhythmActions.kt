package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.core.audio.SleepTimerScope
import com.cozydesk.app.domain.model.BreakAudioBehavior

/**
 * PRD #4: 番茄钟音频联动设置窄动作接口。
 */
@Immutable
data class AudioLinkageActions(
    val onSetAutoStartWhiteNoiseOnFocus: (Boolean) -> Unit = {},
    val onSetAutoResumeMusicOnFocus: (Boolean) -> Unit = {},
    val onSetBreakAudioBehavior: (BreakAudioBehavior) -> Unit = {},
    val onSetBreakDuckVolumeRatio: (Float) -> Unit = {},
    val onSetAutoStartBreakAfterFocus: (Boolean) -> Unit = {},
    val onSetAutoStartNextFocusAfterBreak: (Boolean) -> Unit = {}
) {
    companion object {
        val NoOp = AudioLinkageActions()
    }
}

/**
 * PRD #9: 纯音频定时淡出窄动作接口。
 */
@Immutable
data class SleepTimerActions(
    val onStart: (minutes: Int, scope: SleepTimerScope) -> Unit = { _, _ -> },
    val onSelectScope: (SleepTimerScope) -> Unit = {},
    val onExtend15Minutes: () -> Unit = {},
    val onCancel: () -> Unit = {}
) {
    companion object {
        val NoOp = SleepTimerActions()
    }
}
