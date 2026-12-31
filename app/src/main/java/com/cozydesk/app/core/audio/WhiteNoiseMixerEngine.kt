package com.cozydesk.app.core.audio

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoiseState
import com.cozydesk.app.domain.model.WhiteNoiseTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 6 路环境白噪音独立多轨混音引擎。
 *
 * **核心音频焦点铁律**：
 * - 若 `res/raw/{rawResName}` 存在真实音频资源，则使用独立 [ExoPlayer] 无缝单曲循环播放，
 *   并**显式关闭音频焦点申请**（`handleAudioFocus = false`）。
 * - 若 `res/raw/{rawResName}` 尚未内置音频文件，则自动切换至 [ProceduralNoisePlayer]，
 *   以不申请音频焦点的 `AudioTrack` 流式合成柔和环境音，开箱即可多轨混音。
 * - 由此确保：书桌音乐与任意多路白噪音可同时播放，永不互相抢占音频焦点！
 *
 * 每路实际输出音量 = `(track.volume * state.masterVolume).coerceIn(0f, 1f)`。
 */
class WhiteNoiseMixerEngine(context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private val _state = MutableStateFlow(WhiteNoiseState())
    val state: StateFlow<WhiteNoiseState> = _state.asStateFlow()

    private val channels = mutableMapOf<WhiteNoiseId, NoiseChannelPlayer>()
    private var isReleased = false

    // Phase 5: ColorOS 独立前台服务保活与来电/音频打断自动 Ducking/暂停恢复
    private var isExternalMusicPlaying = false
    private var isExternalPomodoroRunning = false
    private var isStandaloneFgsRunning = false
    private var isPausedByInterruption = false
    private var interruptionGainMultiplier = 1f
    // PRD #4 / PRD #9: 临时增益系数（绝不修改 track.volume 与 masterVolume）
    private var linkageGainMultiplier = 1f
    private var sleepFadeGainMultiplier = 1f

    private val audioManager: AudioManager? =
        appContext.getSystemService(AudioManager::class.java)

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            evaluateSystemAudioInterruption(configs)
        }
    }

    private val modeChangedListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AudioManager.OnModeChangedListener {
            evaluateSystemAudioInterruption(
                runCatching { audioManager?.activePlaybackConfigurations.orEmpty() }
                    .getOrDefault(emptyList())
            )
        }
    } else {
        null
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                // 耳机意外断开时关闭白噪音，防止教室/图书馆突然外放
                if (_state.value.hasActiveTrack) {
                    turnOffAll()
                }
            }
        }
    }

    private var receiversRegistered = false

    init {
        registerInterruptionMonitors()
    }

    /**
     * 同步外部保活状态：仅在「开启白噪音、未播音乐、未运行番茄钟」时挂载低打扰独立前台服务。
     */
    fun updateExternalKeepAliveState(
        isMusicPlaying: Boolean,
        isPomodoroRunning: Boolean
    ) {
        synchronized(lock) {
            if (isReleased) return
            if (isExternalMusicPlaying == isMusicPlaying &&
                isExternalPomodoroRunning == isPomodoroRunning
            ) {
                return
            }
            isExternalMusicPlaying = isMusicPlaying
            isExternalPomodoroRunning = isPomodoroRunning
            syncStandaloneForegroundServiceLocked(_state.value)
        }
    }

    /**
     * 从持久化偏好恢复 6 路白噪音的开关、独立音量与总音量。
     */
    fun restoreState(
        enabledIds: Set<String>,
        volumes: Map<String, Float>,
        masterVolume: Float
    ) {
        synchronized(lock) {
            if (isReleased) return
            val clampedMaster = masterVolume.coerceIn(0f, 1f)
            val restoredTracks = WhiteNoiseId.entries.map { id ->
                val vol = (volumes[id.id] ?: DEFAULT_TRACK_VOLUME).coerceIn(0f, 1f)
                val enabled = (id.id in enabledIds) && vol > ENABLE_THRESHOLD
                WhiteNoiseTrack(
                    id = id,
                    isEnabled = enabled,
                    volume = vol
                )
            }
            val newState = WhiteNoiseState(
                tracks = restoredTracks,
                masterVolume = clampedMaster
            )
            _state.value = newState
            syncAllChannelsLocked(newState)
            syncStandaloneForegroundServiceLocked(newState)
        }
    }

    /**
     * 切换单路白噪音开关。若开启时该路音量为 0，则自动恢复至默认柔和音量。
     */
    fun toggleTrack(id: WhiteNoiseId) {
        synchronized(lock) {
            if (isReleased) return
            val current = _state.value.trackOf(id)
            setTrackEnabledLocked(id, !current.isEnabled)
        }
    }

    /**
     * 显式设置单路白噪音的开关状态。
     */
    fun setTrackEnabled(id: WhiteNoiseId, enabled: Boolean) {
        synchronized(lock) {
            if (isReleased) return
            setTrackEnabledLocked(id, enabled)
        }
    }

    /**
     * 调节单路白噪音音量（0f..1f）：
     * - `volume > 0.005f` 自动开启该音轨并立即生效
     * - `volume <= 0.005f` 自动关闭该音轨并释放声道负载
     */
    fun setTrackVolume(id: WhiteNoiseId, volume: Float) {
        synchronized(lock) {
            if (isReleased) return
            val clamped = volume.coerceIn(0f, 1f)
            val shouldEnable = clamped > ENABLE_THRESHOLD
            val currentState = _state.value
            val updatedTracks = currentState.tracks.map { track ->
                if (track.id == id) {
                    track.copy(isEnabled = shouldEnable, volume = clamped)
                } else {
                    track
                }
            }
            val newState = currentState.copy(tracks = updatedTracks)
            _state.value = newState
            applyChannelStateLocked(
                track = newState.trackOf(id),
                masterVolume = newState.masterVolume
            )
            syncStandaloneForegroundServiceLocked(newState)
        }
    }

    /**
     * 调节白噪音总音量（0f..1f），立即按比例重算所有活跃音轨的实际输出音量。
     */
    fun setMasterVolume(volume: Float) {
        synchronized(lock) {
            if (isReleased) return
            val clampedMaster = volume.coerceIn(0f, 1f)
            val newState = _state.value.copy(masterVolume = clampedMaster)
            _state.value = newState
            newState.tracks.forEach { track ->
                if (track.isEnabled) {
                    applyChannelStateLocked(track, clampedMaster)
                }
            }
        }
    }

    /**
     * 调整番茄钟音频联动临时增益系数（0f..1f），不修改各音轨与总音量滑块值。
     */
    fun setLinkageGainMultiplier(multiplier: Float) {
        synchronized(lock) {
            if (isReleased) return
            val clamped = if (multiplier.isFinite()) multiplier.coerceIn(0f, 1f) else 1f
            if (linkageGainMultiplier == clamped) return
            linkageGainMultiplier = clamped
            val state = _state.value
            state.tracks.forEach { track ->
                if (track.isEnabled) {
                    applyChannelStateLocked(track, state.masterVolume)
                }
            }
        }
    }

    /**
     * 调整定时淡出临时增益系数（0f..1f），不修改各音轨与总音量滑块值。
     */
    fun setSleepFadeGainMultiplier(multiplier: Float) {
        synchronized(lock) {
            if (isReleased) return
            val clamped = if (multiplier.isFinite()) multiplier.coerceIn(0f, 1f) else 1f
            if (sleepFadeGainMultiplier == clamped) return
            sleepFadeGainMultiplier = clamped
            val state = _state.value
            state.tracks.forEach { track ->
                if (track.isEnabled) {
                    applyChannelStateLocked(track, state.masterVolume)
                }
            }
        }
    }

    /**
     * 一键关闭全部白噪音通道（保留各路已调好的音量滑块值，方便下次恢复）。
     */
    fun turnOffAll() {
        synchronized(lock) {
            if (isReleased) return
            val newState = _state.value.copy(
                tracks = _state.value.tracks.map { it.copy(isEnabled = false) }
            )
            _state.value = newState
            channels.values.forEach { it.stop() }
            syncStandaloneForegroundServiceLocked(newState)
        }
    }

    /**
     * 释放全部底层 ExoPlayer / AudioTrack 音频资源与系统音频监听。
     */
    fun release() {
        synchronized(lock) {
            if (isReleased) return
            isReleased = true
            unregisterInterruptionMonitors()
            if (isStandaloneFgsRunning) {
                isStandaloneFgsRunning = false
                WhiteNoiseForegroundService.stop(appContext)
            }
            channels.values.forEach { it.release() }
            channels.clear()
            _state.value = _state.value.copy(
                tracks = _state.value.tracks.map { it.copy(isEnabled = false) }
            )
        }
    }

    private fun setTrackEnabledLocked(id: WhiteNoiseId, enabled: Boolean) {
        val currentState = _state.value
        val updatedTracks = currentState.tracks.map { track ->
            if (track.id == id) {
                val resolvedVolume = if (enabled && track.volume <= ENABLE_THRESHOLD) {
                    DEFAULT_TRACK_VOLUME
                } else {
                    track.volume
                }
                track.copy(isEnabled = enabled, volume = resolvedVolume)
            } else {
                track
            }
        }
        val newState = currentState.copy(tracks = updatedTracks)
        _state.value = newState
        applyChannelStateLocked(
            track = newState.trackOf(id),
            masterVolume = newState.masterVolume
        )
        syncStandaloneForegroundServiceLocked(newState)
    }

    private fun syncAllChannelsLocked(state: WhiteNoiseState) {
        state.tracks.forEach { track ->
            applyChannelStateLocked(track, state.masterVolume)
        }
    }

    private fun applyChannelStateLocked(track: WhiteNoiseTrack, masterVolume: Float) {
        val effectiveVolume = (
            track.volume *
                masterVolume *
                interruptionGainMultiplier *
                linkageGainMultiplier *
                sleepFadeGainMultiplier
            ).coerceIn(0f, 1f)
        if (track.isEnabled && track.volume > ENABLE_THRESHOLD && !isPausedByInterruption) {
            val player = getOrCreateChannelLocked(track.id)
            player.setVolume(effectiveVolume)
            player.start()
        } else {
            channels[track.id]?.stop()
        }
    }

    private fun syncStandaloneForegroundServiceLocked(state: WhiteNoiseState) {
        val shouldRun = state.hasActiveTrack &&
            !isExternalMusicPlaying &&
            !isExternalPomodoroRunning
        if (shouldRun && !isStandaloneFgsRunning) {
            isStandaloneFgsRunning = true
            WhiteNoiseForegroundService.startOrSync(appContext)
        } else if (!shouldRun && isStandaloneFgsRunning) {
            isStandaloneFgsRunning = false
            WhiteNoiseForegroundService.stop(appContext)
        }
    }

    private fun registerInterruptionMonitors() {
        runCatching {
            audioManager?.registerAudioPlaybackCallback(playbackCallback, mainHandler)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (modeChangedListener as? AudioManager.OnModeChangedListener)?.let { listener ->
                    audioManager?.addOnModeChangedListener(
                        ContextCompat.getMainExecutor(appContext),
                        listener
                    )
                }
            }
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiversRegistered = true
        }
    }

    private fun unregisterInterruptionMonitors() {
        if (!receiversRegistered) return
        receiversRegistered = false
        runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (modeChangedListener as? AudioManager.OnModeChangedListener)?.let { listener ->
                runCatching { audioManager?.removeOnModeChangedListener(listener) }
            }
        }
        runCatching { appContext.unregisterReceiver(becomingNoisyReceiver) }
    }

    /**
     * 零音频焦点冲突的来电/响铃/导航提示监测：
     * - 来电、通话、闹钟期间温和暂停白噪音，结束后自动恢复；
     * - 导航播报/语音助手期间自动 Ducking 至 25% 音量，播报结束后平滑恢复 100%；
     * - 本应用书桌音乐使用 USAGE_MEDIA，绝不触发白噪音暂停或压低。
     */
    private fun evaluateSystemAudioInterruption(configs: List<AudioPlaybackConfiguration>) {
        synchronized(lock) {
            if (isReleased) return
            val mode = runCatching { audioManager?.mode ?: AudioManager.MODE_NORMAL }
                .getOrDefault(AudioManager.MODE_NORMAL)
            val inPhoneOrCallMode = mode == AudioManager.MODE_RINGTONE ||
                mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION

            var shouldPause = inPhoneOrCallMode
            var shouldDuck = false

            for (cfg in configs) {
                when (cfg.audioAttributes.usage) {
                    AndroidAudioAttributes.USAGE_VOICE_COMMUNICATION,
                    AndroidAudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING,
                    AndroidAudioAttributes.USAGE_NOTIFICATION_RINGTONE,
                    AndroidAudioAttributes.USAGE_ALARM -> {
                        shouldPause = true
                    }
                    AndroidAudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
                    AndroidAudioAttributes.USAGE_ASSISTANT -> {
                        shouldDuck = true
                    }
                }
            }

            val nextGain = if (shouldDuck && !shouldPause) DUCK_GAIN_MULTIPLIER else 1f
            if (shouldPause == isPausedByInterruption && nextGain == interruptionGainMultiplier) {
                return
            }
            isPausedByInterruption = shouldPause
            interruptionGainMultiplier = nextGain
            syncAllChannelsLocked(_state.value)
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun getOrCreateChannelLocked(id: WhiteNoiseId): NoiseChannelPlayer {
        return channels.getOrPut(id) {
            val rawResId = appContext.resources.getIdentifier(
                id.rawResName,
                "raw",
                appContext.packageName
            )
            if (rawResId != 0) {
                RawExoNoiseChannelPlayer(
                    appContext = appContext,
                    rawResId = rawResId,
                    mainHandler = mainHandler
                )
            } else {
                ProceduralNoiseChannelAdapter(ProceduralNoisePlayer(id))
            }
        }
    }

    private interface NoiseChannelPlayer {
        fun start()
        fun stop()
        fun setVolume(volume: Float)
        fun release()
    }

    /**
     * 程序化白噪音播放器适配器（无音频焦点申请）。
     */
    private class ProceduralNoiseChannelAdapter(
        private val delegate: ProceduralNoisePlayer
    ) : NoiseChannelPlayer {
        override fun start() = delegate.start()
        override fun stop() = delegate.stop()
        override fun setVolume(volume: Float) = delegate.setVolume(volume)
        override fun release() = delegate.release()
    }

    /**
     * 基于 `res/raw` 资源文件的独立 ExoPlayer 通道，显式禁用音频焦点（`handleAudioFocus = false`）。
     * 所有 ExoPlayer 操作均调度至主线程执行，保证 Media3 线程安全。
     */
    private class RawExoNoiseChannelPlayer(
        private val appContext: Context,
        private val rawResId: Int,
        private val mainHandler: Handler
    ) : NoiseChannelPlayer {

        private var exoPlayer: ExoPlayer? = null
        private var released = false
        private var pendingVolume = DEFAULT_TRACK_VOLUME

        override fun start() {
            runOnMain {
                if (released) return@runOnMain
                val player = ensurePlayerOnMain() ?: return@runOnMain
                runCatching {
                    player.volume = pendingVolume
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.play()
                }
            }
        }

        override fun stop() {
            runOnMain {
                runCatching {
                    exoPlayer?.pause()
                }
            }
        }

        override fun setVolume(volume: Float) {
            val clamped = volume.coerceIn(0f, 1f)
            runOnMain {
                pendingVolume = clamped
                runCatching {
                    exoPlayer?.volume = clamped
                }
            }
        }

        override fun release() {
            runOnMain {
                if (released) return@runOnMain
                released = true
                runCatching {
                    exoPlayer?.release()
                }
                exoPlayer = null
            }
        }

        private fun ensurePlayerOnMain(): ExoPlayer? {
            if (released) return null
            exoPlayer?.let { return it }

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION)
                .build()

            val rawUri = "android.resource://${appContext.packageName}/$rawResId".toUri()
            return runCatching {
                ExoPlayer.Builder(appContext)
                    .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
                    .build()
                    .apply {
                        repeatMode = Player.REPEAT_MODE_ONE
                        volume = pendingVolume
                        setMediaItem(MediaItem.fromUri(rawUri))
                        prepare()
                    }
            }.getOrNull()?.also { created ->
                exoPlayer = created
            }
        }

        private inline fun runOnMain(crossinline block: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                block()
            } else {
                mainHandler.post { block() }
            }
        }
    }

    companion object {
        private const val DEFAULT_TRACK_VOLUME = 0.5f
        private const val ENABLE_THRESHOLD = 0.005f
        private const val DUCK_GAIN_MULTIPLIER = 0.25f
    }
}
