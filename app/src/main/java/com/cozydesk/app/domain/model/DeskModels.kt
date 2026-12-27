package com.cozydesk.app.domain.model

/**
 * 昼夜氛围主题模式。
 */
enum class ThemeMode(val displayName: String) {
    DAY("午后暖阳"),
    NIGHT("雨夜台灯");

    fun toggle(): ThemeMode = if (this == DAY) NIGHT else DAY
}

/**
 * 工作台四大核心模块化卡片类型。
 */
enum class DeskCardType(
    val title: String,
    val description: String
) {
    POMODORO("番茄专注", "倒计时与专注节律"),
    PLANNER("今日计划", "学习待办与番茄联动"),
    MUSIC("书桌音乐", "本地文件夹 / 网易云双源"),
    WHITE_NOISE("白噪音混音", "多音轨氛围自由叠加")
}

/**
 * 单张卡片的展示状态（显隐 + 展开/收起）。
 */
data class CardUiState(
    val isVisible: Boolean = true,
    val isExpanded: Boolean = true
)

/**
 * Phase 1 番茄钟占位状态（Phase 2 接入真实状态机与前台服务）。
 */
data class PomodoroPreviewState(
    val phaseLabel: String = "专注中",
    val remainingSeconds: Int = 25 * 60,
    val totalSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val completedSessions: Int = 2,
    val dailyGoalSessions: Int = 6
) {
    val progress: Float
        get() = if (totalSeconds <= 0) 0f else (remainingSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f)

    val formattedTime: String
        get() {
            val minutes = (remainingSeconds / 60).coerceAtLeast(0)
            val seconds = (remainingSeconds % 60).coerceAtLeast(0)
            return "%02d:%02d".format(minutes, seconds)
        }
}

/**
 * Phase 1 模拟学习任务模型（Phase 2 接入 Room 持久化）。
 */
data class StudyTaskPreview(
    val id: String,
    val title: String,
    val tag: String,
    val completedPomodoros: Int,
    val estimatedPomodoros: Int,
    val isCompleted: Boolean = false,
    val isActiveFocus: Boolean = false
)

/**
 * 音乐播放器音源类型（Phase 3 本地 SAF + Phase 4 网易云自建 API）。
 */
enum class MusicSourceType(val label: String) {
    LOCAL("本地音乐"),
    NETEASE("网易云")
}

/**
 * Phase 1 音乐播放器占位状态。
 */
data class MusicPlayerPreviewState(
    val source: MusicSourceType = MusicSourceType.LOCAL,
    val trackTitle: String = "午后红茶与旧书页 (Lo-Fi)",
    val artistName: String = "CozyDesk 书桌精选",
    val isPlaying: Boolean = false,
    val progress: Float = 0.36f,
    val currentTimeText: String = "01:24",
    val durationText: String = "03:52"
)

/**
 * Phase 1 白噪音音轨占位模型（Phase 3 接入 Media3 多音轨无缝混音）。
 */
data class WhiteNoiseChannelPreview(
    val id: String,
    val name: String,
    val rawResName: String,
    val isActive: Boolean = false,
    val volume: Float = 0.65f
)
