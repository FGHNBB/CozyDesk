package com.cozydesk.app.domain.model

import kotlinx.serialization.Serializable

/**
 * 每日签到情绪/状态 5 档枚举。
 */
@Serializable
enum class CheckInMood(
    val label: String,
    val emoji: String,
    val shortHint: String
) {
    FOCUSED(
        label = "状态极佳",
        emoji = "✨",
        shortHint = "心流在线，高效推进"
    ),
    CALM(
        label = "稳步推进",
        emoji = "🌿",
        shortHint = "节奏从容，扎实完成"
    ),
    STEADY(
        label = "平静专注",
        emoji = "☕",
        shortHint = "心态平和，保持专注"
    ),
    TIRED(
        label = "有点疲惫",
        emoji = "🌙",
        shortHint = "适度放慢，注意休息"
    ),
    STRESSED(
        label = "压力偏大",
        emoji = "🔥",
        shortHint = "拆小目标，先做一步"
    );

    companion object {
        fun fromNameOrDefault(
            raw: String?,
            default: CheckInMood = STEADY
        ): CheckInMood {
            if (raw.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: default
        }
    }
}

/**
 * 每日签到打卡记录领域模型（按本地自然日 `LocalDate.toEpochDay()` 唯一标识）。
 */
@Serializable
data class DailyCheckIn(
    val dateEpochDay: Long,
    val mood: CheckInMood,
    val note: String = "",
    val updatedAt: Long = 0L
)

/**
 * 连续打卡与累计打卡统计摘要。
 */
@Serializable
data class CheckInStats(
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalDays: Int = 0,
    val isCheckedInToday: Boolean = false
)

/**
 * 热力图单日单元格聚合数据（融合当日专注统计与签到状态）。
 *
 * @property level 活跃度分档，范围固定为 `0..4`。
 */
@Serializable
data class HeatmapCell(
    val dateEpochDay: Long,
    val focusMinutes: Int = 0,
    val focusRounds: Int = 0,
    val checkedIn: Boolean = false,
    val mood: CheckInMood? = null,
    val note: String = "",
    val level: Int = 0
) {
    val clampedLevel: Int
        get() = level.coerceIn(0, 4)

    val hasActivity: Boolean
        get() = focusMinutes > 0 || focusRounds > 0 || checkedIn
}

/**
 * 近期签到心得列表项（关联当日专注分钟数与完成轮数）。
 */
@Serializable
data class RecentCheckInRecord(
    val checkIn: DailyCheckIn,
    val focusMinutes: Int = 0,
    val focusRounds: Int = 0
)

/**
 * 备份中的学习任务条目（对应 Room `tasks` 表）。
 */
@Serializable
data class BackupTask(
    val id: Long = 0L,
    val title: String,
    val subjectTag: String? = null,
    val estimatedPomodoros: Int = 1,
    val completedPomodoros: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = 0L,
    val completedAt: Long? = null,
    // PRD #6: 重复待办与排序字段（均带安全默认值，100% 兼容旧版 v1 备份 JSON）
    val repeatRule: String = TaskRepeatRule.NONE.name,
    val repeatDaysMask: Int = 0,
    val lastResetEpochDay: Long? = null,
    val isPinned: Boolean = false,
    val sortOrder: Int = 0
)

/**
 * 备份中的专注历史会话条目（对应 Room `focus_sessions` 表）。
 */
@Serializable
data class BackupFocusSession(
    val taskId: Long? = null,
    val mode: String,
    val durationSeconds: Int,
    val completedAt: Long
)

/**
 * 备份中的非敏感偏好配置。
 *
 * 安全底线：严禁包含任何网易云 Cookie（含 `MUSIC_U`）、网易云账号/UID/昵称/头像、
 * Keystore 密钥、自定义壁纸本地路径或 SAF 授权目录 URI 凭证。
 * `selectedSceneId` 仅允许导出内置场景 ID（如 `afternoon_sun`、`rainy_lamp`、`snow_cabin`、`midnight_library`）。
 */
@Serializable
data class BackupPreferences(
    val isNightMode: Boolean = false,
    val selectedSceneId: String? = null,
    val keepScreenOn: Boolean = true,
    val staticBackgroundPowerSave: Boolean = false,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val enableSoundAlert: Boolean = true,
    val enableVibration: Boolean = true,
    val isNavRailCollapsed: Boolean = false,
    val isMusicDrawerOpen: Boolean = true,
    val musicVolume: Float = 0.8f,
    val whiteNoiseMasterVolume: Float = 0.7f,
    val enabledWhiteNoises: Set<String> = emptySet(),
    val whiteNoiseVolumes: Map<String, Float> = emptyMap(),
    // 非敏感扩展偏好（均带默认值，100% 兼容旧版 v1 备份 JSON）
    val neteaseQualityLevel: String = NeteaseQualityLevel.HIGHER.apiValue,
    val skipVipPreview: Boolean = true,
    val defaultMusicSource: String = MusicSourceType.NETEASE.name,
    val lyricEnabled: Boolean = true,
    val lyricShowBilingual: Boolean = true,
    val lyricFontSizeSp: Float = LyricStyleConfig.DEFAULT_FONT_SIZE_SP,
    val lyricFontFamily: String = LyricFontFamily.DEFAULT.name,
    val lyricColorPreset: String = LyricColorPreset.THEME_PRIMARY.name,
    val lyricFontWeight: String = LyricFontWeight.MEDIUM.name,
    val lyricAlpha: Float = LyricStyleConfig.DEFAULT_ALPHA,
    val whiteNoisePresets: List<WhiteNoisePresetSlot> = WhiteNoisePresetSlot.emptySlots(),
    val activeWhiteNoisePresetSlot: Int? = null,
    val lastWhiteNoiseToggleSnapshot: WhiteNoiseSnapshot? = null,
    // PRD #4: 番茄钟音频联动（带默认值，100% 兼容旧版 v1 备份 JSON）
    val autoStartWhiteNoiseOnFocus: Boolean = false,
    val autoResumeMusicOnFocus: Boolean = false,
    val breakAudioBehavior: String = BreakAudioBehavior.KEEP_PLAYING.name,
    val breakDuckVolumeRatio: Float = BreakAudioBehavior.DEFAULT_DUCK_VOLUME_RATIO,
    val autoStartBreakAfterFocus: Boolean = false,
    val autoStartNextFocusAfterBreak: Boolean = false,
    // PRD #7: 专注空间倒数日胶囊显隐开关（带默认值，100% 兼容旧版 v1 备份 JSON）
    val showFocusCountdownPill: Boolean = true,
    // PRD #3: 每日与每周专注目标（带默认值，100% 兼容旧版 v1 备份 JSON）
    val dailyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES,
    val weeklyFocusGoalMinutes: Int = FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES
)

/**
 * CozyDesk 脱敏 JSON 备份根载荷。
 * 包含任务、专注记录、每日签到、文本灵感便签与倒数日事件；严格排除草稿纸本地笔画文件。
 */
@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val appVersionName: String = "",
    val tasks: List<BackupTask> = emptyList(),
    val focusSessions: List<BackupFocusSession> = emptyList(),
    val dailyCheckIns: List<DailyCheckIn> = emptyList(),
    val quickNotes: List<BackupQuickNote> = emptyList(),
    val countdownEvents: List<BackupCountdownEvent> = emptyList(),
    val preferences: BackupPreferences = BackupPreferences()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

/**
 * 备份导入恢复策略。
 */
@Serializable
enum class BackupRestoreMode(
    val label: String,
    val description: String
) {
    MERGE_DEDUPLICATE(
        label = "合并去重",
        description = "保留现有数据，仅合并不重复的任务、专注与打卡记录"
    ),
    REPLACE_ALL(
        label = "覆盖恢复",
        description = "清空现有本地任务、专注与打卡记录后按备份完整恢复"
    )
}

/**
 * 备份导入执行结果统计。
 */
@Serializable
data class BackupRestoreResult(
    val mode: BackupRestoreMode,
    val importedTaskCount: Int = 0,
    val importedSessionCount: Int = 0,
    val importedCheckInCount: Int = 0,
    val importedQuickNoteCount: Int = 0,
    val importedCountdownCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val restoredPreferences: Boolean = false,
    val summaryMessage: String = ""
) {
    val totalImportedCount: Int
        get() = importedTaskCount + importedSessionCount + importedCheckInCount +
            importedQuickNoteCount + importedCountdownCount
}

/**
 * 脱敏环境诊断报告与预填 GitHub Issue 反馈链接。
 */
@Serializable
data class DiagnosticsReport(
    val markdown: String,
    val githubIssueUrl: String
)
