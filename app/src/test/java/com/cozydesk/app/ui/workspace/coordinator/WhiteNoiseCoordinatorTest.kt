package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.domain.model.WhiteNoiseTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class WhiteNoiseCoordinatorTest {

    private class FakeWhiteNoiseMixerPort(
        initialState: WhiteNoiseState = WhiteNoiseState()
    ) : WhiteNoiseMixerPort {
        override val state: MutableStateFlow<WhiteNoiseState> = MutableStateFlow(initialState)
        val restoreCalls = CopyOnWriteArrayList<Triple<Set<String>, Map<String, Float>, Float>>()
        var turnOffAllCount = 0

        override fun restoreState(
            enabledIds: Set<String>,
            volumes: Map<String, Float>,
            masterVolume: Float
        ) {
            restoreCalls += Triple(enabledIds, volumes, masterVolume)
            val tracks = WhiteNoiseId.entries.map { id ->
                WhiteNoiseTrack(
                    id = id,
                    isEnabled = id.id in enabledIds,
                    volume = (volumes[id.id] ?: 0.5f).coerceIn(0f, 1f)
                )
            }
            state.value = WhiteNoiseState(tracks = tracks, masterVolume = masterVolume.coerceIn(0f, 1f))
        }

        override fun toggleTrack(id: WhiteNoiseId) {
            val current = state.value
            val updated = current.tracks.map { track ->
                if (track.id == id) track.copy(isEnabled = !track.isEnabled) else track
            }
            state.value = current.copy(tracks = updated)
        }

        override fun setTrackVolume(id: WhiteNoiseId, volume: Float) {
            val clamped = volume.coerceIn(0f, 1f)
            val current = state.value
            val updated = current.tracks.map { track ->
                if (track.id == id) track.copy(volume = clamped) else track
            }
            state.value = current.copy(tracks = updated)
        }

        override fun setMasterVolume(volume: Float) {
            state.value = state.value.copy(masterVolume = volume.coerceIn(0f, 1f))
        }

        override fun turnOffAll() {
            turnOffAllCount++
            val current = state.value
            state.value = current.copy(tracks = current.tracks.map { it.copy(isEnabled = false) })
        }
    }

    private class FakeWhiteNoisePreferencesPort(
        initial: UserPreferences = UserPreferences()
    ) : WhiteNoisePreferencesPort {
        val prefs = MutableStateFlow(initial)
        override val preferencesFlow: Flow<UserPreferences> = prefs

        val appliedSnapshots = CopyOnWriteArrayList<WhiteNoiseSnapshot>()
        val trackWrites = CopyOnWriteArrayList<Triple<String, Boolean, Float>>()
        val masterWrites = CopyOnWriteArrayList<Float>()
        val toggleSnapshots = CopyOnWriteArrayList<WhiteNoiseSnapshot?>()
        var turnOffAllCalls = 0
        val activeSlotWrites = CopyOnWriteArrayList<Int?>()
        val savedPresets = CopyOnWriteArrayList<Pair<Int, WhiteNoiseSnapshot>>()
        val clearedPresets = CopyOnWriteArrayList<Int>()

        override suspend fun applyWhiteNoiseSnapshot(snapshot: WhiteNoiseSnapshot) {
            appliedSnapshots += snapshot
            prefs.value = prefs.value.copy(
                enabledWhiteNoises = snapshot.enabledIds,
                whiteNoiseVolumes = snapshot.volumes,
                whiteNoiseMasterVolume = snapshot.masterVolume
            )
        }

        override suspend fun setWhiteNoiseTrackState(id: String, enabled: Boolean, volume: Float) {
            trackWrites += Triple(id, enabled, volume)
        }

        override suspend fun setWhiteNoiseMasterVolume(volume: Float) {
            masterWrites += volume
        }

        override suspend fun setLastWhiteNoiseToggleSnapshot(snapshot: WhiteNoiseSnapshot?) {
            toggleSnapshots += snapshot
            prefs.value = prefs.value.copy(lastWhiteNoiseToggleSnapshot = snapshot)
        }

        override suspend fun turnOffAllWhiteNoises() {
            turnOffAllCalls++
            prefs.value = prefs.value.copy(enabledWhiteNoises = emptySet())
        }

        override suspend fun setActiveWhiteNoisePresetSlot(slotIndex: Int?) {
            activeSlotWrites += slotIndex
            prefs.value = prefs.value.copy(activeWhiteNoisePresetSlot = slotIndex)
        }

        override suspend fun saveWhiteNoisePreset(slotIndex: Int, snapshot: WhiteNoiseSnapshot) {
            savedPresets += slotIndex to snapshot
            val updated = prefs.value.whiteNoisePresets.toMutableList()
            updated[slotIndex] = WhiteNoisePresetSlot(
                index = slotIndex,
                enabledIds = snapshot.enabledIds,
                volumes = snapshot.volumes,
                masterVolume = snapshot.masterVolume
            )
            prefs.value = prefs.value.copy(whiteNoisePresets = updated)
        }

        override suspend fun clearWhiteNoisePreset(slotIndex: Int) {
            clearedPresets += slotIndex
            val updated = prefs.value.whiteNoisePresets.toMutableList()
            updated[slotIndex] = WhiteNoisePresetSlot(index = slotIndex)
            prefs.value = prefs.value.copy(whiteNoisePresets = updated)
        }
    }

    private suspend fun awaitUntil(timeoutMs: Long = 1_500L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Condition was not met within ${timeoutMs}ms")
            }
            delay(5L)
        }
    }

    private fun withCoordinator(
        initialPrefs: UserPreferences = UserPreferences(),
        initialMixer: WhiteNoiseState = WhiteNoiseState(),
        block: suspend (
            coordinator: WhiteNoiseCoordinator,
            mixer: FakeWhiteNoiseMixerPort,
            prefs: FakeWhiteNoisePreferencesPort,
            notices: CopyOnWriteArrayList<String>
        ) -> Unit
    ) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val mixer = FakeWhiteNoiseMixerPort(initialMixer)
        val prefs = FakeWhiteNoisePreferencesPort(initialPrefs)
        val notices = CopyOnWriteArrayList<String>()
        val coordinator = WhiteNoiseCoordinator(
            scope = scope,
            mixerPort = mixer,
            preferencesPort = prefs,
            onNotice = { notices += it },
            sliderPersistDebounceMs = 80L
        )
        try {
            block(coordinator, mixer, prefs, notices)
        } finally {
            coordinator.clear()
            scope.cancel()
        }
    }

    @Test
    fun start_prefersActivePresetSlotOverRawTracks() {
        val presets = WhiteNoisePresetSlot.emptySlots().toMutableList()
        presets[2] = WhiteNoisePresetSlot(
            index = 2,
            enabledIds = setOf(WhiteNoiseId.FIREPLACE.id),
            volumes = mapOf(WhiteNoiseId.FIREPLACE.id to 0.85f),
            masterVolume = 0.6f
        )
        withCoordinator(
            initialPrefs = UserPreferences(
                enabledWhiteNoises = setOf(WhiteNoiseId.RAIN.id),
                whiteNoiseVolumes = mapOf(WhiteNoiseId.RAIN.id to 0.3f),
                whiteNoiseMasterVolume = 0.4f,
                whiteNoisePresets = presets,
                activeWhiteNoisePresetSlot = 2
            )
        ) { coordinator, mixer, prefs, _ ->
            coordinator.start()

            awaitUntil { prefs.appliedSnapshots.isNotEmpty() }
            assertEquals(setOf(WhiteNoiseId.FIREPLACE.id), mixer.restoreCalls.last().first)
            assertEquals(0.6f, mixer.restoreCalls.last().third, 0.0001f)
            assertEquals(setOf(WhiteNoiseId.FIREPLACE.id), prefs.appliedSnapshots.single().enabledIds)
        }
    }

    @Test
    fun start_fallsBackToRawTracksWhenNoActivePreset() = withCoordinator(
        initialPrefs = UserPreferences(
            enabledWhiteNoises = setOf(WhiteNoiseId.WIND.id),
            whiteNoiseVolumes = mapOf(WhiteNoiseId.WIND.id to 0.45f),
            whiteNoiseMasterVolume = 0.55f,
            activeWhiteNoisePresetSlot = null
        )
    ) { coordinator, mixer, prefs, _ ->
        coordinator.start()

        assertEquals(setOf(WhiteNoiseId.WIND.id), mixer.restoreCalls.single().first)
        assertEquals(0.55f, mixer.restoreCalls.single().third, 0.0001f)
        assertTrue(prefs.appliedSnapshots.isEmpty())
    }

    @Test
    fun toggleTrack_cancelsPendingDebounceAndPersistsImmediately() = withCoordinator { coordinator, _, prefs, _ ->
        coordinator.setTrackVolume(WhiteNoiseId.RAIN, 0.9f)
        coordinator.toggleTrack(WhiteNoiseId.RAIN)

        awaitUntil { prefs.trackWrites.isNotEmpty() }
        delay(140L)
        assertEquals(listOf(Triple(WhiteNoiseId.RAIN.id, true, 0.9f)), prefs.trackWrites.toList())
    }

    @Test
    fun setTrackAndMasterVolume_clampAndDebounce80ms() = withCoordinator { coordinator, mixer, prefs, _ ->
        coordinator.setTrackVolume(WhiteNoiseId.CAFE, 0.2f)
        coordinator.setTrackVolume(WhiteNoiseId.CAFE, 1.4f)
        coordinator.setMasterVolume(-0.2f)
        coordinator.setMasterVolume(0.65f)

        assertEquals(1f, mixer.state.value.trackOf(WhiteNoiseId.CAFE).volume, 0.0001f)
        assertEquals(0.65f, mixer.state.value.masterVolume, 0.0001f)
        assertTrue(prefs.trackWrites.isEmpty())
        assertTrue(prefs.masterWrites.isEmpty())

        awaitUntil(timeoutMs = 500L) {
            prefs.trackWrites.isNotEmpty() && prefs.masterWrites.isNotEmpty()
        }
        assertEquals(listOf(Triple(WhiteNoiseId.CAFE.id, false, 1f)), prefs.trackWrites.toList())
        assertEquals(listOf(0.65f), prefs.masterWrites.toList())
    }

    @Test
    fun toggleAll_cancelsDebounceSavesSnapshotOnOffAndRestoresOnOn() = withCoordinator { coordinator, mixer, prefs, notices ->
        coordinator.toggleTrack(WhiteNoiseId.RAIN)
        coordinator.setTrackVolume(WhiteNoiseId.RAIN, 0.72f)
        coordinator.setMasterVolume(0.88f)
        awaitUntil { prefs.trackWrites.size == 1 }
        prefs.trackWrites.clear()

        // 发起未落盘防抖任务后立刻一键关闭
        coordinator.setTrackVolume(WhiteNoiseId.RAIN, 0.33f)
        coordinator.setMasterVolume(0.44f)
        coordinator.toggleAll()

        delay(140L)
        assertTrue("未完成的单轨防抖必须被取消", prefs.trackWrites.isEmpty())
        assertTrue("未完成的主音量防抖必须被取消", prefs.masterWrites.isEmpty())
        assertFalse(mixer.state.value.hasActiveTrack)
        assertEquals(1, mixer.turnOffAllCount)
        assertEquals(1, prefs.turnOffAllCalls)
        assertEquals(setOf(WhiteNoiseId.RAIN.id), prefs.toggleSnapshots.single()?.enabledIds)
        assertEquals(0.44f, prefs.toggleSnapshots.single()?.masterVolume ?: 0f, 0.0001f)

        // 再次点击恢复刚才保存的快照
        coordinator.toggleAll()
        awaitUntil { mixer.state.value.hasActiveTrack }
        assertTrue(mixer.state.value.trackOf(WhiteNoiseId.RAIN).isEnabled)
        assertEquals(0.33f, mixer.state.value.trackOf(WhiteNoiseId.RAIN).volume, 0.0001f)
        assertEquals(0.44f, mixer.state.value.masterVolume, 0.0001f)
        assertTrue(notices.isEmpty())
    }

    @Test
    fun toggleAll_whenInactive_fallsBackToActivePresetOrEmitsNotice() {
        val presets = WhiteNoisePresetSlot.emptySlots().toMutableList()
        presets[1] = WhiteNoisePresetSlot(
            index = 1,
            enabledIds = setOf(WhiteNoiseId.PENCIL.id),
            volumes = mapOf(WhiteNoiseId.PENCIL.id to 0.6f),
            masterVolume = 0.7f
        )
        withCoordinator(
            initialPrefs = UserPreferences(
                whiteNoisePresets = presets,
                activeWhiteNoisePresetSlot = 1,
                lastWhiteNoiseToggleSnapshot = null
            )
        ) { coordinator, mixer, _, notices ->
            coordinator.toggleAll()
            awaitUntil { mixer.state.value.hasActiveTrack }
            assertTrue(mixer.state.value.trackOf(WhiteNoiseId.PENCIL).isEnabled)
            assertTrue(notices.isEmpty())
        }

        withCoordinator(initialPrefs = UserPreferences()) { coordinator, mixer, _, notices ->
            coordinator.toggleAll()
            awaitUntil { notices.isNotEmpty() }
            assertFalse(mixer.state.value.hasActiveTrack)
            assertEquals(listOf("暂无可恢复的白噪音状态"), notices.toList())
        }
    }

    @Test
    fun presets_validateBoundsHandleEmptyAndPopulateSlots() {
        val presets = WhiteNoisePresetSlot.emptySlots().toMutableList()
        presets[0] = WhiteNoisePresetSlot(
            index = 0,
            enabledIds = setOf(WhiteNoiseId.NIGHT_CRICKETS.id),
            volumes = mapOf(WhiteNoiseId.NIGHT_CRICKETS.id to 0.5f),
            masterVolume = 0.8f
        )
        withCoordinator(initialPrefs = UserPreferences(whiteNoisePresets = presets)) { coordinator, mixer, prefs, notices ->
            // 越界槽位必须静默忽略
            coordinator.selectPreset(-1)
            coordinator.selectPreset(WhiteNoisePresetSlot.SLOT_COUNT)
            coordinator.savePreset(-1)
            coordinator.savePreset(WhiteNoisePresetSlot.SLOT_COUNT)
            coordinator.clearPreset(-1)
            coordinator.clearPreset(WhiteNoisePresetSlot.SLOT_COUNT)
            assertTrue(prefs.activeSlotWrites.isEmpty())
            assertTrue(prefs.savedPresets.isEmpty())
            assertTrue(prefs.clearedPresets.isEmpty())
            assertTrue(notices.isEmpty())

            // 空混音保存保护
            coordinator.savePreset(3)
            assertEquals(listOf("当前没有开启的白噪音，无法保存"), notices.toList())
            assertTrue(prefs.savedPresets.isEmpty())

            // 选择空槽位
            coordinator.selectPreset(4)
            awaitUntil { notices.size == 2 }
            assertEquals("已选中预设 5（空槽位，点击「保存」写入当前混音）", notices[1])

            // 选择有内容槽位前先产生未落盘防抖
            coordinator.setMasterVolume(0.2f)
            coordinator.selectPreset(0)
            delay(140L)
            assertTrue("切换预设必须取消未完成的防抖写入", prefs.masterWrites.isEmpty())
            assertTrue(mixer.state.value.trackOf(WhiteNoiseId.NIGHT_CRICKETS).isEnabled)
            assertEquals("已切换到预设 1", notices[2])

            // 保存当前有效混音到槽位 3
            coordinator.savePreset(3)
            awaitUntil { prefs.savedPresets.size == 1 }
            assertEquals(3, prefs.savedPresets.single().first)
            assertEquals("已保存到预设 4", notices[3])

            // 清空槽位 3
            coordinator.clearPreset(3)
            awaitUntil { prefs.clearedPresets.size == 1 }
            assertEquals(3, prefs.clearedPresets.single())
            assertEquals("已清空预设 4", notices[4])
        }
    }

    @Test
    fun applyRestoredPreferences_cancelsDebounceAndRestoresRawPrefs() = withCoordinator { coordinator, mixer, prefs, _ ->
        coordinator.setMasterVolume(0.15f)
        coordinator.applyRestoredPreferences(
            UserPreferences(
                enabledWhiteNoises = setOf(WhiteNoiseId.RAIN.id),
                whiteNoiseVolumes = mapOf(WhiteNoiseId.RAIN.id to 0.6f),
                whiteNoiseMasterVolume = 0.75f
            )
        )
        delay(140L)
        assertTrue(prefs.masterWrites.isEmpty())
        assertTrue(mixer.state.value.trackOf(WhiteNoiseId.RAIN).isEnabled)
        assertEquals(0.75f, mixer.state.value.masterVolume, 0.0001f)
        assertNull(prefs.prefs.value.activeWhiteNoisePresetSlot)
    }
}
