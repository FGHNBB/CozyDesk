package com.cozydesk.app.ui.workspace

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cozydesk.app.data.local.CookieCipher
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.domain.model.WhiteNoiseTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteNoisePresetsAndToggleTest {

    private class InMemoryPreferencesDataStore(
        initial: Preferences = emptyPreferences()
    ) : DataStore<Preferences> {
        private val flow = MutableStateFlow(initial)
        override val data: Flow<Preferences> = flow
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(flow.value)
            flow.value = updated
            return updated
        }
    }

    private object NoOpCipher : CookieCipher {
        override fun encrypt(plaintext: String): String = plaintext
        override fun decrypt(ciphertext: String): String = ciphertext
    }

    @Test
    fun defaultsHaveFiveEmptySlotsAndNoActiveSelection() = runBlocking {
        val repo = UserPreferencesRepository(InMemoryPreferencesDataStore(), NoOpCipher)
        val prefs = repo.preferencesFlow.first()

        assertEquals(5, prefs.whiteNoisePresets.size)
        assertTrue(prefs.whiteNoisePresets.all { it.isEmpty && it.summary == "空槽位" })
        assertNull(prefs.activeWhiteNoisePresetSlot)
        assertNull(prefs.lastWhiteNoiseToggleSnapshot)
    }

    @Test
    fun saveSelectClearPresets_neverAutoSavesLiveChanges() = runBlocking {
        val repo = UserPreferencesRepository(InMemoryPreferencesDataStore(), NoOpCipher)
        val savedSnapshot = WhiteNoiseSnapshot(
            enabledIds = setOf(WhiteNoiseId.RAIN.id, WhiteNoiseId.FIREPLACE.id),
            volumes = mapOf(WhiteNoiseId.RAIN.id to 0.42f, WhiteNoiseId.FIREPLACE.id to 0.68f),
            masterVolume = 0.85f
        )

        // 手动保存到槽位 2（index = 1）并选中
        repo.saveWhiteNoisePreset(slotIndex = 1, snapshot = savedSnapshot)
        var prefs = repo.preferencesFlow.first()
        assertEquals(1, prefs.activeWhiteNoisePresetSlot)
        assertEquals("窗外细雨 · 壁炉柴火", prefs.whiteNoisePresets[1].summary)
        assertEquals(0.42f, prefs.whiteNoisePresets[1].volumes[WhiteNoiseId.RAIN.id] ?: 0f, 0.001f)
        assertEquals(0.85f, prefs.whiteNoisePresets[1].masterVolume, 0.001f)

        // 实时修改单路音量/开关，绝不自动覆盖槽位 2
        repo.setWhiteNoiseTrackState(WhiteNoiseId.RAIN.id, enabled = true, volume = 0.15f)
        repo.setWhiteNoiseTrackState(WhiteNoiseId.CAFE.id, enabled = true, volume = 0.90f)
        repo.setWhiteNoiseMasterVolume(0.30f)

        prefs = repo.preferencesFlow.first()
        assertEquals(setOf(WhiteNoiseId.RAIN.id, WhiteNoiseId.FIREPLACE.id), prefs.whiteNoisePresets[1].enabledIds)
        assertEquals(0.42f, prefs.whiteNoisePresets[1].volumes[WhiteNoiseId.RAIN.id] ?: 0f, 0.001f)
        assertEquals(0.85f, prefs.whiteNoisePresets[1].masterVolume, 0.001f)

        // 清空槽位 2
        repo.clearWhiteNoisePreset(slotIndex = 1)
        prefs = repo.preferencesFlow.first()
        assertTrue(prefs.whiteNoisePresets[1].isEmpty)
        assertEquals("空槽位", prefs.whiteNoisePresets[1].summary)
        assertEquals(1, prefs.activeWhiteNoisePresetSlot)
    }

    @Test
    fun toggleSnapshot_persistsAcrossOffAndRestore() = runBlocking {
        val repo = UserPreferencesRepository(InMemoryPreferencesDataStore(), NoOpCipher)
        val liveState = WhiteNoiseState(
            tracks = WhiteNoiseId.entries.map { id ->
                WhiteNoiseTrack(
                    id = id,
                    isEnabled = id == WhiteNoiseId.WIND || id == WhiteNoiseId.CAFE,
                    volume = if (id == WhiteNoiseId.WIND) 0.55f else 0.77f
                )
            },
            masterVolume = 0.64f
        )

        val snapshot = liveState.toSnapshot()
        repo.setLastWhiteNoiseToggleSnapshot(snapshot)
        repo.turnOffAllWhiteNoises()

        val afterOff = repo.preferencesFlow.first()
        assertTrue(afterOff.enabledWhiteNoises.isEmpty())
        assertNotNull(afterOff.lastWhiteNoiseToggleSnapshot)
        assertEquals(
            setOf(WhiteNoiseId.WIND.id, WhiteNoiseId.CAFE.id),
            afterOff.lastWhiteNoiseToggleSnapshot?.enabledIds
        )
        assertEquals(0.64f, afterOff.lastWhiteNoiseToggleSnapshot?.masterVolume ?: 0f, 0.001f)

        repo.applyWhiteNoiseSnapshot(afterOff.lastWhiteNoiseToggleSnapshot!!)
        val afterRestore = repo.preferencesFlow.first()
        assertEquals(setOf(WhiteNoiseId.WIND.id, WhiteNoiseId.CAFE.id), afterRestore.enabledWhiteNoises)
        assertEquals(0.55f, afterRestore.whiteNoiseVolumes[WhiteNoiseId.WIND.id] ?: 0f, 0.001f)
        assertEquals(0.64f, afterRestore.whiteNoiseMasterVolume, 0.001f)
    }

    @Test
    fun sanitizeList_handlesCorruptJsonInvalidIdsAndClampsVolumes() = runBlocking {
        val corruptStore = InMemoryPreferencesDataStore(
            mutablePreferencesOf(
                stringPreferencesKey("white_noise_presets") to "{not valid json",
                stringPreferencesKey("last_white_noise_toggle_snapshot") to "broken"
            )
        )
        val repo = UserPreferencesRepository(corruptStore, NoOpCipher)
        val prefs = repo.preferencesFlow.first()
        assertEquals(5, prefs.whiteNoisePresets.size)
        assertTrue(prefs.whiteNoisePresets.all { it.isEmpty })
        assertNull(prefs.lastWhiteNoiseToggleSnapshot)

        val sanitized = WhiteNoisePresetSlot.sanitizeList(
            listOf(
                WhiteNoisePresetSlot(
                    index = 0,
                    enabledIds = setOf("rain", "invalid_id", "wind", "cafe"),
                    volumes = mapOf("rain" to 1.8f, "wind" to Float.NaN, "invalid_id" to 0.5f),
                    masterVolume = -0.3f
                ),
                WhiteNoisePresetSlot(index = 99, enabledIds = setOf("rain"))
            )
        )
        assertEquals(5, sanitized.size)
        assertEquals(setOf("rain", "wind", "cafe"), sanitized[0].enabledIds)
        assertEquals(1.0f, sanitized[0].volumes["rain"] ?: -1f, 0.001f)
        assertFalse(sanitized[0].volumes.containsKey("wind"))
        assertFalse(sanitized[0].volumes.containsKey("invalid_id"))
        assertEquals(0.0f, sanitized[0].masterVolume, 0.001f)
        assertEquals("窗外细雨 等 3 路", sanitized[0].summary)
        assertTrue(sanitized[1].isEmpty)
    }
}
