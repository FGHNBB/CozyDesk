package com.cozydesk.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cozydesk.app.domain.model.DeskCardType
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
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
                activeFocusTaskId = activeTaskId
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
}
