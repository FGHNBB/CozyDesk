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
 * 用户持久化偏好配置（DataStore Preferences 映射）。
 */
data class UserPreferences(
    val isNightMode: Boolean = false,
    val keepScreenOn: Boolean = true,
    val visibleCards: Set<DeskCardType> = DeskCardType.entries.toSet(),
    val collapsedCards: Set<DeskCardType> = emptySet(),
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val enableSoundAlert: Boolean = true,
    val enableVibration: Boolean = true,
    val activeFocusTaskId: Long? = null,
    // Phase 3: 侧边导航栏/音乐抽屉折叠状态、音量、白噪音混音与 SAF 授权音乐目录
    val isNavRailCollapsed: Boolean = false,
    val isMusicDrawerOpen: Boolean = true,
    val musicVolume: Float = 0.8f,
    val whiteNoiseMasterVolume: Float = 0.7f,
    val enabledWhiteNoises: Set<String> = emptySet(),
    val whiteNoiseVolumes: Map<String, Float> = emptyMap(),
    val authorizedMusicFolders: Set<String> = emptySet(),
    // Phase 4: 网易云直连账号 Cookie、音质与 VIP 试听处理偏好
    val neteaseCookies: Map<String, String> = emptyMap(),
    val neteaseUid: Long? = null,
    val neteaseNickname: String? = null,
    val neteaseAvatarUrl: String? = null,
    val neteaseQualityLevel: String = NeteaseQualityLevel.HIGHER.apiValue,
    val skipVipPreview: Boolean = true
) {
    val themeMode: ThemeMode
        get() = if (isNightMode) ThemeMode.NIGHT else ThemeMode.DAY

    val parsedAuthorizedMusicFolders: List<AuthorizedMusicFolder>
        get() = authorizedMusicFolders.map { AuthorizedMusicFolder.decode(it) }

    val parsedNeteaseQuality: NeteaseQualityLevel
        get() = NeteaseQualityLevel.fromApiValue(neteaseQualityLevel)

    val hasNeteaseCookie: Boolean
        get() = !neteaseCookies["MUSIC_U"].isNullOrBlank()

    fun toCardStates(): Map<DeskCardType, CardUiState> = DeskCardType.entries.associateWith { type ->
        CardUiState(
            isVisible = type in visibleCards,
            isExpanded = type !in collapsedCards
        )
    }
}

/**
 * 番茄钟 4 种核心模式：专注、短休、长休、正计时。
 */
enum class PomodoroMode(
    val label: String,
    val phaseTitle: String
) {
    FOCUS("专注", "专注时段"),
    SHORT_BREAK("短休", "短暂休息"),
    LONG_BREAK("长休", "深度长休"),
    STOPWATCH("正计时", "沉浸正计时");

    val isBreak: Boolean
        get() = this == SHORT_BREAK || this == LONG_BREAK
}

/**
 * 番茄钟引擎对外暴露的实时状态。
 */
data class PomodoroTimerState(
    val mode: PomodoroMode = PomodoroMode.FOCUS,
    val isRunning: Boolean = false,
    val totalSeconds: Int = 25 * 60,
    val displaySeconds: Int = 25 * 60,
    val completedFocusInCycle: Int = 0,
    val activeTaskId: Long? = null,
    val activeTaskTitle: String? = null
) {
    val progress: Float
        get() = when (mode) {
            PomodoroMode.STOPWATCH -> (displaySeconds % 60) / 60f
            else -> if (totalSeconds <= 0) 0f else (displaySeconds.toFloat() / totalSeconds).coerceIn(0f, 1f)
        }

    val formattedTime: String
        get() {
            val safe = displaySeconds.coerceAtLeast(0)
            val hours = safe / 3600
            val minutes = (safe % 3600) / 60
            val seconds = safe % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%02d:%02d".format(minutes, seconds)
            }
        }

    val canRecordStopwatch: Boolean
        get() = mode == PomodoroMode.STOPWATCH && displaySeconds > 0
}

/**
 * 学习任务领域模型（对应 Room `tasks` 表）。
 */
data class StudyTask(
    val id: Long = 0L,
    val title: String,
    val subjectTag: String? = null,
    val estimatedPomodoros: Int = 1,
    val completedPomodoros: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

/**
 * 今日响应式专注统计（按本地自然日 00:00 起始汇总）。
 */
data class TodayFocusStats(
    val completedPomodoros: Int = 0,
    val totalFocusSeconds: Int = 0
) {
    val totalFocusMinutes: Int
        get() = totalFocusSeconds / 60
}

/**
 * 音乐播放器音源类型（Phase 3 本地 SAF + Phase 4 网易云自建 API）。
 */
enum class MusicSourceType(val label: String) {
    LOCAL("本地音乐"),
    NETEASE("网易云")
}

/**
 * 音乐播放器占位状态（Phase 3 接入 Media3）。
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
 * 白噪音音轨占位模型（Phase 3 接入 Media3 多音轨无缝混音）。
 */
data class WhiteNoiseChannelPreview(
    val id: String,
    val name: String,
    val rawResName: String,
    val isActive: Boolean = false,
    val volume: Float = 0.65f
)
