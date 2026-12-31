package com.cozydesk.app.ui.workspace

import androidx.compose.runtime.Immutable
import com.cozydesk.app.ui.workspace.coordinator.AudioLinkageActions
import com.cozydesk.app.ui.workspace.coordinator.DeskCompanionActions
import com.cozydesk.app.ui.workspace.coordinator.InsightsBackupActions
import com.cozydesk.app.ui.workspace.coordinator.MusicActions
import com.cozydesk.app.ui.workspace.coordinator.NeteaseActions
import com.cozydesk.app.ui.workspace.coordinator.PomodoroActions
import com.cozydesk.app.ui.workspace.coordinator.ShellActions
import com.cozydesk.app.ui.workspace.coordinator.SleepTimerActions
import com.cozydesk.app.ui.workspace.coordinator.TaskActions
import com.cozydesk.app.ui.workspace.coordinator.WhiteNoiseActions

/**
 * 工作台 UI 回调聚合体：由原先 73 个平铺 lambda 折叠为窄域 `@Immutable` 动作接口。
 */
@Immutable
data class WorkspaceActions(
    val shell: ShellActions,
    val pomodoro: PomodoroActions,
    val tasks: TaskActions,
    val music: MusicActions,
    val whiteNoise: WhiteNoiseActions,
    val netease: NeteaseActions,
    val insightsBackup: InsightsBackupActions,
    val audioLinkage: AudioLinkageActions = AudioLinkageActions.NoOp,
    val sleepTimer: SleepTimerActions = SleepTimerActions.NoOp,
    val companion: DeskCompanionActions = DeskCompanionActions.NoOp
)
