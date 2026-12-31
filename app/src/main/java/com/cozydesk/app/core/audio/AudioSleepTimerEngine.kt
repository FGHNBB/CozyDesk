package com.cozydesk.app.core.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * 纯音频定时淡出作用范围（PRD #9）。
 */
enum class SleepTimerScope(
    val label: String,
    val shortLabel: String
) {
    ALL("全部淡出", "全部"),
    WHITE_NOISE_ONLY("只淡出白噪音", "白噪音"),
    MUSIC_ONLY("只淡出音乐", "音乐");

    val targetsMusic: Boolean
        get() = this == ALL || this == MUSIC_ONLY

    val targetsWhiteNoise: Boolean
        get() = this == ALL || this == WHITE_NOISE_ONLY
}

/**
 * 定时淡出引擎对外暴露的实时状态。
 */
data class SleepTimerState(
    val isRunning: Boolean = false,
    val scope: SleepTimerScope = SleepTimerScope.ALL,
    val totalDurationMs: Long = 0L,
    val remainingMs: Long = 0L,
    val isFadingOut: Boolean = false,
    val currentFadeMultiplier: Float = 1f
) {
    val remainingSeconds: Int
        get() = if (!isRunning || remainingMs <= 0L) 0 else ceil(remainingMs / 1_000.0).toInt()

    val formattedRemaining: String
        get() {
            val safe = remainingSeconds.coerceAtLeast(0)
            val hours = safe / 3600
            val minutes = (safe % 3600) / 60
            val seconds = safe % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%02d:%02d".format(minutes, seconds)
            }
        }
}

/**
 * 定时淡出引擎音频控制端口（零 Android 依赖）。
 * 严禁修改用户保存的音量滑块值；淡出仅通过临时增益系数实现。
 */
interface SleepTimerAudioPort {
    fun setMusicFadeMultiplier(multiplier: Float)
    fun setWhiteNoiseFadeMultiplier(multiplier: Float)
    fun stopMusic()
    fun stopWhiteNoise()
}

/**
 * 纯 Kotlin 纯音频定时淡出引擎（PRD #9）：
 * - 基于 `elapsedRealtime` 锚定 `targetEndElapsedMs`，熄屏/切页均不漂移；
 * - 结束前最后 3 秒施加平滑临时增益淡出（0..1），**绝不修改用户音量滑块值**；
 * - 到时停止目标音频后立即将临时增益系数复位为 `1f`，保证下次手动开启恢复原音量；
 * - 支持运行中「延长 +15 分钟」与「取消定时（平滑恢复 1f）」。
 */
class AudioSleepTimerEngine(
    private val scope: CoroutineScope,
    private val audioPort: SleepTimerAudioPort,
    private val elapsedRealtimeProvider: () -> Long,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val tickIntervalMs: Long = DEFAULT_TICK_INTERVAL_MS,
    private val fadeOutDurationMs: Long = FADE_OUT_DURATION_MS,
    private val cancelRestoreDurationMs: Long = CANCEL_RESTORE_DURATION_MS,
    private val cancelRestoreSteps: Int = CANCEL_RESTORE_STEPS,
    private val onTimerExpired: (SleepTimerScope) -> Unit = {},
    private val autoStartLoop: Boolean = true
) {
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var targetEndElapsedMs: Long = 0L
    private var tickJob: Job? = null
    private var restoreJob: Job? = null

    fun start(
        minutes: Int,
        timerScope: SleepTimerScope = _state.value.scope
    ) {
        val clampedMinutes = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        val durationMs = clampedMinutes * 60_000L

        val previousScope = _state.value.scope
        cancelJobs()
        if (previousScope != timerScope || _state.value.currentFadeMultiplier < 1f) {
            restoreMultipliersImmediately(previousScope)
        }

        targetEndElapsedMs = elapsedRealtimeProvider() + durationMs
        _state.value = SleepTimerState(
            isRunning = true,
            scope = timerScope,
            totalDurationMs = durationMs,
            remainingMs = durationMs,
            isFadingOut = false,
            currentFadeMultiplier = 1f
        )
        _events.tryEmit("已开启定时淡出：${clampedMinutes} 分钟（${timerScope.label}）")

        if (autoStartLoop) {
            startTickLoop()
        }
    }

    fun updateScope(newScope: SleepTimerScope) {
        val current = _state.value
        if (current.scope == newScope) return
        if (!current.isRunning) {
            _state.update { it.copy(scope = newScope) }
            return
        }

        val currentMultiplier = current.currentFadeMultiplier
        // 移出作用范围的音频立即恢复为 1f；新纳入范围的音频同步当前淡出系数
        if (current.scope.targetsMusic && !newScope.targetsMusic) {
            audioPort.setMusicFadeMultiplier(1f)
        } else if (!current.scope.targetsMusic && newScope.targetsMusic) {
            audioPort.setMusicFadeMultiplier(currentMultiplier)
        }

        if (current.scope.targetsWhiteNoise && !newScope.targetsWhiteNoise) {
            audioPort.setWhiteNoiseFadeMultiplier(1f)
        } else if (!current.scope.targetsWhiteNoise && newScope.targetsWhiteNoise) {
            audioPort.setWhiteNoiseFadeMultiplier(currentMultiplier)
        }

        _state.update { it.copy(scope = newScope) }
    }

    fun extendByMinutes(extraMinutes: Int = EXTEND_MINUTES) {
        val current = _state.value
        if (!current.isRunning) return
        val safeExtra = extraMinutes.coerceAtLeast(1)
        val now = elapsedRealtimeProvider()
        val currentRemaining = (targetEndElapsedMs - now).coerceAtLeast(0L)
        val maxDurationMs = MAX_MINUTES * 60_000L
        val nextRemaining = (currentRemaining + safeExtra * 60_000L).coerceAtMost(maxDurationMs)
        targetEndElapsedMs = now + nextRemaining

        val previousMultiplier = current.currentFadeMultiplier
        val nextTotal = (current.totalDurationMs + safeExtra * 60_000L).coerceAtMost(maxDurationMs)
        val stillFading = nextRemaining <= fadeOutDurationMs

        _state.update {
            it.copy(
                totalDurationMs = nextTotal,
                remainingMs = nextRemaining,
                isFadingOut = stillFading,
                currentFadeMultiplier = if (stillFading) it.currentFadeMultiplier else 1f
            )
        }

        if (!stillFading && previousMultiplier < 1f) {
            smoothlyRestoreMultipliers(current.scope, fromMultiplier = previousMultiplier)
        }
        _events.tryEmit("定时淡出已延长 +${safeExtra} 分钟")
    }

    fun cancel() {
        val current = _state.value
        if (!current.isRunning) {
            cancelJobs()
            restoreMultipliersImmediately(current.scope)
            return
        }

        val previousScope = current.scope
        val previousMultiplier = current.currentFadeMultiplier
        cancelJobs()
        _state.value = SleepTimerState(
            isRunning = false,
            scope = previousScope,
            totalDurationMs = 0L,
            remainingMs = 0L,
            isFadingOut = false,
            currentFadeMultiplier = 1f
        )

        if (previousMultiplier < 0.999f) {
            smoothlyRestoreMultipliers(previousScope, fromMultiplier = previousMultiplier)
        } else {
            restoreMultipliersImmediately(previousScope)
        }
        _events.tryEmit("已取消定时淡出")
    }

    fun clear() {
        cancelJobs()
        restoreMultipliersImmediately(SleepTimerScope.ALL)
    }

    /**
     * 基于当前 `elapsedRealtime` 推进一次状态与淡出计算。
     * @return true 表示本轮定时已到期并完成停止操作。
     */
    fun evaluateTickAtCurrentClock(): Boolean {
        val current = _state.value
        if (!current.isRunning) return false

        val now = elapsedRealtimeProvider()
        val remaining = (targetEndElapsedMs - now).coerceAtLeast(0L)

        if (remaining <= 0L) {
            handleExpired(current.scope)
            return true
        }

        if (remaining <= fadeOutDurationMs) {
            val multiplier = (remaining.toFloat() / fadeOutDurationMs.toFloat()).coerceIn(0f, 1f)
            applyMultiplier(current.scope, multiplier)
            _state.update {
                it.copy(
                    remainingMs = remaining,
                    isFadingOut = true,
                    currentFadeMultiplier = multiplier
                )
            }
        } else {
            if (current.isFadingOut || current.currentFadeMultiplier < 0.999f) {
                applyMultiplier(current.scope, 1f)
            }
            if (remaining != current.remainingMs || current.isFadingOut) {
                _state.update {
                    it.copy(
                        remainingMs = remaining,
                        isFadingOut = false,
                        currentFadeMultiplier = 1f
                    )
                }
            }
        }
        return false
    }

    private fun handleExpired(expiredScope: SleepTimerScope) {
        tickJob?.cancel()
        tickJob = null
        restoreJob?.cancel()
        restoreJob = null

        // 1. 先归零目标临时增益，再停止目标音频
        applyMultiplier(expiredScope, 0f)
        if (expiredScope.targetsMusic) {
            audioPort.stopMusic()
        }
        if (expiredScope.targetsWhiteNoise) {
            audioPort.stopWhiteNoise()
        }

        // 2. 停止后立即复位临时增益系数，确保用户下次手动开启仍保持原滑块音量
        restoreMultipliersImmediately(expiredScope)

        _state.value = SleepTimerState(
            isRunning = false,
            scope = expiredScope,
            totalDurationMs = 0L,
            remainingMs = 0L,
            isFadingOut = false,
            currentFadeMultiplier = 1f
        )

        // 3. 通知联动控制器：定时淡出优先级高于番茄钟音频联动
        onTimerExpired(expiredScope)
        _events.tryEmit("定时淡出已结束（${expiredScope.label}）")
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive && _state.value.isRunning) {
                if (evaluateTickAtCurrentClock()) {
                    break
                }
                delayFn(tickIntervalMs)
            }
        }
    }

    private fun applyMultiplier(targetScope: SleepTimerScope, multiplier: Float) {
        val clamped = multiplier.coerceIn(0f, 1f)
        if (targetScope.targetsMusic) {
            audioPort.setMusicFadeMultiplier(clamped)
        }
        if (targetScope.targetsWhiteNoise) {
            audioPort.setWhiteNoiseFadeMultiplier(clamped)
        }
    }

    private fun restoreMultipliersImmediately(targetScope: SleepTimerScope) {
        if (targetScope.targetsMusic) {
            audioPort.setMusicFadeMultiplier(1f)
        }
        if (targetScope.targetsWhiteNoise) {
            audioPort.setWhiteNoiseFadeMultiplier(1f)
        }
    }

    private fun smoothlyRestoreMultipliers(
        targetScope: SleepTimerScope,
        fromMultiplier: Float
    ) {
        restoreJob?.cancel()
        val start = fromMultiplier.coerceIn(0f, 1f)
        if (cancelRestoreSteps <= 1 || cancelRestoreDurationMs <= 0L) {
            restoreMultipliersImmediately(targetScope)
            return
        }
        restoreJob = scope.launch {
            val stepDelay = (cancelRestoreDurationMs / cancelRestoreSteps).coerceAtLeast(1L)
            for (step in 1..cancelRestoreSteps) {
                val t = step.toFloat() / cancelRestoreSteps.toFloat()
                val value = start + (1f - start) * t
                applyMultiplier(targetScope, value)
                if (step < cancelRestoreSteps) {
                    delayFn(stepDelay)
                }
            }
            restoreMultipliersImmediately(targetScope)
        }
    }

    private fun cancelJobs() {
        tickJob?.cancel()
        tickJob = null
        restoreJob?.cancel()
        restoreJob = null
    }

    companion object {
        val PRESET_MINUTES: List<Int> = listOf(15, 30, 45, 60)
        const val MIN_MINUTES: Int = 1
        const val MAX_MINUTES: Int = 240
        const val EXTEND_MINUTES: Int = 15
        const val FADE_OUT_DURATION_MS: Long = 3_000L
        const val DEFAULT_TICK_INTERVAL_MS: Long = 200L
        const val CANCEL_RESTORE_DURATION_MS: Long = 400L
        const val CANCEL_RESTORE_STEPS: Int = 8
    }
}
