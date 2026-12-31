package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.model.BreakAudioBehavior
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 番茄钟音频联动引擎音频端口（零 Android 依赖）。
 * 淡入淡出与休息压低均通过临时增益系数实现，不修改用户保存的音量滑块值。
 */
interface PomodoroLinkageAudioPort {
    val isMusicPlaying: Boolean
    val hasActiveMusicQueue: Boolean
    val isWhiteNoisePlaying: Boolean
    fun captureWhiteNoiseSnapshot(): WhiteNoiseSnapshot?
    fun getFallbackWhiteNoiseSnapshot(): WhiteNoiseSnapshot?
    fun resumeMusic()
    fun pauseMusic()
    fun setMusicLinkageGain(multiplier: Float)
    fun restoreWhiteNoiseFromSnapshot(snapshot: WhiteNoiseSnapshot)
    fun pauseWhiteNoise()
    fun setWhiteNoiseLinkageGain(multiplier: Float)
}

/**
 * 纯 Kotlin 番茄钟音频联动控制器（PRD #4）：
 * - 开始专注时可选自动开启白噪音（恢复上次关闭前快照）/ 自动恢复音乐（仅在存在活跃队列时）；
 * - 进入休息时支持「保持播放 / 压低音量 / 自动暂停」，全程平滑淡入淡出，绝不跳变；
 * - 严格尊重用户手动操作：休息中用户手动播放/暂停或调整音量后，下一阶段不再强制覆写；
 * - 定时淡出优先级更高：当 [AudioSleepTimerEngine] 到期停止某路音频后，本控制器绝不自动拉起；
 * - 默认配置（全关 + 保持播放）对既有行为零影响，仅在真正执行联动时发射柔和提示。
 */
class PomodoroAudioLinkageController(
    private val scope: CoroutineScope,
    private val audioPort: PomodoroLinkageAudioPort,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val fadeSteps: Int = DEFAULT_FADE_STEPS,
    private val fadeDurationMs: Long = DEFAULT_FADE_DURATION_MS
) {
    private enum class ActivePhase {
        IDLE,
        FOCUS,
        BREAK
    }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var observationJob: Job? = null
    private var musicFadeJob: Job? = null
    private var whiteNoiseFadeJob: Job? = null

    private var currentMusicGain: Float = 1f
    private var currentWhiteNoiseGain: Float = 1f

    private var lastPhase: ActivePhase = ActivePhase.IDLE
    private var latestPreferences: UserPreferences = UserPreferences()

    // 休息阶段自动化状态
    private var didDuckMusicForBreak: Boolean = false
    private var didDuckWhiteNoiseForBreak: Boolean = false
    private var didPauseMusicForBreak: Boolean = false
    private var didPauseWhiteNoiseForBreak: Boolean = false
    private var breakPausedWhiteNoiseSnapshot: WhiteNoiseSnapshot? = null

    // 用户手动覆写标记（当前休息及返回专注时生效）
    private var userOverrodeMusicDuringBreak: Boolean = false
    private var userOverrodeWhiteNoiseDuringBreak: Boolean = false

    // 定时淡出到期优先级标记（用户后续手动开启时自动清除）
    private var sleepStoppedMusic: Boolean = false
    private var sleepStoppedWhiteNoise: Boolean = false

    fun observe(
        timerStateFlow: Flow<PomodoroTimerState>,
        preferencesFlow: Flow<UserPreferences>
    ) {
        if (observationJob != null) return
        observationJob = scope.launch {
            combine(timerStateFlow, preferencesFlow) { timer, prefs ->
                timer to prefs
            }.collect { (timer, prefs) ->
                onStateObserved(timer, prefs)
            }
        }
    }

    fun onStateObserved(
        timerState: PomodoroTimerState,
        prefs: UserPreferences
    ) {
        latestPreferences = prefs
        val nextPhase = resolveActivePhase(timerState)
        if (nextPhase == lastPhase) return

        val previousPhase = lastPhase
        lastPhase = nextPhase

        when (nextPhase) {
            ActivePhase.FOCUS -> handleEnteringFocus(prefs)
            ActivePhase.BREAK -> handleEnteringBreak(prefs)
            ActivePhase.IDLE -> handleLeavingToIdle(previousPhase, timerState.mode)
        }
    }

    /**
     * 定时淡出到期回调（Sleep Timer 优先级高于番茄钟音频联动）。
     */
    fun onSleepTimerExpired(expiredScope: SleepTimerScope) {
        if (expiredScope.targetsMusic) {
            musicFadeJob?.cancel()
            musicFadeJob = null
            sleepStoppedMusic = true
            didDuckMusicForBreak = false
            didPauseMusicForBreak = false
            setMusicGainImmediate(1f)
        }
        if (expiredScope.targetsWhiteNoise) {
            whiteNoiseFadeJob?.cancel()
            whiteNoiseFadeJob = null
            sleepStoppedWhiteNoise = true
            didDuckWhiteNoiseForBreak = false
            didPauseWhiteNoiseForBreak = false
            breakPausedWhiteNoiseSnapshot = null
            setWhiteNoiseGainImmediate(1f)
        }
    }

    /**
     * 用户手动点击播放/暂停音乐或切歌时调用。
     */
    fun onUserManualMusicPlaybackAction() {
        sleepStoppedMusic = false
        if (lastPhase == ActivePhase.BREAK || didDuckMusicForBreak || didPauseMusicForBreak) {
            userOverrodeMusicDuringBreak = true
            musicFadeJob?.cancel()
            musicFadeJob = null
            if (currentMusicGain < 0.999f) {
                setMusicGainImmediate(1f)
            }
            didDuckMusicForBreak = false
            didPauseMusicForBreak = false
        }
    }

    /**
     * 用户手动拖动音乐音量滑块时调用。
     */
    fun onUserManualMusicVolumeChanged() {
        if (lastPhase == ActivePhase.BREAK || didDuckMusicForBreak) {
            userOverrodeMusicDuringBreak = true
            musicFadeJob?.cancel()
            musicFadeJob = null
            if (currentMusicGain < 0.999f) {
                setMusicGainImmediate(1f)
            }
            didDuckMusicForBreak = false
        }
    }

    /**
     * 用户手动开关白噪音、调节白噪音音量或切换预设时调用。
     */
    fun onUserManualWhiteNoiseAction() {
        sleepStoppedWhiteNoise = false
        if (lastPhase == ActivePhase.BREAK || didDuckWhiteNoiseForBreak || didPauseWhiteNoiseForBreak) {
            userOverrodeWhiteNoiseDuringBreak = true
            whiteNoiseFadeJob?.cancel()
            whiteNoiseFadeJob = null
            if (currentWhiteNoiseGain < 0.999f) {
                setWhiteNoiseGainImmediate(1f)
            }
            didDuckWhiteNoiseForBreak = false
            didPauseWhiteNoiseForBreak = false
            breakPausedWhiteNoiseSnapshot = null
        }
    }

    fun clear() {
        observationJob?.cancel()
        observationJob = null
        musicFadeJob?.cancel()
        musicFadeJob = null
        whiteNoiseFadeJob?.cancel()
        whiteNoiseFadeJob = null
        setMusicGainImmediate(1f)
        setWhiteNoiseGainImmediate(1f)
    }

    private fun handleEnteringFocus(prefs: UserPreferences) {
        val notices = mutableListOf<String>()

        // 1. 音乐联动：恢复休息期被压低/暂停的音乐，或按开关在专注开始时自动恢复
        var handledMusic = false
        if (!userOverrodeMusicDuringBreak && !sleepStoppedMusic) {
            if (didPauseMusicForBreak && audioPort.hasActiveMusicQueue) {
                fadeInMusicFromZero()
                audioPort.resumeMusic()
                handledMusic = true
                notices += "已恢复音乐"
            } else if (didDuckMusicForBreak) {
                fadeMusicGainTo(1f)
                handledMusic = true
                notices += "已恢复音乐音量"
            }
        }
        if (!handledMusic &&
            prefs.autoResumeMusicOnFocus &&
            !userOverrodeMusicDuringBreak &&
            !sleepStoppedMusic &&
            !audioPort.isMusicPlaying &&
            audioPort.hasActiveMusicQueue
        ) {
            fadeInMusicFromZero()
            audioPort.resumeMusic()
            notices += "已自动恢复音乐"
        }

        // 2. 白噪音联动：恢复休息期被压低/暂停的白噪音，或按开关恢复上次快照
        var handledWhiteNoise = false
        if (!userOverrodeWhiteNoiseDuringBreak && !sleepStoppedWhiteNoise) {
            val savedBreakSnapshot = breakPausedWhiteNoiseSnapshot
            if (didPauseWhiteNoiseForBreak && savedBreakSnapshot != null) {
                setWhiteNoiseGainImmediate(0f)
                audioPort.restoreWhiteNoiseFromSnapshot(savedBreakSnapshot)
                fadeWhiteNoiseGainTo(1f)
                handledWhiteNoise = true
                notices += "已恢复白噪音"
            } else if (didDuckWhiteNoiseForBreak) {
                fadeWhiteNoiseGainTo(1f)
                handledWhiteNoise = true
                notices += "已恢复白噪音音量"
            }
        }
        if (!handledWhiteNoise &&
            prefs.autoStartWhiteNoiseOnFocus &&
            !userOverrodeWhiteNoiseDuringBreak &&
            !sleepStoppedWhiteNoise &&
            !audioPort.isWhiteNoisePlaying
        ) {
            val snapshot = audioPort.getFallbackWhiteNoiseSnapshot()?.sanitized()
            if (snapshot != null) {
                setWhiteNoiseGainImmediate(0f)
                audioPort.restoreWhiteNoiseFromSnapshot(snapshot)
                fadeWhiteNoiseGainTo(1f)
                notices += "已自动开启白噪音"
            }
        }

        resetBreakTrackingFlags()

        if (notices.isNotEmpty()) {
            _events.tryEmit("专注开始 · ${notices.joinToString("，")}")
        }
    }

    private fun handleEnteringBreak(prefs: UserPreferences) {
        resetBreakTrackingFlags()

        when (prefs.breakAudioBehavior) {
            BreakAudioBehavior.KEEP_PLAYING -> Unit
            BreakAudioBehavior.DUCK_VOLUME -> {
                val targetRatio = BreakAudioBehavior.sanitizeDuckVolumeRatio(prefs.breakDuckVolumeRatio)
                var affected = false
                if (audioPort.isMusicPlaying) {
                    fadeMusicGainTo(targetRatio)
                    didDuckMusicForBreak = true
                    affected = true
                }
                if (audioPort.isWhiteNoisePlaying) {
                    fadeWhiteNoiseGainTo(targetRatio)
                    didDuckWhiteNoiseForBreak = true
                    affected = true
                }
                if (affected) {
                    _events.tryEmit("休息时段 · 已自动压低音量")
                }
            }
            BreakAudioBehavior.PAUSE -> {
                var affected = false
                if (audioPort.isMusicPlaying) {
                    didPauseMusicForBreak = true
                    affected = true
                    fadeOutAndPauseMusic()
                }
                if (audioPort.isWhiteNoisePlaying) {
                    val snapshot = audioPort.captureWhiteNoiseSnapshot()?.sanitized()
                    if (snapshot != null) {
                        breakPausedWhiteNoiseSnapshot = snapshot
                        didPauseWhiteNoiseForBreak = true
                        affected = true
                        fadeOutAndPauseWhiteNoise()
                    }
                }
                if (affected) {
                    _events.tryEmit("休息时段 · 已自动暂停音频")
                }
            }
        }
    }

    private fun handleLeavingToIdle(previousPhase: ActivePhase, newMode: PomodoroMode) {
        // 若用户仅是暂停在休息阶段（仍在 Break 模式），保留休息联动状态；
        // 若用户重置/跳过回专注或正计时待机，平滑恢复被压低的增益，避免音量永久偏低。
        if (previousPhase == ActivePhase.BREAK && !newMode.isBreak) {
            if (didDuckMusicForBreak && !userOverrodeMusicDuringBreak) {
                fadeMusicGainTo(1f)
            }
            if (didDuckWhiteNoiseForBreak && !userOverrodeWhiteNoiseDuringBreak) {
                fadeWhiteNoiseGainTo(1f)
            }
            if (!didPauseMusicForBreak && !didPauseWhiteNoiseForBreak) {
                resetBreakTrackingFlags()
            } else {
                didDuckMusicForBreak = false
                didDuckWhiteNoiseForBreak = false
            }
        }
    }

    private fun resolveActivePhase(timerState: PomodoroTimerState): ActivePhase = when {
        !timerState.isRunning -> ActivePhase.IDLE
        timerState.mode.isBreak -> ActivePhase.BREAK
        else -> ActivePhase.FOCUS
    }

    private fun resetBreakTrackingFlags() {
        didDuckMusicForBreak = false
        didDuckWhiteNoiseForBreak = false
        didPauseMusicForBreak = false
        didPauseWhiteNoiseForBreak = false
        breakPausedWhiteNoiseSnapshot = null
        userOverrodeMusicDuringBreak = false
        userOverrodeWhiteNoiseDuringBreak = false
    }

    private fun fadeInMusicFromZero() {
        setMusicGainImmediate(0f)
        fadeMusicGainTo(1f)
    }

    private fun fadeMusicGainTo(target: Float, onComplete: (() -> Unit)? = null) {
        musicFadeJob?.cancel()
        val safeTarget = target.coerceIn(0f, 1f)
        val start = currentMusicGain
        if (fadeSteps <= 1 || fadeDurationMs <= 0L) {
            setMusicGainImmediate(safeTarget)
            onComplete?.invoke()
            return
        }
        musicFadeJob = scope.launch {
            val stepDelay = (fadeDurationMs / fadeSteps).coerceAtLeast(1L)
            for (step in 1..fadeSteps) {
                val t = step.toFloat() / fadeSteps.toFloat()
                val next = start + (safeTarget - start) * t
                setMusicGainImmediate(next)
                if (step < fadeSteps) {
                    delayFn(stepDelay)
                }
            }
            setMusicGainImmediate(safeTarget)
            onComplete?.invoke()
        }
    }

    private fun fadeOutAndPauseMusic() {
        fadeMusicGainTo(0f) {
            audioPort.pauseMusic()
            // 暂停后立即复位临时增益系数，避免用户下次手动点击播放时无声
            setMusicGainImmediate(1f)
        }
    }

    private fun fadeWhiteNoiseGainTo(target: Float, onComplete: (() -> Unit)? = null) {
        whiteNoiseFadeJob?.cancel()
        val safeTarget = target.coerceIn(0f, 1f)
        val start = currentWhiteNoiseGain
        if (fadeSteps <= 1 || fadeDurationMs <= 0L) {
            setWhiteNoiseGainImmediate(safeTarget)
            onComplete?.invoke()
            return
        }
        whiteNoiseFadeJob = scope.launch {
            val stepDelay = (fadeDurationMs / fadeSteps).coerceAtLeast(1L)
            for (step in 1..fadeSteps) {
                val t = step.toFloat() / fadeSteps.toFloat()
                val next = start + (safeTarget - start) * t
                setWhiteNoiseGainImmediate(next)
                if (step < fadeSteps) {
                    delayFn(stepDelay)
                }
            }
            setWhiteNoiseGainImmediate(safeTarget)
            onComplete?.invoke()
        }
    }

    private fun fadeOutAndPauseWhiteNoise() {
        fadeWhiteNoiseGainTo(0f) {
            audioPort.pauseWhiteNoise()
            setWhiteNoiseGainImmediate(1f)
        }
    }

    private fun setMusicGainImmediate(gain: Float) {
        val clamped = gain.coerceIn(0f, 1f)
        currentMusicGain = clamped
        audioPort.setMusicLinkageGain(clamped)
    }

    private fun setWhiteNoiseGainImmediate(gain: Float) {
        val clamped = gain.coerceIn(0f, 1f)
        currentWhiteNoiseGain = clamped
        audioPort.setWhiteNoiseLinkageGain(clamped)
    }

    companion object {
        const val DEFAULT_FADE_STEPS: Int = 12
        const val DEFAULT_FADE_DURATION_MS: Long = 600L
    }
}
