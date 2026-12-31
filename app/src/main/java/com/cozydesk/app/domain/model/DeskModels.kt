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
 * 沉浸式书房场景类型（4 套内置场景 + SAF 持久化自定义壁纸）。
 */
enum class DeskScene(
    val id: String,
    val displayName: String,
    val shortDescription: String,
    val drawableResName: String?,
    val defaultIsNight: Boolean
) {
    AFTERNOON_SUN(
        id = "afternoon_sun",
        displayName = "午后暖阳",
        shortDescription = "斜阳暖窗与木质书桌",
        drawableResName = "bg_room_day",
        defaultIsNight = false
    ),
    RAINY_LAMP(
        id = "rainy_lamp",
        displayName = "雨夜台灯",
        shortDescription = "夜雨窗棂与暖光台灯",
        drawableResName = "bg_room_night",
        defaultIsNight = true
    ),
    SNOW_CABIN(
        id = "snow_cabin",
        displayName = "雪山木屋",
        shortDescription = "松林雪景与壁炉余温",
        drawableResName = "bg_room_snow_cabin",
        defaultIsNight = false
    ),
    MIDNIGHT_LIBRARY(
        id = "midnight_library",
        displayName = "深夜图书馆",
        shortDescription = "胡桃书架与静谧台灯",
        drawableResName = "bg_room_midnight_library",
        defaultIsNight = true
    ),
    CUSTOM_WALLPAPER(
        id = "custom_wallpaper",
        displayName = "自定义壁纸",
        shortDescription = "导入本地图片并调节暗角",
        drawableResName = null,
        defaultIsNight = true
    );

    companion object {
        val builtInScenes: List<DeskScene>
            get() = listOf(AFTERNOON_SUN, RAINY_LAMP, SNOW_CABIN, MIDNIGHT_LIBRARY)

        fun fromId(id: String?, fallbackIsNight: Boolean): DeskScene {
            if (!id.isNullOrBlank()) {
                entries.firstOrNull { it.id == id }?.let { return it }
            }
            return if (fallbackIsNight) RAINY_LAMP else AFTERNOON_SUN
        }
    }
}

/**
 * 用户持久化偏好配置（DataStore Preferences 映射）。
 */
data class UserPreferences(
    val isNightMode: Boolean = false,
    val keepScreenOn: Boolean = true,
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
    val skipVipPreview: Boolean = true,
    // Phase 5: 多场景、自定义壁纸与省电静态背景偏好
    val selectedSceneId: String? = null,
    val customWallpaperPath: String? = null,
    val customWallpaperScrimAlpha: Float = 0.18f,
    val customWallpaperUseDarkTheme: Boolean = true,
    val staticBackgroundPowerSave: Boolean = false,
    // Issue #9: 全屏专注网易云歌词显示与样式持久化偏好
    val lyricStyle: LyricStyleConfig = LyricStyleConfig(),
    // 专注音乐台开屏默认标签页（默认网易云）
    val defaultMusicSource: MusicSourceType = MusicSourceType.NETEASE,
    // 白噪音 5 个手动预设槽位（默认全部置空、不自动保存）、上次选中槽位与一键关闭前的恢复快照
    val whiteNoisePresets: List<WhiteNoisePresetSlot> = WhiteNoisePresetSlot.emptySlots(),
    val activeWhiteNoisePresetSlot: Int? = null,
    val lastWhiteNoiseToggleSnapshot: WhiteNoiseSnapshot? = null,
    // PRD #4: 番茄钟音频联动与自动衔接偏好（默认全关/保持播放，零影响既有行为）
    val autoStartWhiteNoiseOnFocus: Boolean = false,
    val autoResumeMusicOnFocus: Boolean = false,
    val breakAudioBehavior: BreakAudioBehavior = BreakAudioBehavior.KEEP_PLAYING,
    val breakDuckVolumeRatio: Float = BreakAudioBehavior.DEFAULT_DUCK_VOLUME_RATIO,
    val autoStartBreakAfterFocus: Boolean = false,
    val autoStartNextFocusAfterBreak: Boolean = false,
    // PRD #7: 专注空间倒数日胶囊显隐开关（默认开启）
    val showFocusCountdownPill: Boolean = true,
    // PRD #3: 每日与每周专注目标（分钟）
    val dailyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES,
    val weeklyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES,
    // PRD #8: 自动静默本地备份（全部为本机状态，SAF 目录 URI 与名称严禁进入脱敏备份 JSON）
    val autoBackupEnabled: Boolean = false,
    val autoBackupRetentionCount: Int = 7,
    val autoBackupFolderUri: String? = null,
    val autoBackupFolderName: String? = null,
    val lastAutoBackupAtMillis: Long? = null,
    val lastAutoBackupError: String? = null
) {
    val deskScene: DeskScene
        get() {
            val resolved = DeskScene.fromId(selectedSceneId, fallbackIsNight = isNightMode)
            return if (resolved == DeskScene.CUSTOM_WALLPAPER && customWallpaperPath.isNullOrBlank()) {
                if (isNightMode) DeskScene.RAINY_LAMP else DeskScene.AFTERNOON_SUN
            } else {
                resolved
            }
        }

    val themeMode: ThemeMode
        get() = when (val scene = deskScene) {
            DeskScene.CUSTOM_WALLPAPER -> if (customWallpaperUseDarkTheme) ThemeMode.NIGHT else ThemeMode.DAY
            else -> if (scene.defaultIsNight) ThemeMode.NIGHT else ThemeMode.DAY
        }

    val parsedAuthorizedMusicFolders: List<AuthorizedMusicFolder>
        get() = authorizedMusicFolders.map { AuthorizedMusicFolder.decode(it) }

    val parsedNeteaseQuality: NeteaseQualityLevel
        get() = NeteaseQualityLevel.fromApiValue(neteaseQualityLevel)

    val hasNeteaseCookie: Boolean
        get() = !neteaseCookies["MUSIC_U"].isNullOrBlank()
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
    val activeTaskTitle: String? = null,
    val completionPulseId: Long = 0L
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
 * 任务重复规则（PRD #6）。
 */
enum class TaskRepeatRule(
    val label: String,
    val description: String
) {
    NONE("不重复", "仅单次完成"),
    DAILY("每天", "每天自动重置"),
    WEEKDAYS("工作日", "周一至周五重复"),
    WEEKLY("每周", "每周固定一天"),
    CUSTOM_WEEKDAYS("自定义", "自选星期几重复");

    companion object {
        fun fromName(raw: String?): TaskRepeatRule =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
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
    val completedAt: Long? = null,
    val repeatRule: TaskRepeatRule = TaskRepeatRule.NONE,
    val repeatDaysMask: Int = 0,
    val lastResetEpochDay: Long? = null,
    val isPinned: Boolean = false,
    val sortOrder: Int = 0
) {
    val isRecurring: Boolean
        get() = repeatRule != TaskRepeatRule.NONE
}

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
    NETEASE("网易云"),
    LOCAL("本地音乐");

    companion object {
        fun fromName(raw: String?): MusicSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NETEASE
    }
}

/**
 * 全屏歌词字体族预设。
 */
enum class LyricFontFamily(val displayName: String) {
    DEFAULT("系统默认"),
    SANS_SERIF("无衬线"),
    SERIF("衬线"),
    MONOSPACE("等宽");

    companion object {
        fun fromName(raw: String?): LyricFontFamily =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * 全屏歌词字重预设。
 */
enum class LyricFontWeight(val displayName: String) {
    LIGHT("细体"),
    NORMAL("常规"),
    MEDIUM("中等"),
    BOLD("粗体");

    companion object {
        fun fromName(raw: String?): LyricFontWeight =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

/**
 * 全屏歌词护眼暖色预设（严格禁用纯白与纯黑）。
 */
enum class LyricColorPreset(
    val displayName: String,
    val dayHex: Long,
    val nightHex: Long,
    val swatchHex: Long
) {
    THEME_PRIMARY(
        displayName = "跟随主题",
        dayHex = 0xFFC87D55,
        nightHex = 0xFFE5A967,
        swatchHex = 0xFFC87D55
    ),
    WARM_IVORY(
        displayName = "暖象牙",
        dayHex = 0xFFF2E8DC,
        nightHex = 0xFFF2E8DC,
        swatchHex = 0xFFF2E8DC
    ),
    AMBER_GOLD(
        displayName = "暖琥珀",
        dayHex = 0xFFB87424,
        nightHex = 0xFFE5A967,
        swatchHex = 0xFFE5A967
    ),
    SAGE_GREEN(
        displayName = "鼠尾草",
        dayHex = 0xFF4F6F54,
        nightHex = 0xFF98B99B,
        swatchHex = 0xFF7A9A7E
    ),
    ROSE_CLAY(
        displayName = "柔陶粉",
        dayHex = 0xFF9E5A58,
        nightHex = 0xFFD99A96,
        swatchHex = 0xFFC4807D
    ),
    CARAMEL(
        displayName = "暖焦糖",
        dayHex = 0xFF8C4E2E,
        nightHex = 0xFFD69A72,
        swatchHex = 0xFFB97650
    );

    companion object {
        fun fromName(raw: String?): LyricColorPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: THEME_PRIMARY
    }
}

/**
 * 全屏歌词显示与样式配置（持久化至 DataStore）。
 */
data class LyricStyleConfig(
    val enabled: Boolean = true,
    val showBilingual: Boolean = true,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val fontFamily: LyricFontFamily = LyricFontFamily.DEFAULT,
    val colorPreset: LyricColorPreset = LyricColorPreset.THEME_PRIMARY,
    val fontWeight: LyricFontWeight = LyricFontWeight.MEDIUM,
    val alpha: Float = DEFAULT_ALPHA
) {
    fun sanitized(): LyricStyleConfig = copy(
        fontSizeSp = (if (fontSizeSp.isFinite()) fontSizeSp else DEFAULT_FONT_SIZE_SP)
            .coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        alpha = (if (alpha.isFinite()) alpha else DEFAULT_ALPHA)
            .coerceIn(MIN_ALPHA, MAX_ALPHA)
    )

    companion object {
        const val MIN_FONT_SIZE_SP: Float = 12f
        const val MAX_FONT_SIZE_SP: Float = 28f
        const val DEFAULT_FONT_SIZE_SP: Float = 17f
        const val MIN_ALPHA: Float = 0.35f
        const val MAX_ALPHA: Float = 1.0f
        const val DEFAULT_ALPHA: Float = 0.90f
    }
}

/**
 * 番茄钟进入休息时段时的音频联动策略（PRD #4）。
 */
enum class BreakAudioBehavior(
    val label: String,
    val description: String
) {
    KEEP_PLAYING("保持播放", "休息时维持当前音乐与白噪音音量"),
    DUCK_VOLUME("压低音量", "休息时平滑压低音量，回到专注后自动恢复"),
    PAUSE("自动暂停", "休息时平滑淡出并暂停，回到专注后自动恢复");

    companion object {
        const val MIN_DUCK_VOLUME_RATIO: Float = 0.10f
        const val MAX_DUCK_VOLUME_RATIO: Float = 0.60f
        const val DEFAULT_DUCK_VOLUME_RATIO: Float = 0.25f

        fun fromName(raw: String?): BreakAudioBehavior =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: KEEP_PLAYING

        fun sanitizeDuckVolumeRatio(value: Float): Float =
            if (value.isFinite()) {
                value.coerceIn(MIN_DUCK_VOLUME_RATIO, MAX_DUCK_VOLUME_RATIO)
            } else {
                DEFAULT_DUCK_VOLUME_RATIO
            }
    }
}
