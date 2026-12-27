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
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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
 */
class UserPreferencesRepository(
    context: Context
) {
    private val dataStore: DataStore<Preferences> = context.applicationContext.cozyDeskDataStore

    private val cookieJson: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private object Keys {
        val IS_NIGHT_MODE = booleanPreferencesKey("is_night_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val VISIBLE_CARDS = stringSetPreferencesKey("visible_cards")
        val COLLAPSED_CARDS = stringSetPreferencesKey("collapsed_cards")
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
            val defaultVisible = DeskCardType.entries.map { it.name }.toSet()
            val visibleCards = (prefs[Keys.VISIBLE_CARDS] ?: defaultVisible)
                .mapNotNull { name -> DeskCardType.entries.firstOrNull { it.name == name } }
                .toSet()

            val collapsedCards = (prefs[Keys.COLLAPSED_CARDS] ?: emptySet())
                .mapNotNull { name -> DeskCardType.entries.firstOrNull { it.name == name } }
                .toSet()

            val activeTaskId = prefs[Keys.ACTIVE_FOCUS_TASK_ID]?.takeIf { it > 0L }
            val whiteNoiseVolumes = parseWhiteNoiseVolumes(prefs[Keys.WHITE_NOISE_VOLUMES])
            val neteaseCookies = decodeNeteaseCookies(prefs[Keys.NETEASE_COOKIES])
            val neteaseUid = prefs[Keys.NETEASE_UID]?.takeIf { it > 0L }
            val neteaseNickname = prefs[Keys.NETEASE_NICKNAME]?.takeIf { it.isNotBlank() }
            val neteaseAvatarUrl = prefs[Keys.NETEASE_AVATAR_URL]?.takeIf { it.isNotBlank() }
            val neteaseQuality = NeteaseQualityLevel.fromApiValue(prefs[Keys.NETEASE_QUALITY_LEVEL]).apiValue
            val skipVipPreview = prefs[Keys.SKIP_VIP_PREVIEW] ?: true

            UserPreferences(
                isNightMode = prefs[Keys.IS_NIGHT_MODE] ?: false,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                visibleCards = visibleCards,
                collapsedCards = collapsedCards,
                focusMinutes = (prefs[Keys.FOCUS_MINUTES] ?: 25).coerceIn(1, 120),
                shortBreakMinutes = (prefs[Keys.SHORT_BREAK_MINUTES] ?: 5).coerceIn(1, 45),
                longBreakMinutes = (prefs[Keys.LONG_BREAK_MINUTES] ?: 15).coerceIn(5, 60),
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
                skipVipPreview = skipVipPreview
            )
        }

    suspend fun setNightMode(isNight: Boolean) {
        dataStore.edit { it[Keys.IS_NIGHT_MODE] = isNight }
    }

    suspend fun setKeepScreenOn(keepOn: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = keepOn }
    }

    suspend fun setCardVisible(cardType: DeskCardType, visible: Boolean) {
        dataStore.edit { prefs ->
            val current = (prefs[Keys.VISIBLE_CARDS]
                ?: DeskCardType.entries.map { it.name }.toSet()).toMutableSet()
            if (visible) current.add(cardType.name) else current.remove(cardType.name)
            prefs[Keys.VISIBLE_CARDS] = current
        }
    }

    suspend fun setCardExpanded(cardType: DeskCardType, expanded: Boolean) {
        dataStore.edit { prefs ->
            val current = (prefs[Keys.COLLAPSED_CARDS] ?: emptySet()).toMutableSet()
            if (expanded) current.remove(cardType.name) else current.add(cardType.name)
            prefs[Keys.COLLAPSED_CARDS] = current
        }
    }

    suspend fun restoreAllCards() {
        dataStore.edit { prefs ->
            prefs[Keys.VISIBLE_CARDS] = DeskCardType.entries.map { it.name }.toSet()
            prefs[Keys.COLLAPSED_CARDS] = emptySet()
        }
    }

    suspend fun setFocusMinutes(minutes: Int) {
        dataStore.edit { it[Keys.FOCUS_MINUTES] = minutes.coerceIn(1, 120) }
    }

    suspend fun setShortBreakMinutes(minutes: Int) {
        dataStore.edit { it[Keys.SHORT_BREAK_MINUTES] = minutes.coerceIn(1, 45) }
    }

    suspend fun setLongBreakMinutes(minutes: Int) {
        dataStore.edit { it[Keys.LONG_BREAK_MINUTES] = minutes.coerceIn(5, 60) }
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

    private fun decodeNeteaseCookies(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            cookieJson.decodeFromString<Map<String, String>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun encodeNeteaseCookies(cookies: Map<String, String>): String =
        cookieJson.encodeToString(cookies)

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
}
