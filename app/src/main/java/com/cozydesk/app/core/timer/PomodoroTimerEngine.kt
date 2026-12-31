package com.cozydesk.app.core.timer

import android.content.Context
import android.os.SystemClock
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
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
 * 全局防漂移番茄钟与正计时状态机引擎（Application 级单例）。
 *
 * 计时精度保障：
 * - 倒计时模式（FOCUS / SHORT_BREAK / LONG_BREAK）：基于 `SystemClock.elapsedRealtime()`
 *   锁定 `targetEndElapsedMs`，即使切后台或锁屏休眠，唤醒后立即按真实时间差计算剩余秒数，绝不漂移。
 * - 正计时模式（STOPWATCH）：基于累计毫秒 + `elapsedRealtime()` 差值精准递增，支持随时“结束并记录”。
 */
class PomodoroTimerEngine internal constructor(
    private val preferencesFlow: Flow<UserPreferences>,
    private val saveDefaultMinutes: suspend (PomodoroMode, Int) -> Unit,
    private val recordFocusSession: suspend (taskId: Long?, mode: String, durationSeconds: Int) -> Unit,
    private val incrementTaskPomodoro: suspend (taskId: Long) -> Unit,
    private val playCompletionAlert: suspend (isBreakEnd: Boolean, enableSound: Boolean, enableVibration: Boolean) -> Unit,
    private val syncForegroundService: (shouldKeepRunning: Boolean) -> Unit,
    private val elapsedRealtimeProvider: () -> Long,
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val autoStartTickLoop: Boolean = true,
    private val onFocusRoundCompleted: (suspend () -> Unit)? = null
) {
    constructor(
        appContext: Context,
        preferencesRepository: UserPreferencesRepository,
        taskRepository: TaskRepository,
        focusSessionRepository: FocusSessionRepository,
        alertHelper: PomodoroAlertHelper,
        onFocusRoundCompleted: (suspend () -> Unit)? = null
    ) : this(
        preferencesFlow = preferencesRepository.preferencesFlow,
        saveDefaultMinutes = { mode, clamped ->
            when (mode) {
                PomodoroMode.FOCUS -> preferencesRepository.setFocusMinutes(clamped)
                PomodoroMode.SHORT_BREAK -> preferencesRepository.setShortBreakMinutes(clamped)
                PomodoroMode.LONG_BREAK -> preferencesRepository.setLongBreakMinutes(clamped)
                PomodoroMode.STOPWATCH -> Unit
            }
        },
        recordFocusSession = { taskId, mode, durationSeconds ->
            focusSessionRepository.recordSession(taskId, mode, durationSeconds)
        },
        incrementTaskPomodoro = { taskId ->
            taskRepository.incrementCompletedPomodoros(taskId)
        },
        playCompletionAlert = { isBreakEnd, enableSound, enableVibration ->
            alertHelper.playCompletionFeedback(isBreakEnd, enableSound, enableVibration)
        },
        syncForegroundService = { keepRunning ->
            if (keepRunning) {
                PomodoroForegroundService.startOrSync(appContext)
            } else {
                PomodoroForegroundService.stop(appContext)
            }
        },
        elapsedRealtimeProvider = { SystemClock.elapsedRealtime() },
        onFocusRoundCompleted = onFocusRoundCompleted
    )

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private var latestPreferences = UserPreferences()
    private var hasCustomDurationOverride = false

    // 倒计时防漂移基准
    private var remainingMs: Long = 25 * 60 * 1_000L
    private var targetEndElapsedMs: Long = 0L

    // 正计时防漂移基准
    private var stopwatchAccumulatedMs: Long = 0L
    private var stopwatchStartElapsedMs: Long = 0L

    private var tickJob: Job? = null

    private val _state = MutableStateFlow(
        PomodoroTimerState(
            mode = PomodoroMode.FOCUS,
            isRunning = false,
            totalSeconds = 25 * 60,
            displaySeconds = 25 * 60
        )
    )
    val state: StateFlow<PomodoroTimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        // 响应 DataStore 偏好变化（例如在设置里修改默认番茄/休息时长）
        scope.launch {
            preferencesFlow.collect { prefs ->
                val previous = latestPreferences
                latestPreferences = prefs
                syncIdleDurationIfConfigChanged(previous, prefs)
            }
        }
    }

    fun setActiveTask(taskId: Long?, taskTitle: String?) {
        _state.update {
            it.copy(
                activeTaskId = taskId,
                activeTaskTitle = taskTitle
            )
        }
    }

    fun selectMode(mode: PomodoroMode) {
        if (_state.value.mode == mode && !_state.value.isRunning) return
        stopTickAndService()
        hasCustomDurationOverride = false

        when (mode) {
            PomodoroMode.STOPWATCH -> {
                stopwatchAccumulatedMs = 0L
                stopwatchStartElapsedMs = 0L
                _state.update {
                    it.copy(
                        mode = mode,
                        isRunning = false,
                        totalSeconds = 0,
                        displaySeconds = 0
                    )
                }
            }
            else -> {
                val seconds = configuredSecondsFor(mode, latestPreferences)
                remainingMs = seconds * 1_000L
                _state.update {
                    it.copy(
                        mode = mode,
                        isRunning = false,
                        totalSeconds = seconds,
                        displaySeconds = seconds
                    )
                }
            }
        }
    }

    fun toggleStartPause() {
        if (_state.value.isRunning) pause() else start()
    }

    fun start() {
        val current = _state.value
        if (current.isRunning) return

        val now = elapsedRealtimeProvider()
        if (current.mode == PomodoroMode.STOPWATCH) {
            stopwatchStartElapsedMs = now
        } else {
            if (remainingMs <= 0L) {
                val freshSec = current.totalSeconds.coerceAtLeast(60)
                remainingMs = freshSec * 1_000L
            }
            targetEndElapsedMs = now + remainingMs
        }

        _state.update { it.copy(isRunning = true) }
        syncForegroundService(true)
        if (autoStartTickLoop) {
            startTickLoop()
        }
    }

    fun pause() {
        val current = _state.value
        if (!current.isRunning) return

        val now = elapsedRealtimeProvider()
        if (current.mode == PomodoroMode.STOPWATCH) {
            stopwatchAccumulatedMs += (now - stopwatchStartElapsedMs).coerceAtLeast(0L)
            stopwatchStartElapsedMs = 0L
            val sec = (stopwatchAccumulatedMs / 1_000L).toInt()
            _state.update { it.copy(isRunning = false, displaySeconds = sec) }
        } else {
            remainingMs = (targetEndElapsedMs - now).coerceAtLeast(0L)
            val sec = ceil(remainingMs / 1_000.0).toInt()
            _state.update { it.copy(isRunning = false, displaySeconds = sec) }
        }

        tickJob?.cancel()
        tickJob = null
        // 暂停时保留通知栏“继续/重置”操作，直到用户重置或切换模式
        syncForegroundService(true)
    }

    fun reset() {
        val current = _state.value
        stopTickAndService()

        if (current.mode == PomodoroMode.STOPWATCH) {
            stopwatchAccumulatedMs = 0L
            stopwatchStartElapsedMs = 0L
            _state.update {
                it.copy(
                    isRunning = false,
                    totalSeconds = 0,
                    displaySeconds = 0
                )
            }
        } else {
            val resetSeconds = if (hasCustomDurationOverride) {
                current.totalSeconds
            } else {
                configuredSecondsFor(current.mode, latestPreferences)
            }
            remainingMs = resetSeconds * 1_000L
            _state.update {
                it.copy(
                    isRunning = false,
                    totalSeconds = resetSeconds,
                    displaySeconds = resetSeconds
                )
            }
        }
    }

    /**
     * 跳过当前倒计时阶段，平滑切换到下一节律（不写入未完成的专注记录）。
     */
    fun skipPhase() {
        val current = _state.value
        when (current.mode) {
            PomodoroMode.FOCUS -> {
                val nextMode = if (current.completedFocusInCycle >= 3) {
                    PomodoroMode.LONG_BREAK
                } else {
                    PomodoroMode.SHORT_BREAK
                }
                selectMode(nextMode)
            }
            PomodoroMode.SHORT_BREAK, PomodoroMode.LONG_BREAK -> {
                selectMode(PomodoroMode.FOCUS)
            }
            PomodoroMode.STOPWATCH -> {
                reset()
            }
        }
    }

    /**
     * 正计时模式下手动“结束并记录”，将本次实际专注秒数写入 Room 并同步今日统计。
     */
    fun finishStopwatchAndRecord() {
        val current = _state.value
        if (current.mode != PomodoroMode.STOPWATCH) return

        val elapsedMs = if (current.isRunning) {
            stopwatchAccumulatedMs + (elapsedRealtimeProvider() - stopwatchStartElapsedMs).coerceAtLeast(0L)
        } else {
            stopwatchAccumulatedMs
        }
        val elapsedSeconds = (elapsedMs / 1_000L).toInt()
        if (elapsedSeconds <= 0) return

        val boundTaskId = current.activeTaskId
        val boundTaskTitle = current.activeTaskTitle

        stopTickAndService()
        stopwatchAccumulatedMs = 0L
        stopwatchStartElapsedMs = 0L
        _state.update {
            it.copy(
                isRunning = false,
                totalSeconds = 0,
                displaySeconds = 0
            )
        }

        scope.launch {
            recordFocusSession(
                boundTaskId,
                PomodoroMode.STOPWATCH.name,
                elapsedSeconds
            )
            // 若正计时满 25 分钟且绑定了任务，也为其累加 1 个番茄（或仅记时长，保持直观）
            if (boundTaskId != null && elapsedSeconds >= latestPreferences.focusMinutes * 60) {
                incrementTaskPomodoro(boundTaskId)
            }
            val durationText = formatFriendlyDuration(elapsedSeconds)
            val suffix = if (boundTaskTitle != null) "（$boundTaskTitle）" else ""
            _events.tryEmit("已记录正计时专注 $durationText$suffix")
        }
    }

    /**
     * 在卡片内快捷修改本次倒计时时长（可选同时保存为默认时长）。
     */
    fun setCustomDurationMinutes(minutes: Int, saveAsDefault: Boolean) {
        val current = _state.value
        if (current.mode == PomodoroMode.STOPWATCH) return

        val clamped = when (current.mode) {
            PomodoroMode.FOCUS -> minutes.coerceIn(1, 180)
            PomodoroMode.SHORT_BREAK -> minutes.coerceIn(1, 60)
            PomodoroMode.LONG_BREAK -> minutes.coerceIn(1, 90)
            PomodoroMode.STOPWATCH -> return
        }

        stopTickAndService()
        hasCustomDurationOverride = !saveAsDefault
        val seconds = clamped * 60
        remainingMs = seconds * 1_000L

        _state.update {
            it.copy(
                isRunning = false,
                totalSeconds = seconds,
                displaySeconds = seconds
            )
        }

        if (saveAsDefault) {
            scope.launch {
                saveDefaultMinutes(current.mode, clamped)
            }
        }
    }

    internal fun evaluateTickAtCurrentClock(): Boolean {
        val current = _state.value
        if (!current.isRunning) return false
        val now = elapsedRealtimeProvider()

        if (current.mode == PomodoroMode.STOPWATCH) {
            val elapsedMs = stopwatchAccumulatedMs + (now - stopwatchStartElapsedMs).coerceAtLeast(0L)
            val elapsedSec = (elapsedMs / 1_000L).toInt()
            if (elapsedSec != current.displaySeconds) {
                _state.update { it.copy(displaySeconds = elapsedSec) }
            }
            return false
        } else {
            val rem = (targetEndElapsedMs - now).coerceAtLeast(0L)
            remainingMs = rem
            val remSec = ceil(rem / 1_000.0).toInt()
            if (remSec != current.displaySeconds) {
                _state.update { it.copy(displaySeconds = remSec) }
            }
            if (rem <= 0L) {
                handleCountdownCompleted()
                return true
            }
            return false
        }
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive && _state.value.isRunning) {
                if (evaluateTickAtCurrentClock()) {
                    break
                }
                delay(250L)
            }
        }
    }

    private fun handleCountdownCompleted() {
        val completed = _state.value
        val completedMode = completed.mode
        val completedSeconds = completed.totalSeconds
        val boundTaskId = completed.activeTaskId
        val boundTaskTitle = completed.activeTaskTitle

        stopTickAndService()
        hasCustomDurationOverride = false

        val nextCycleCount = when (completedMode) {
            PomodoroMode.FOCUS -> (completed.completedFocusInCycle + 1) % 4
            PomodoroMode.LONG_BREAK -> 0
            else -> completed.completedFocusInCycle
        }

        val nextMode = when (completedMode) {
            PomodoroMode.FOCUS -> if (nextCycleCount == 0) PomodoroMode.LONG_BREAK else PomodoroMode.SHORT_BREAK
            PomodoroMode.SHORT_BREAK, PomodoroMode.LONG_BREAK -> PomodoroMode.FOCUS
            PomodoroMode.STOPWATCH -> PomodoroMode.STOPWATCH
        }

        val nextSeconds = configuredSecondsFor(nextMode, latestPreferences)
        remainingMs = nextSeconds * 1_000L

        val shouldAutoStartNext = when {
            completedMode == PomodoroMode.FOCUS && nextMode.isBreak ->
                latestPreferences.autoStartBreakAfterFocus
            completedMode.isBreak && nextMode == PomodoroMode.FOCUS ->
                latestPreferences.autoStartNextFocusAfterBreak
            else -> false
        }

        _state.update {
            it.copy(
                mode = nextMode,
                isRunning = false,
                totalSeconds = nextSeconds,
                displaySeconds = nextSeconds,
                completedFocusInCycle = nextCycleCount,
                completionPulseId = it.completionPulseId + 1L
            )
        }

        if (shouldAutoStartNext) {
            start()
        }

        scope.launch {
            // 1. 柔和声音 + 双脉冲震动反馈
            playCompletionAlert(
                completedMode.isBreak,
                latestPreferences.enableSoundAlert,
                latestPreferences.enableVibration
            )

            // 2. 专注完成：写入 focus_sessions 并为绑定任务累加番茄数
            if (completedMode == PomodoroMode.FOCUS) {
                recordFocusSession(
                    boundTaskId,
                    PomodoroMode.FOCUS.name,
                    completedSeconds
                )
                if (boundTaskId != null) {
                    incrementTaskPomodoro(boundTaskId)
                }
                val mins = (completedSeconds / 60).coerceAtLeast(1)
                val taskHint = if (boundTaskTitle != null) " ·「$boundTaskTitle」+1 🍅" else ""
                val autoSuffix = if (shouldAutoStartNext) "，已自动开始休息" else ""
                _events.tryEmit("专注完成！已记录 $mins 分钟$taskHint$autoSuffix")
                onFocusRoundCompleted?.let { callback ->
                    runCatching { callback() }
                }
            } else {
                val msg = if (shouldAutoStartNext) {
                    "休息结束，已自动开始下一轮专注"
                } else {
                    "休息结束，准备好开始下一轮专注啦"
                }
                _events.tryEmit(msg)
            }
        }
    }

    private fun syncIdleDurationIfConfigChanged(
        previous: UserPreferences,
        current: UserPreferences
    ) {
        val stateNow = _state.value
        if (stateNow.isRunning || stateNow.mode == PomodoroMode.STOPWATCH || hasCustomDurationOverride) {
            return
        }

        val wasAtFullDuration = stateNow.displaySeconds == stateNow.totalSeconds
        val durationChanged = when (stateNow.mode) {
            PomodoroMode.FOCUS -> previous.focusMinutes != current.focusMinutes
            PomodoroMode.SHORT_BREAK -> previous.shortBreakMinutes != current.shortBreakMinutes
            PomodoroMode.LONG_BREAK -> previous.longBreakMinutes != current.longBreakMinutes
            PomodoroMode.STOPWATCH -> false
        }

        if (wasAtFullDuration && (durationChanged || stateNow.totalSeconds == 25 * 60)) {
            val updatedSec = configuredSecondsFor(stateNow.mode, current)
            if (updatedSec != stateNow.totalSeconds) {
                remainingMs = updatedSec * 1_000L
                _state.update {
                    it.copy(
                        totalSeconds = updatedSec,
                        displaySeconds = updatedSec
                    )
                }
            }
        }
    }

    private fun stopTickAndService() {
        tickJob?.cancel()
        tickJob = null
        syncForegroundService(false)
    }

    private fun configuredSecondsFor(mode: PomodoroMode, prefs: UserPreferences): Int = when (mode) {
        PomodoroMode.FOCUS -> prefs.focusMinutes * 60
        PomodoroMode.SHORT_BREAK -> prefs.shortBreakMinutes * 60
        PomodoroMode.LONG_BREAK -> prefs.longBreakMinutes * 60
        PomodoroMode.STOPWATCH -> 0
    }

    private fun formatFriendlyDuration(seconds: Int): String {
        val mins = seconds / 60
        val remSec = seconds % 60
        return when {
            mins > 0 && remSec > 0 -> "${mins}分${remSec}秒"
            mins > 0 -> "${mins}分钟"
            else -> "${remSec}秒"
        }
    }
}
