package com.cozydesk.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cozydesk.app.data.local.CookieCipher
import com.cozydesk.app.data.local.KeystoreCookieCipher
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.BackupPreferences
import com.cozydesk.app.domain.model.BreakAudioBehavior
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.FocusGoalPolicy
import com.cozydesk.app.domain.model.LyricColorPreset
import com.cozydesk.app.domain.model.LyricFontFamily
import com.cozydesk.app.domain.model.LyricFontWeight
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.cozyDeskDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cozydesk_user_preferences"
)

/**
 * 基于 DataStore Preferences 的用户偏好持久化仓库。
 * 网易云 Cookie 字段经由 [CookieCipher]（默认 Android Keystore AES/GCM/NoPadding）加密持久化，
 * 并向下兼容 Phase 4 遗留明文 JSON 自动无感迁移。
 */
class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val cookieCipher: CookieCipher = KeystoreCookieCipher()
) {
    constructor(
        context: Context,
        cookieCipher: CookieCipher = KeystoreCookieCipher()
    ) : this(
        dataStore = context.applicationContext.cozyDeskDataStore,
        cookieCipher = cookieCipher
    )

    private val cookieJson: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private object Keys {
        val IS_NIGHT_MODE = booleanPreferencesKey("is_night_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
        val SHORT_BREAK_MINUTES = intPreferencesKey("short_break_minutes")
        val LONG_BREAK_MINUTES = intPreferencesKey("long_break_minutes")
        val ENABLE_SOUND_ALERT = booleanPreferencesKey("enable_sound_alert")
        val ENABLE_VIBRATION = booleanPreferencesKey("enable_vibration")
        val ACTIVE_FOCUS_TASK_ID = longPreferencesKey("active_focus_task_id")

        // Phase 3: 侧边导航栏/音乐抽屉折叠、音量、白噪音混音与 SAF 授权目录
        val IS_NAV_RAIL_COLLAPSED = booleanPreferencesKey("is_nav_rail_collapsed")
        val IS_MUSIC_DRAWER_OPEN = booleanPreferencesKey("is_music_drawer_open")
        val MUSIC_VOLUME = floatPreferencesKey("music_volume")
        val WHITE_NOISE_MASTER_VOLUME = floatPreferencesKey("white_noise_master_volume")
        val ENABLED_WHITE_NOISES = stringSetPreferencesKey("enabled_white_noises")
        val WHITE_NOISE_VOLUMES = stringSetPreferencesKey("white_noise_volumes")
        val AUTHORIZED_MUSIC_FOLDERS = stringSetPreferencesKey("authorized_music_folders")

        // Phase 4: 网易云直连 Cookie、账号信息、音质档位与 VIP 试听跳过偏好
        val NETEASE_COOKIES = stringPreferencesKey("netease_cookies")
        val NETEASE_UID = longPreferencesKey("netease_uid")
        val NETEASE_NICKNAME = stringPreferencesKey("netease_nickname")
        val NETEASE_AVATAR_URL = stringPreferencesKey("netease_avatar_url")
        val NETEASE_QUALITY_LEVEL = stringPreferencesKey("netease_quality_level")
        val SKIP_VIP_PREVIEW = booleanPreferencesKey("skip_vip_preview")

        // Phase 5: 多场景、自定义壁纸与省电静态背景
        val SELECTED_SCENE_ID = stringPreferencesKey("selected_scene_id")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val CUSTOM_WALLPAPER_SCRIM_ALPHA = floatPreferencesKey("custom_wallpaper_scrim_alpha")
        val CUSTOM_WALLPAPER_USE_DARK_THEME = booleanPreferencesKey("custom_wallpaper_use_dark_theme")
        val STATIC_BACKGROUND_POWER_SAVE = booleanPreferencesKey("static_background_power_save")

        // Issue #9: 全屏专注网易云歌词显示与样式持久化
        val LYRIC_ENABLED = booleanPreferencesKey("lyric_enabled")
        val LYRIC_SHOW_BILINGUAL = booleanPreferencesKey("lyric_show_bilingual")
        val LYRIC_FONT_SIZE_SP = floatPreferencesKey("lyric_font_size_sp")
        val LYRIC_FONT_FAMILY = stringPreferencesKey("lyric_font_family")
        val LYRIC_COLOR_PRESET = stringPreferencesKey("lyric_color_preset")
        val LYRIC_FONT_WEIGHT = stringPreferencesKey("lyric_font_weight")
        val LYRIC_ALPHA = floatPreferencesKey("lyric_alpha")

        // 专注音乐台开屏默认音源（默认网易云）
        val DEFAULT_MUSIC_SOURCE = stringPreferencesKey("default_music_source")

        // 白噪音 5 槽位预设（默认置空、不自动保存）、上次选中槽位及一键关闭前的临时快照
        val WHITE_NOISE_PRESETS = stringPreferencesKey("white_noise_presets")
        val ACTIVE_WHITE_NOISE_PRESET_SLOT = intPreferencesKey("active_white_noise_preset_slot")
        val LAST_WHITE_NOISE_TOGGLE_SNAPSHOT = stringPreferencesKey("last_white_noise_toggle_snapshot")

        // PRD #4: 番茄钟音频联动与自动衔接偏好
        val AUTO_START_WHITE_NOISE_ON_FOCUS = booleanPreferencesKey("auto_start_white_noise_on_focus")
        val AUTO_RESUME_MUSIC_ON_FOCUS = booleanPreferencesKey("auto_resume_music_on_focus")
        val BREAK_AUDIO_BEHAVIOR = stringPreferencesKey("break_audio_behavior")
        val BREAK_DUCK_VOLUME_RATIO = floatPreferencesKey("break_duck_volume_ratio")
        val AUTO_START_BREAK_AFTER_FOCUS = booleanPreferencesKey("auto_start_break_after_focus")
        val AUTO_START_NEXT_FOCUS_AFTER_BREAK = booleanPreferencesKey("auto_start_next_focus_after_break")

        // PRD #7: 专注空间倒数日胶囊显隐开关
        val SHOW_FOCUS_COUNTDOWN_PILL = booleanPreferencesKey("show_focus_countdown_pill")

        // PRD #3: 每日/每周专注目标（分钟）
        val DAILY_FOCUS_GOAL_MINUTES = intPreferencesKey("daily_focus_goal_minutes")
        val WEEKLY_FOCUS_GOAL_MINUTES = intPreferencesKey("weekly_focus_goal_minutes")

        // PRD #8: 自动静默本地备份（仅本机持久，严禁写入脱敏备份 JSON）
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_RETENTION_COUNT = intPreferencesKey("auto_backup_retention_count")
        val AUTO_BACKUP_FOLDER_URI = stringPreferencesKey("auto_backup_folder_uri")
        val AUTO_BACKUP_FOLDER_NAME = stringPreferencesKey("auto_backup_folder_name")
        val LAST_AUTO_BACKUP_AT_MILLIS = longPreferencesKey("last_auto_backup_at_millis")
        val LAST_AUTO_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val activeTaskId = prefs[Keys.ACTIVE_FOCUS_TASK_ID]?.takeIf { it > 0L }
            val whiteNoiseVolumes = parseWhiteNoiseVolumes(prefs[Keys.WHITE_NOISE_VOLUMES])
            val neteaseCookies = decodeNeteaseCookies(prefs[Keys.NETEASE_COOKIES])
            val neteaseUid = prefs[Keys.NETEASE_UID]?.takeIf { it > 0L }
            val neteaseNickname = prefs[Keys.NETEASE_NICKNAME]?.takeIf { it.isNotBlank() }
            val neteaseAvatarUrl = prefs[Keys.NETEASE_AVATAR_URL]?.takeIf { it.isNotBlank() }
            val neteaseQuality = NeteaseQualityLevel.fromApiValue(prefs[Keys.NETEASE_QUALITY_LEVEL]).apiValue
            val skipVipPreview = prefs[Keys.SKIP_VIP_PREVIEW] ?: true
            val selectedSceneId = prefs[Keys.SELECTED_SCENE_ID]?.takeIf { it.isNotBlank() }
            val customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH]?.takeIf { it.isNotBlank() }
            val customWallpaperScrimAlpha =
                (prefs[Keys.CUSTOM_WALLPAPER_SCRIM_ALPHA] ?: 0.18f).coerceIn(0f, 0.40f)
            val customWallpaperUseDarkTheme = prefs[Keys.CUSTOM_WALLPAPER_USE_DARK_THEME] ?: true
            val staticBackgroundPowerSave = prefs[Keys.STATIC_BACKGROUND_POWER_SAVE] ?: false
            val lyricStyle = LyricStyleConfig(
                enabled = prefs[Keys.LYRIC_ENABLED] ?: true,
                showBilingual = prefs[Keys.LYRIC_SHOW_BILINGUAL] ?: true,
                fontSizeSp = prefs[Keys.LYRIC_FONT_SIZE_SP] ?: LyricStyleConfig.DEFAULT_FONT_SIZE_SP,
                fontFamily = LyricFontFamily.fromName(prefs[Keys.LYRIC_FONT_FAMILY]),
                colorPreset = LyricColorPreset.fromName(prefs[Keys.LYRIC_COLOR_PRESET]),
                fontWeight = LyricFontWeight.fromName(prefs[Keys.LYRIC_FONT_WEIGHT]),
                alpha = prefs[Keys.LYRIC_ALPHA] ?: LyricStyleConfig.DEFAULT_ALPHA
            ).sanitized()

            val defaultMusicSource = MusicSourceType.fromName(prefs[Keys.DEFAULT_MUSIC_SOURCE])
            val whiteNoisePresets = decodeWhiteNoisePresets(prefs[Keys.WHITE_NOISE_PRESETS])
            val activeWhiteNoisePresetSlot = prefs[Keys.ACTIVE_WHITE_NOISE_PRESET_SLOT]
                ?.takeIf { it in 0 until WhiteNoisePresetSlot.SLOT_COUNT }
            val lastWhiteNoiseToggleSnapshot = decodeWhiteNoiseSnapshot(
                prefs[Keys.LAST_WHITE_NOISE_TOGGLE_SNAPSHOT]
            )
            val breakAudioBehavior = BreakAudioBehavior.fromName(prefs[Keys.BREAK_AUDIO_BEHAVIOR])
            val breakDuckVolumeRatio = BreakAudioBehavior.sanitizeDuckVolumeRatio(
                prefs[Keys.BREAK_DUCK_VOLUME_RATIO] ?: BreakAudioBehavior.DEFAULT_DUCK_VOLUME_RATIO
            )

            UserPreferences(
                isNightMode = prefs[Keys.IS_NIGHT_MODE] ?: false,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                focusMinutes = (prefs[Keys.FOCUS_MINUTES] ?: 25).coerceIn(1, 180),
                shortBreakMinutes = (prefs[Keys.SHORT_BREAK_MINUTES] ?: 5).coerceIn(1, 60),
                longBreakMinutes = (prefs[Keys.LONG_BREAK_MINUTES] ?: 15).coerceIn(1, 90),
                enableSoundAlert = prefs[Keys.ENABLE_SOUND_ALERT] ?: true,
                enableVibration = prefs[Keys.ENABLE_VIBRATION] ?: true,
                activeFocusTaskId = activeTaskId,
                isNavRailCollapsed = prefs[Keys.IS_NAV_RAIL_COLLAPSED] ?: false,
                isMusicDrawerOpen = prefs[Keys.IS_MUSIC_DRAWER_OPEN] ?: true,
                musicVolume = (prefs[Keys.MUSIC_VOLUME] ?: 0.8f).coerceIn(0f, 1f),
                whiteNoiseMasterVolume = (prefs[Keys.WHITE_NOISE_MASTER_VOLUME] ?: 0.7f).coerceIn(0f, 1f),
                enabledWhiteNoises = prefs[Keys.ENABLED_WHITE_NOISES] ?: emptySet(),
                whiteNoiseVolumes = whiteNoiseVolumes,
                authorizedMusicFolders = prefs[Keys.AUTHORIZED_MUSIC_FOLDERS] ?: emptySet(),
                neteaseCookies = neteaseCookies,
                neteaseUid = neteaseUid,
                neteaseNickname = neteaseNickname,
                neteaseAvatarUrl = neteaseAvatarUrl,
                neteaseQualityLevel = neteaseQuality,
                skipVipPreview = skipVipPreview,
                selectedSceneId = selectedSceneId,
                customWallpaperPath = customWallpaperPath,
                customWallpaperScrimAlpha = customWallpaperScrimAlpha,
                customWallpaperUseDarkTheme = customWallpaperUseDarkTheme,
                staticBackgroundPowerSave = staticBackgroundPowerSave,
                lyricStyle = lyricStyle,
                defaultMusicSource = defaultMusicSource,
                whiteNoisePresets = whiteNoisePresets,
                activeWhiteNoisePresetSlot = activeWhiteNoisePresetSlot,
                lastWhiteNoiseToggleSnapshot = lastWhiteNoiseToggleSnapshot,
                autoStartWhiteNoiseOnFocus = prefs[Keys.AUTO_START_WHITE_NOISE_ON_FOCUS] ?: false,
                autoResumeMusicOnFocus = prefs[Keys.AUTO_RESUME_MUSIC_ON_FOCUS] ?: false,
                breakAudioBehavior = breakAudioBehavior,
                breakDuckVolumeRatio = breakDuckVolumeRatio,
                autoStartBreakAfterFocus = prefs[Keys.AUTO_START_BREAK_AFTER_FOCUS] ?: false,
                autoStartNextFocusAfterBreak = prefs[Keys.AUTO_START_NEXT_FOCUS_AFTER_BREAK] ?: false,
                showFocusCountdownPill = prefs[Keys.SHOW_FOCUS_COUNTDOWN_PILL] ?: true,
                dailyFocusGoalMinutes = FocusGoalPolicy.clampDailyGoalMinutes(
                    prefs[Keys.DAILY_FOCUS_GOAL_MINUTES] ?: FocusGoalPolicy.DEFAULT_DAILY_GOAL_MINUTES
                ),
                weeklyFocusGoalMinutes = FocusGoalPolicy.clampWeeklyGoalMinutes(
                    prefs[Keys.WEEKLY_FOCUS_GOAL_MINUTES] ?: FocusGoalPolicy.DEFAULT_WEEKLY_GOAL_MINUTES
                ),
                autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
                autoBackupRetentionCount = AutoBackupPolicy.sanitizeRetentionCount(
                    prefs[Keys.AUTO_BACKUP_RETENTION_COUNT] ?: AutoBackupPolicy.DEFAULT_RETENTION_COUNT
                ),
                autoBackupFolderUri = prefs[Keys.AUTO_BACKUP_FOLDER_URI]?.takeIf { it.isNotBlank() },
                autoBackupFolderName = prefs[Keys.AUTO_BACKUP_FOLDER_NAME]?.takeIf { it.isNotBlank() },
                lastAutoBackupAtMillis = prefs[Keys.LAST_AUTO_BACKUP_AT_MILLIS]?.takeIf { it > 0L },
                lastAutoBackupError = prefs[Keys.LAST_AUTO_BACKUP_ERROR]?.takeIf { it.isNotBlank() }
            )
        }

    suspend fun setNightMode(isNight: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.IS_NIGHT_MODE] = isNight
            val currentSceneId = prefs[Keys.SELECTED_SCENE_ID]
            if (currentSceneId == DeskScene.CUSTOM_WALLPAPER.id) {
                prefs[Keys.CUSTOM_WALLPAPER_USE_DARK_THEME] = isNight
            } else {
                prefs[Keys.SELECTED_SCENE_ID] = if (isNight) {
                    DeskScene.RAINY_LAMP.id
                } else {
                    DeskScene.AFTERNOON_SUN.id
                }
            }
        }
    }

    suspend fun setSelectedScene(scene: DeskScene) {
        dataStore.edit { prefs ->
            prefs[Keys.SELECTED_SCENE_ID] = scene.id
            if (scene != DeskScene.CUSTOM_WALLPAPER) {
                prefs[Keys.IS_NIGHT_MODE] = scene.defaultIsNight
            } else {
                val useDark = prefs[Keys.CUSTOM_WALLPAPER_USE_DARK_THEME] ?: true
                prefs[Keys.IS_NIGHT_MODE] = useDark
            }
        }
    }

    suspend fun setCustomWallpaper(path: String?, selectImmediately: Boolean = true) {
        dataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_WALLPAPER_PATH)
                if (prefs[Keys.SELECTED_SCENE_ID] == DeskScene.CUSTOM_WALLPAPER.id) {
                    val isNight = prefs[Keys.IS_NIGHT_MODE] ?: false
                    prefs[Keys.SELECTED_SCENE_ID] = if (isNight) {
                        DeskScene.RAINY_LAMP.id
                    } else {
                        DeskScene.AFTERNOON_SUN.id
                    }
                }
            } else {
                prefs[Keys.CUSTOM_WALLPAPER_PATH] = path
                if (selectImmediately) {
                    prefs[Keys.SELECTED_SCENE_ID] = DeskScene.CUSTOM_WALLPAPER.id
                    prefs[Keys.IS_NIGHT_MODE] = prefs[Keys.CUSTOM_WALLPAPER_USE_DARK_THEME] ?: true
                }
            }
        }
    }

    suspend fun setCustomWallpaperScrimAlpha(alpha: Float) {
        dataStore.edit { it[Keys.CUSTOM_WALLPAPER_SCRIM_ALPHA] = alpha.coerceIn(0f, 0.40f) }
    }

    suspend fun setCustomWallpaperUseDarkTheme(useDark: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_WALLPAPER_USE_DARK_THEME] = useDark
            if (prefs[Keys.SELECTED_SCENE_ID] == DeskScene.CUSTOM_WALLPAPER.id) {
                prefs[Keys.IS_NIGHT_MODE] = useDark
            }
        }
    }

    suspend fun setStaticBackgroundPowerSave(enabled: Boolean) {
        dataStore.edit { it[Keys.STATIC_BACKGROUND_POWER_SAVE] = enabled }
    }

    suspend fun setKeepScreenOn(keepOn: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = keepOn }
    }

    suspend fun setFocusMinutes(minutes: Int) {
        dataStore.edit { it[Keys.FOCUS_MINUTES] = minutes.coerceIn(1, 180) }
    }

    suspend fun setShortBreakMinutes(minutes: Int) {
        dataStore.edit { it[Keys.SHORT_BREAK_MINUTES] = minutes.coerceIn(1, 60) }
    }

    suspend fun setLongBreakMinutes(minutes: Int) {
        dataStore.edit { it[Keys.LONG_BREAK_MINUTES] = minutes.coerceIn(1, 90) }
    }

    suspend fun setEnableSoundAlert(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLE_SOUND_ALERT] = enabled }
    }

    suspend fun setEnableVibration(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLE_VIBRATION] = enabled }
    }

    suspend fun setActiveFocusTaskId(taskId: Long?) {
        dataStore.edit { prefs ->
            if (taskId == null || taskId <= 0L) {
                prefs.remove(Keys.ACTIVE_FOCUS_TASK_ID)
            } else {
                prefs[Keys.ACTIVE_FOCUS_TASK_ID] = taskId
            }
        }
    }

    suspend fun setNavRailCollapsed(collapsed: Boolean) {
        dataStore.edit { it[Keys.IS_NAV_RAIL_COLLAPSED] = collapsed }
    }

    suspend fun setMusicDrawerOpen(open: Boolean) {
        dataStore.edit { it[Keys.IS_MUSIC_DRAWER_OPEN] = open }
    }

    suspend fun setMusicVolume(volume: Float) {
        dataStore.edit { it[Keys.MUSIC_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setWhiteNoiseMasterVolume(volume: Float) {
        dataStore.edit { it[Keys.WHITE_NOISE_MASTER_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setWhiteNoiseTrackState(id: String, enabled: Boolean, volume: Float) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val clampedVolume = volume.coerceIn(0f, 1f)
        dataStore.edit { prefs ->
            val currentEnabled = (prefs[Keys.ENABLED_WHITE_NOISES] ?: emptySet()).toMutableSet()
            if (enabled) currentEnabled.add(cleanId) else currentEnabled.remove(cleanId)
            prefs[Keys.ENABLED_WHITE_NOISES] = currentEnabled

            val currentVolumes = parseWhiteNoiseVolumes(prefs[Keys.WHITE_NOISE_VOLUMES]).toMutableMap()
            currentVolumes[cleanId] = clampedVolume
            prefs[Keys.WHITE_NOISE_VOLUMES] = encodeWhiteNoiseVolumes(currentVolumes)
        }
    }

    suspend fun turnOffAllWhiteNoises() {
        dataStore.edit { prefs ->
            prefs[Keys.ENABLED_WHITE_NOISES] = emptySet()
        }
    }

    suspend fun applyWhiteNoiseSnapshot(snapshot: WhiteNoiseSnapshot) {
        val clean = snapshot.sanitized()
        dataStore.edit { prefs ->
            if (clean == null) {
                prefs[Keys.ENABLED_WHITE_NOISES] = emptySet()
            } else {
                prefs[Keys.ENABLED_WHITE_NOISES] = clean.enabledIds
                val mergedVolumes = parseWhiteNoiseVolumes(prefs[Keys.WHITE_NOISE_VOLUMES]).toMutableMap()
                mergedVolumes.putAll(clean.volumes)
                prefs[Keys.WHITE_NOISE_VOLUMES] = encodeWhiteNoiseVolumes(mergedVolumes)
                prefs[Keys.WHITE_NOISE_MASTER_VOLUME] = clean.masterVolume.coerceIn(0f, 1f)
            }
        }
    }

    suspend fun setLastWhiteNoiseToggleSnapshot(snapshot: WhiteNoiseSnapshot?) {
        val clean = snapshot?.sanitized()
        dataStore.edit { prefs ->
            if (clean == null) {
                prefs.remove(Keys.LAST_WHITE_NOISE_TOGGLE_SNAPSHOT)
            } else {
                prefs[Keys.LAST_WHITE_NOISE_TOGGLE_SNAPSHOT] = cookieJson.encodeToString(clean)
            }
        }
    }

    suspend fun saveWhiteNoisePreset(slotIndex: Int, snapshot: WhiteNoiseSnapshot) {
        if (slotIndex !in 0 until WhiteNoisePresetSlot.SLOT_COUNT) return
        val clean = snapshot.sanitized() ?: return
        dataStore.edit { prefs ->
            val current = decodeWhiteNoisePresets(prefs[Keys.WHITE_NOISE_PRESETS]).toMutableList()
            current[slotIndex] = WhiteNoisePresetSlot(
                index = slotIndex,
                enabledIds = clean.enabledIds,
                volumes = clean.volumes,
                masterVolume = clean.masterVolume
            )
            prefs[Keys.WHITE_NOISE_PRESETS] = cookieJson.encodeToString(current)
            prefs[Keys.ACTIVE_WHITE_NOISE_PRESET_SLOT] = slotIndex
        }
    }

    suspend fun clearWhiteNoisePreset(slotIndex: Int) {
        if (slotIndex !in 0 until WhiteNoisePresetSlot.SLOT_COUNT) return
        dataStore.edit { prefs ->
            val current = decodeWhiteNoisePresets(prefs[Keys.WHITE_NOISE_PRESETS]).toMutableList()
            current[slotIndex] = WhiteNoisePresetSlot(index = slotIndex)
            prefs[Keys.WHITE_NOISE_PRESETS] = cookieJson.encodeToString(current)
        }
    }

    suspend fun setActiveWhiteNoisePresetSlot(slotIndex: Int?) {
        dataStore.edit { prefs ->
            if (slotIndex == null || slotIndex !in 0 until WhiteNoisePresetSlot.SLOT_COUNT) {
                prefs.remove(Keys.ACTIVE_WHITE_NOISE_PRESET_SLOT)
            } else {
                prefs[Keys.ACTIVE_WHITE_NOISE_PRESET_SLOT] = slotIndex
            }
        }
    }

    suspend fun addAuthorizedMusicFolder(folder: AuthorizedMusicFolder) {
        if (folder.uri.isBlank()) return
        dataStore.edit { prefs ->
            val updated = (prefs[Keys.AUTHORIZED_MUSIC_FOLDERS] ?: emptySet())
                .filterNot { raw ->
                    raw == folder.uri || AuthorizedMusicFolder.decode(raw).uri == folder.uri
                }
                .toMutableSet()
            updated.add(folder.encode())
            prefs[Keys.AUTHORIZED_MUSIC_FOLDERS] = updated
        }
    }

    suspend fun removeAuthorizedMusicFolder(folderUri: String) {
        if (folderUri.isBlank()) return
        dataStore.edit { prefs ->
            val updated = (prefs[Keys.AUTHORIZED_MUSIC_FOLDERS] ?: emptySet())
                .filterNot { raw ->
                    raw == folderUri || AuthorizedMusicFolder.decode(raw).uri == folderUri
                }
                .toSet()
            prefs[Keys.AUTHORIZED_MUSIC_FOLDERS] = updated
        }
    }

    // --- Phase 4: 网易云直连偏好持久化 ---

    suspend fun saveNeteaseCookies(cookies: Map<String, String>) {
        val cleaned = cookies
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
        dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.NETEASE_COOKIES)
            } else {
                prefs[Keys.NETEASE_COOKIES] = encodeNeteaseCookies(cleaned)
            }
        }
    }

    suspend fun mergeNeteaseCookies(newCookies: Map<String, String>) {
        val cleaned = newCookies
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
        if (cleaned.isEmpty()) return
        dataStore.edit { prefs ->
            val merged = decodeNeteaseCookies(prefs[Keys.NETEASE_COOKIES]).toMutableMap()
            merged.putAll(cleaned)
            prefs[Keys.NETEASE_COOKIES] = encodeNeteaseCookies(merged)
        }
    }

    suspend fun saveNeteaseAccount(uid: Long?, nickname: String?, avatarUrl: String?) {
        dataStore.edit { prefs ->
            if (uid == null || uid <= 0L) {
                prefs.remove(Keys.NETEASE_UID)
            } else {
                prefs[Keys.NETEASE_UID] = uid
            }
            if (nickname.isNullOrBlank()) {
                prefs.remove(Keys.NETEASE_NICKNAME)
            } else {
                prefs[Keys.NETEASE_NICKNAME] = nickname
            }
            if (avatarUrl.isNullOrBlank()) {
                prefs.remove(Keys.NETEASE_AVATAR_URL)
            } else {
                prefs[Keys.NETEASE_AVATAR_URL] = avatarUrl
            }
        }
    }

    suspend fun setNeteasePublicUid(uid: Long?) {
        dataStore.edit { prefs ->
            prefs.remove(Keys.NETEASE_COOKIES)
            prefs.remove(Keys.NETEASE_NICKNAME)
            prefs.remove(Keys.NETEASE_AVATAR_URL)
            if (uid == null || uid <= 0L) {
                prefs.remove(Keys.NETEASE_UID)
            } else {
                prefs[Keys.NETEASE_UID] = uid
            }
        }
    }

    suspend fun clearNeteaseAuth() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.NETEASE_COOKIES)
            prefs.remove(Keys.NETEASE_UID)
            prefs.remove(Keys.NETEASE_NICKNAME)
            prefs.remove(Keys.NETEASE_AVATAR_URL)
        }
    }

    suspend fun setNeteaseQualityLevel(level: NeteaseQualityLevel) {
        dataStore.edit { prefs ->
            prefs[Keys.NETEASE_QUALITY_LEVEL] = level.apiValue
        }
    }

    suspend fun setSkipVipPreview(skip: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SKIP_VIP_PREVIEW] = skip
        }
    }

    suspend fun setLyricStyle(config: LyricStyleConfig) {
        val safe = config.sanitized()
        dataStore.edit { prefs ->
            prefs[Keys.LYRIC_ENABLED] = safe.enabled
            prefs[Keys.LYRIC_SHOW_BILINGUAL] = safe.showBilingual
            prefs[Keys.LYRIC_FONT_SIZE_SP] = safe.fontSizeSp
            prefs[Keys.LYRIC_FONT_FAMILY] = safe.fontFamily.name
            prefs[Keys.LYRIC_COLOR_PRESET] = safe.colorPreset.name
            prefs[Keys.LYRIC_FONT_WEIGHT] = safe.fontWeight.name
            prefs[Keys.LYRIC_ALPHA] = safe.alpha
        }
    }

    suspend fun setDefaultMusicSource(source: MusicSourceType) {
        dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_MUSIC_SOURCE] = source.name
        }
    }

    // --- PRD #4: 番茄钟音频联动与自动衔接偏好 ---

    suspend fun setAutoStartWhiteNoiseOnFocus(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_START_WHITE_NOISE_ON_FOCUS] = enabled }
    }

    suspend fun setAutoResumeMusicOnFocus(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_RESUME_MUSIC_ON_FOCUS] = enabled }
    }

    suspend fun setBreakAudioBehavior(behavior: BreakAudioBehavior) {
        dataStore.edit { it[Keys.BREAK_AUDIO_BEHAVIOR] = behavior.name }
    }

    suspend fun setBreakDuckVolumeRatio(ratio: Float) {
        dataStore.edit {
            it[Keys.BREAK_DUCK_VOLUME_RATIO] = BreakAudioBehavior.sanitizeDuckVolumeRatio(ratio)
        }
    }

    suspend fun setAutoStartBreakAfterFocus(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_START_BREAK_AFTER_FOCUS] = enabled }
    }

    suspend fun setAutoStartNextFocusAfterBreak(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_START_NEXT_FOCUS_AFTER_BREAK] = enabled }
    }

    suspend fun setShowFocusCountdownPill(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_FOCUS_COUNTDOWN_PILL] = show }
    }

    // --- PRD #3: 每日/每周专注目标 ---

    suspend fun setDailyFocusGoalMinutes(minutes: Int) {
        dataStore.edit {
            it[Keys.DAILY_FOCUS_GOAL_MINUTES] = FocusGoalPolicy.clampDailyGoalMinutes(minutes)
        }
    }

    suspend fun setWeeklyFocusGoalMinutes(minutes: Int) {
        dataStore.edit {
            it[Keys.WEEKLY_FOCUS_GOAL_MINUTES] = FocusGoalPolicy.clampWeeklyGoalMinutes(minutes)
        }
    }

    // --- PRD #8: 自动静默本地备份本机配置（绝不进入脱敏备份 JSON） ---

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_ENABLED] = enabled
            if (!enabled) {
                prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
            }
        }
    }

    suspend fun setAutoBackupRetentionCount(count: Int) {
        val safe = AutoBackupPolicy.sanitizeRetentionCount(count)
        dataStore.edit { it[Keys.AUTO_BACKUP_RETENTION_COUNT] = safe }
    }

    suspend fun setAutoBackupFolder(uri: String?, name: String?) {
        dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.AUTO_BACKUP_FOLDER_URI)
                prefs.remove(Keys.AUTO_BACKUP_FOLDER_NAME)
            } else {
                prefs[Keys.AUTO_BACKUP_FOLDER_URI] = uri.trim()
                val cleanName = name?.trim()?.takeIf { it.isNotEmpty() }
                if (cleanName != null) {
                    prefs[Keys.AUTO_BACKUP_FOLDER_NAME] = cleanName
                } else {
                    prefs.remove(Keys.AUTO_BACKUP_FOLDER_NAME)
                }
                prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
            }
        }
    }

    suspend fun recordAutoBackupSuccess(timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_BACKUP_AT_MILLIS] = timestampMillis
            prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
        }
    }

    suspend fun recordAutoBackupFailure(errorMessage: String) {
        val clean = errorMessage.trim()
        dataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
            } else {
                prefs[Keys.LAST_AUTO_BACKUP_ERROR] = clean
            }
        }
    }

    suspend fun clearAutoBackupError() {
        dataStore.edit { it.remove(Keys.LAST_AUTO_BACKUP_ERROR) }
    }

    /**
     * 抓取当前全部非敏感可备份偏好快照（严格排除 Cookie、账号、壁纸与 SAF 授权目录）。
     */
    suspend fun snapshotBackupPreferences(): BackupPreferences =
        BackupCodec.toBackupPreferences(preferencesFlow.first())

    /**
     * 仅恢复非敏感偏好设置（统一委托 [BackupCodec.sanitizeBackupPreferences] 清洗与钳位）；
     * 绝不读写或覆盖网易云 Cookie/账号、自定义壁纸路径/暗角/深色选项、当前专注任务 ID 及 SAF 授权目录。
     */
    suspend fun applyBackupPreferences(backup: BackupPreferences) {
        val safe = BackupCodec.sanitizeBackupPreferences(backup)

        dataStore.edit { prefs ->
            prefs[Keys.IS_NIGHT_MODE] = safe.isNightMode
            prefs[Keys.SELECTED_SCENE_ID] = safe.selectedSceneId ?: DeskScene.AFTERNOON_SUN.id
            prefs[Keys.KEEP_SCREEN_ON] = safe.keepScreenOn
            prefs[Keys.STATIC_BACKGROUND_POWER_SAVE] = safe.staticBackgroundPowerSave
            prefs[Keys.FOCUS_MINUTES] = safe.focusMinutes
            prefs[Keys.SHORT_BREAK_MINUTES] = safe.shortBreakMinutes
            prefs[Keys.LONG_BREAK_MINUTES] = safe.longBreakMinutes
            prefs[Keys.ENABLE_SOUND_ALERT] = safe.enableSoundAlert
            prefs[Keys.ENABLE_VIBRATION] = safe.enableVibration
            prefs[Keys.IS_NAV_RAIL_COLLAPSED] = safe.isNavRailCollapsed
            prefs[Keys.IS_MUSIC_DRAWER_OPEN] = safe.isMusicDrawerOpen
            prefs[Keys.MUSIC_VOLUME] = safe.musicVolume
            prefs[Keys.WHITE_NOISE_MASTER_VOLUME] = safe.whiteNoiseMasterVolume
            prefs[Keys.ENABLED_WHITE_NOISES] = safe.enabledWhiteNoises
            prefs[Keys.WHITE_NOISE_VOLUMES] = encodeWhiteNoiseVolumes(safe.whiteNoiseVolumes)

            prefs[Keys.NETEASE_QUALITY_LEVEL] = safe.neteaseQualityLevel
            prefs[Keys.SKIP_VIP_PREVIEW] = safe.skipVipPreview
            prefs[Keys.DEFAULT_MUSIC_SOURCE] = safe.defaultMusicSource
            prefs[Keys.LYRIC_ENABLED] = safe.lyricEnabled
            prefs[Keys.LYRIC_SHOW_BILINGUAL] = safe.lyricShowBilingual
            prefs[Keys.LYRIC_FONT_SIZE_SP] = safe.lyricFontSizeSp
            prefs[Keys.LYRIC_FONT_FAMILY] = safe.lyricFontFamily
            prefs[Keys.LYRIC_COLOR_PRESET] = safe.lyricColorPreset
            prefs[Keys.LYRIC_FONT_WEIGHT] = safe.lyricFontWeight
            prefs[Keys.LYRIC_ALPHA] = safe.lyricAlpha
            prefs[Keys.WHITE_NOISE_PRESETS] = cookieJson.encodeToString(safe.whiteNoisePresets)
            val activeSlot = safe.activeWhiteNoisePresetSlot
            if (activeSlot == null) {
                prefs.remove(Keys.ACTIVE_WHITE_NOISE_PRESET_SLOT)
            } else {
                prefs[Keys.ACTIVE_WHITE_NOISE_PRESET_SLOT] = activeSlot
            }
            val toggleSnapshot = safe.lastWhiteNoiseToggleSnapshot
            if (toggleSnapshot == null) {
                prefs.remove(Keys.LAST_WHITE_NOISE_TOGGLE_SNAPSHOT)
            } else {
                prefs[Keys.LAST_WHITE_NOISE_TOGGLE_SNAPSHOT] = cookieJson.encodeToString(toggleSnapshot)
            }
            prefs[Keys.AUTO_START_WHITE_NOISE_ON_FOCUS] = safe.autoStartWhiteNoiseOnFocus
            prefs[Keys.AUTO_RESUME_MUSIC_ON_FOCUS] = safe.autoResumeMusicOnFocus
            prefs[Keys.BREAK_AUDIO_BEHAVIOR] = safe.breakAudioBehavior
            prefs[Keys.BREAK_DUCK_VOLUME_RATIO] = safe.breakDuckVolumeRatio
            prefs[Keys.AUTO_START_BREAK_AFTER_FOCUS] = safe.autoStartBreakAfterFocus
            prefs[Keys.AUTO_START_NEXT_FOCUS_AFTER_BREAK] = safe.autoStartNextFocusAfterBreak
            prefs[Keys.SHOW_FOCUS_COUNTDOWN_PILL] = safe.showFocusCountdownPill
            prefs[Keys.DAILY_FOCUS_GOAL_MINUTES] = safe.dailyFocusGoalMinutes
            prefs[Keys.WEEKLY_FOCUS_GOAL_MINUTES] = safe.weeklyFocusGoalMinutes
        }
    }

    /**
     * 检查并自动将 Phase 4 遗留的明文 JSON Cookie 迁移为 Keystore AES-GCM 密文存储，
     * 用户无需重新扫码登录。
     * @return true 表示本次执行了明文 -> 密文迁移。
     */
    suspend fun migrateLegacyPlaintextCookiesIfNeeded(): Boolean {
        val raw = dataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()[Keys.NETEASE_COOKIES]
            ?.takeIf { it.isNotBlank() }
            ?: return false

        if (cookieCipher.isEncrypted(raw)) return false

        val legacyCookies = parseCookieJson(raw)
        if (legacyCookies.isEmpty()) return false

        val encrypted = encodeNeteaseCookies(legacyCookies)
        if (!cookieCipher.isEncrypted(encrypted)) return false

        dataStore.edit { prefs ->
            val current = prefs[Keys.NETEASE_COOKIES]
            if (current == raw) {
                prefs[Keys.NETEASE_COOKIES] = encrypted
            }
        }
        return true
    }

    private fun decodeNeteaseCookies(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val jsonPayload = if (cookieCipher.isEncrypted(raw)) {
            cookieCipher.decrypt(raw) ?: return emptyMap()
        } else {
            // 向下兼容 Phase 4 遗留明文 JSON
            raw
        }
        return parseCookieJson(jsonPayload)
    }

    private fun parseCookieJson(rawJson: String): Map<String, String> {
        return runCatching {
            cookieJson.decodeFromString<Map<String, String>>(rawJson)
        }.getOrDefault(emptyMap())
    }

    private fun encodeNeteaseCookies(cookies: Map<String, String>): String {
        val plaintext = cookieJson.encodeToString(cookies)
        return cookieCipher.encrypt(plaintext) ?: plaintext
    }

    private fun parseWhiteNoiseVolumes(entries: Set<String>?): Map<String, Float> {
        if (entries.isNullOrEmpty()) return emptyMap()
        return buildMap {
            for (entry in entries) {
                val sepIndex = entry.indexOf('=')
                if (sepIndex <= 0 || sepIndex == entry.lastIndex) continue
                val id = entry.substring(0, sepIndex).trim()
                val volume = entry.substring(sepIndex + 1).toFloatOrNull()?.coerceIn(0f, 1f)
                    ?: continue
                if (id.isNotEmpty()) {
                    put(id, volume)
                }
            }
        }
    }

    private fun encodeWhiteNoiseVolumes(volumes: Map<String, Float>): Set<String> {
        return volumes.entries.map { (id, volume) ->
            "$id=${volume.coerceIn(0f, 1f)}"
        }.toSet()
    }

    private fun decodeWhiteNoisePresets(rawJson: String?): List<WhiteNoisePresetSlot> {
        if (rawJson.isNullOrBlank()) return WhiteNoisePresetSlot.emptySlots()
        val parsed = runCatching {
            cookieJson.decodeFromString<List<WhiteNoisePresetSlot>>(rawJson)
        }.getOrDefault(emptyList())
        return WhiteNoisePresetSlot.sanitizeList(parsed)
    }

    private fun decodeWhiteNoiseSnapshot(rawJson: String?): WhiteNoiseSnapshot? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            cookieJson.decodeFromString<WhiteNoiseSnapshot>(rawJson)
        }.getOrNull()?.sanitized()
    }
}
