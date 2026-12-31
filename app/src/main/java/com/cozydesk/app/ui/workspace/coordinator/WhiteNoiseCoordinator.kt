package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoisePresetSlot
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import com.cozydesk.app.domain.model.WhiteNoiseState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 6 路自然白噪音混音器窄域 UI 动作接口。
 */
@Immutable
interface WhiteNoiseActions {
    fun toggleTrack(id: WhiteNoiseId)
    fun setTrackVolume(id: WhiteNoiseId, volume: Float)
    fun setMasterVolume(volume: Float)
    fun toggleAll()
    fun selectPreset(slotIndex: Int)
    fun savePreset(slotIndex: Int)
    fun clearPreset(slotIndex: Int)
}

/**
 * 白噪音混音引擎端口（由 WorkspaceViewModel 适配至 WhiteNoiseMixerEngine）。
 */
interface WhiteNoiseMixerPort {
    val state: StateFlow<WhiteNoiseState>

    fun restoreState(
        enabledIds: Set<String>,
        volumes: Map<String, Float>,
        masterVolume: Float
    )
    fun toggleTrack(id: WhiteNoiseId)
    fun setTrackVolume(id: WhiteNoiseId, volume: Float)
    fun setMasterVolume(volume: Float)
    fun turnOffAll()
}

/**
 * 白噪音偏好持久化端口。
 */
interface WhiteNoisePreferencesPort {
    val preferencesFlow: Flow<UserPreferences>

    suspend fun applyWhiteNoiseSnapshot(snapshot: WhiteNoiseSnapshot)
    suspend fun setWhiteNoiseTrackState(id: String, enabled: Boolean, volume: Float)
    suspend fun setWhiteNoiseMasterVolume(volume: Float)
    suspend fun setLastWhiteNoiseToggleSnapshot(snapshot: WhiteNoiseSnapshot?)
    suspend fun turnOffAllWhiteNoises()
    suspend fun setActiveWhiteNoisePresetSlot(slotIndex: Int?)
    suspend fun saveWhiteNoisePreset(slotIndex: Int, snapshot: WhiteNoiseSnapshot)
    suspend fun clearWhiteNoisePreset(slotIndex: Int)
}

/**
 * 白噪音混音器协调器（纯 Kotlin 深模块）：
 * - 启动恢复偏好（优先使用有效激活预设槽位，其次回退原始音轨配置）；
 * - 80ms 滑块持久化防抖（主音量与 6 路独立音轨）；
 * - 一键全关/恢复快照（取消未完成的防抖任务，优先恢复上次关闭快照，其次回退激活预设）；
 * - 5 槽位手动预设边界校验与空混音保存保护。
 */
class WhiteNoiseCoordinator(
    private val scope: CoroutineScope,
    private val mixerPort: WhiteNoiseMixerPort,
    private val preferencesPort: WhiteNoisePreferencesPort,
    private val onNotice: (String) -> Unit,
    private val sliderPersistDebounceMs: Long = SLIDER_PERSIST_DEBOUNCE_MS
) : WhiteNoiseActions {

    val whiteNoiseState: StateFlow<WhiteNoiseState>
        get() = mixerPort.state

    private var startupJob: Job? = null
    private var masterPersistJob: Job? = null
    private val trackPersistJobs = mutableMapOf<WhiteNoiseId, Job>()
    private var started: Boolean = false

    fun start() {
        if (started) return
        started = true
        startupJob = scope.launch {
            val initialPrefs = preferencesPort.preferencesFlow.first()
            restoreInitialPreferences(initialPrefs)
        }
    }

    suspend fun restoreInitialPreferences(initialPrefs: UserPreferences) {
        val activePresetSnapshot = initialPrefs.activeWhiteNoisePresetSlot
            ?.let { idx -> initialPrefs.whiteNoisePresets.getOrNull(idx) }
            ?.toSnapshot()
        if (activePresetSnapshot != null) {
            mixerPort.restoreState(
                enabledIds = activePresetSnapshot.enabledIds,
                volumes = activePresetSnapshot.volumes,
                masterVolume = activePresetSnapshot.masterVolume
            )
            preferencesPort.applyWhiteNoiseSnapshot(activePresetSnapshot)
        } else {
            mixerPort.restoreState(
                enabledIds = initialPrefs.enabledWhiteNoises,
                volumes = initialPrefs.whiteNoiseVolumes,
                masterVolume = initialPrefs.whiteNoiseMasterVolume
            )
        }
    }

    override fun toggleTrack(id: WhiteNoiseId) {
        mixerPort.toggleTrack(id)
        val updated = mixerPort.state.value.trackOf(id)
        trackPersistJobs.remove(id)?.cancel()
        scope.launch {
            preferencesPort.setWhiteNoiseTrackState(
                id = id.id,
                enabled = updated.isEnabled,
                volume = updated.volume
            )
        }
    }

    override fun setTrackVolume(id: WhiteNoiseId, volume: Float) {
        mixerPort.setTrackVolume(id, volume)
        val updated = mixerPort.state.value.trackOf(id)
        trackPersistJobs[id]?.cancel()
        trackPersistJobs[id] = scope.launch {
            delay(sliderPersistDebounceMs)
            preferencesPort.setWhiteNoiseTrackState(
                id = id.id,
                enabled = updated.isEnabled,
                volume = updated.volume
            )
        }
    }

    override fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        mixerPort.setMasterVolume(clamped)
        masterPersistJob?.cancel()
        masterPersistJob = scope.launch {
            delay(sliderPersistDebounceMs)
            preferencesPort.setWhiteNoiseMasterVolume(clamped)
        }
    }

    override fun toggleAll() {
        val currentState = mixerPort.state.value
        cancelPendingPersistJobs()

        if (currentState.hasActiveTrack) {
            val snapshot = currentState.toSnapshot().sanitized()
            mixerPort.turnOffAll()
            scope.launch {
                preferencesPort.setLastWhiteNoiseToggleSnapshot(snapshot)
                preferencesPort.turnOffAllWhiteNoises()
            }
        } else {
            scope.launch {
                val prefs = preferencesPort.preferencesFlow.first()
                val restoreSnapshot = prefs.lastWhiteNoiseToggleSnapshot?.sanitized()
                    ?: prefs.activeWhiteNoisePresetSlot
                        ?.let { idx -> prefs.whiteNoisePresets.getOrNull(idx) }
                        ?.toSnapshot()
                if (restoreSnapshot == null) {
                    onNotice("暂无可恢复的白噪音状态")
                    return@launch
                }
                mixerPort.restoreState(
                    enabledIds = restoreSnapshot.enabledIds,
                    volumes = restoreSnapshot.volumes,
                    masterVolume = restoreSnapshot.masterVolume
                )
                preferencesPort.applyWhiteNoiseSnapshot(restoreSnapshot)
            }
        }
    }

    override fun selectPreset(slotIndex: Int) {
        if (slotIndex !in 0 until WhiteNoisePresetSlot.SLOT_COUNT) return
        scope.launch {
            val prefs = preferencesPort.preferencesFlow.first()
            val slot = prefs.whiteNoisePresets.getOrNull(slotIndex) ?: return@launch
            preferencesPort.setActiveWhiteNoisePresetSlot(slotIndex)
            val snapshot = slot.toSnapshot()
            if (snapshot == null) {
                onNotice("已选中${slot.label}（空槽位，点击「保存」写入当前混音）")
                return@launch
            }
            cancelPendingPersistJobs()
            mixerPort.restoreState(
                enabledIds = snapshot.enabledIds,
                volumes = snapshot.volumes,
                masterVolume = snapshot.masterVolume
            )
            preferencesPort.applyWhiteNoiseSnapshot(snapshot)
            onNotice("已切换到${slot.label}")
        }
    }

    override fun savePreset(slotIndex: Int) {
        if (slotIndex !in 0 until WhiteNoisePresetSlot.SLOT_COUNT) return
        val snapshot = mixerPort.state.value.toSnapshot().sanitized()
        if (snapshot == null) {
            onNotice("当前没有开启的白噪音，无法保存")
            return
        }
        scope.launch {
            preferencesPort.saveWhiteNoisePreset(slotIndex, snapshot)
            onNotice("已保存到预设 ${slotIndex + 1}")
        }
    }

    override fun clearPreset(slotIndex: Int) {
        if (slotIndex !in 0 until WhiteNoisePresetSlot.SLOT_COUNT) return
        scope.launch {
            preferencesPort.clearWhiteNoisePreset(slotIndex)
            onNotice("已清空预设 ${slotIndex + 1}")
        }
    }

    fun applyRestoredPreferences(prefs: UserPreferences) {
        cancelPendingPersistJobs()
        mixerPort.restoreState(
            enabledIds = prefs.enabledWhiteNoises,
            volumes = prefs.whiteNoiseVolumes,
            masterVolume = prefs.whiteNoiseMasterVolume
        )
    }

    fun clear() {
        startupJob?.cancel()
        startupJob = null
        cancelPendingPersistJobs()
        started = false
    }

    private fun cancelPendingPersistJobs() {
        trackPersistJobs.values.forEach { it.cancel() }
        trackPersistJobs.clear()
        masterPersistJob?.cancel()
        masterPersistJob = null
    }

    companion object {
        const val SLIDER_PERSIST_DEBOUNCE_MS: Long = 80L
    }
}
