package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.model.BreakAudioBehavior
import com.cozydesk.app.domain.model.PomodoroMode
import com.cozydesk.app.domain.model.PomodoroTimerState
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSleepTimerEngineTest {

    private class FakeSleepAudioPort : SleepTimerAudioPort {
        var musicBaseVolume: Float = 0.8f
        var whiteNoiseBaseVolume: Float = 0.7f
        var currentMusicFade: Float = 1f
        var currentWhiteNoiseFade: Float = 1f
        var stopMusicCalls: Int = 0
        var stopWhiteNoiseCalls: Int = 0
        val musicMultipliers = mutableListOf<Float>()
        val whiteNoiseMultipliers = mutableListOf<Float>()

        override fun setMusicFadeMultiplier(multiplier: Float) {
            currentMusicFade = multiplier
            musicMultipliers += multiplier
        }

        override fun setWhiteNoiseFadeMultiplier(multiplier: Float) {
            currentWhiteNoiseFade = multiplier
            whiteNoiseMultipliers += multiplier
        }

        override fun stopMusic() {
            stopMusicCalls++
        }

        override fun stopWhiteNoise() {
            stopWhiteNoiseCalls++
        }
    }

    @Test
    fun countdown_usesElapsedRealtimeClampsBoundsAndRunsThreeSecondFadeWithoutChangingBaseVolume() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                var nowMs = 5_000L
                val audioPort = FakeSleepAudioPort()
                val expiredScopes = mutableListOf<SleepTimerScope>()
                val engine = AudioSleepTimerEngine(
                    scope = scope,
                    audioPort = audioPort,
                    elapsedRealtimeProvider = { nowMs },
                    delayFn = {},
                    autoStartLoop = false,
                    onTimerExpired = { expiredScopes += it }
                )

                // 上下界钳位：0 -> 1 分钟，999 -> 240 分钟
                engine.start(minutes = 0, timerScope = SleepTimerScope.ALL)
                assertEquals(60_000L, engine.state.value.remainingMs)
                assertEquals("01:00", engine.state.value.formattedRemaining)

                engine.start(minutes = 999, timerScope = SleepTimerScope.ALL)
                assertEquals(240 * 60_000L, engine.state.value.remainingMs)

                // 正常 15 分钟定时，模拟锁屏跳变至最后 1500ms（进入 3 秒淡出区）
                engine.start(minutes = 15, timerScope = SleepTimerScope.ALL)
                nowMs += 15 * 60_000L - 1_500L
                assertFalse(engine.evaluateTickAtCurrentClock())
                assertTrue(engine.state.value.isFadingOut)
                assertEquals(0.5f, audioPort.currentMusicFade, 0.01f)
                assertEquals(0.5f, audioPort.currentWhiteNoiseFade, 0.01f)
                assertEquals(0.5f, engine.state.value.currentFadeMultiplier, 0.01f)
                // 用户基础音量滑块值绝对未被改动
                assertEquals(0.8f, audioPort.musicBaseVolume, 0.0001f)
                assertEquals(0.7f, audioPort.whiteNoiseBaseVolume, 0.0001f)

                // 推进到期：停止全部目标音频，并将临时淡出系数复位为 1f
                nowMs += 1_500L
                assertTrue(engine.evaluateTickAtCurrentClock())
                assertFalse(engine.state.value.isRunning)
                assertEquals(1, audioPort.stopMusicCalls)
                assertEquals(1, audioPort.stopWhiteNoiseCalls)
                assertEquals(listOf(SleepTimerScope.ALL), expiredScopes)
                assertEquals(1f, audioPort.currentMusicFade, 0.0001f)
                assertEquals(1f, audioPort.currentWhiteNoiseFade, 0.0001f)
                assertEquals(0.8f, audioPort.musicBaseVolume, 0.0001f)
                assertEquals(0.7f, audioPort.whiteNoiseBaseVolume, 0.0001f)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun scopes_targetOnlySelectedAudio() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var nowMs = 0L
            val audioPort = FakeSleepAudioPort()
            val engine = AudioSleepTimerEngine(
                scope = scope,
                audioPort = audioPort,
                elapsedRealtimeProvider = { nowMs },
                delayFn = {},
                autoStartLoop = false
            )

            // 1. 只淡出白噪音
            engine.start(minutes = 1, timerScope = SleepTimerScope.WHITE_NOISE_ONLY)
            nowMs += 60_000L - 1_000L
            audioPort.musicMultipliers.clear()
            audioPort.whiteNoiseMultipliers.clear()
            engine.evaluateTickAtCurrentClock()
            assertTrue(audioPort.musicMultipliers.isEmpty())
            assertTrue(audioPort.whiteNoiseMultipliers.isNotEmpty())
            nowMs += 1_000L
            engine.evaluateTickAtCurrentClock()
            assertEquals(0, audioPort.stopMusicCalls)
            assertEquals(1, audioPort.stopWhiteNoiseCalls)

            // 2. 只淡出音乐
            engine.start(minutes = 1, timerScope = SleepTimerScope.MUSIC_ONLY)
            nowMs += 60_000L - 1_000L
            audioPort.musicMultipliers.clear()
            audioPort.whiteNoiseMultipliers.clear()
            engine.evaluateTickAtCurrentClock()
            assertTrue(audioPort.musicMultipliers.isNotEmpty())
            assertTrue(audioPort.whiteNoiseMultipliers.isEmpty())
            nowMs += 1_000L
            engine.evaluateTickAtCurrentClock()
            assertEquals(1, audioPort.stopMusicCalls)
            assertEquals(1, audioPort.stopWhiteNoiseCalls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun extendAndCancel_restoreFadeMultiplierSmoothlyToFull() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var nowMs = 1_000L
            val audioPort = FakeSleepAudioPort()
            val engine = AudioSleepTimerEngine(
                scope = scope,
                audioPort = audioPort,
                elapsedRealtimeProvider = { nowMs },
                delayFn = {},
                cancelRestoreSteps = 4,
                cancelRestoreDurationMs = 40L,
                autoStartLoop = false
            )

            // 进入 3 秒淡出区后点击「延长 +15 分钟」
            engine.start(minutes = 15, timerScope = SleepTimerScope.ALL)
            nowMs += 15 * 60_000L - 1_000L
            engine.evaluateTickAtCurrentClock()
            assertTrue(engine.state.value.isFadingOut)

            audioPort.musicMultipliers.clear()
            engine.extendByMinutes(15)
            assertTrue(engine.state.value.isRunning)
            assertFalse(engine.state.value.isFadingOut)
            assertEquals(15 * 60_000L + 1_000L, engine.state.value.remainingMs)
            assertEquals(1f, audioPort.currentMusicFade, 0.0001f)
            assertTrue("Extend should ramp smoothly back up to 1f", audioPort.musicMultipliers.size >= 2)

            // 再次进入淡出区后点击「取消定时」
            nowMs += 15 * 60_000L
            engine.evaluateTickAtCurrentClock()
            assertTrue(engine.state.value.isFadingOut)
            audioPort.musicMultipliers.clear()
            engine.cancel()
            assertFalse(engine.state.value.isRunning)
            assertEquals(0, audioPort.stopMusicCalls)
            assertEquals(0, audioPort.stopWhiteNoiseCalls)
            assertEquals(1f, audioPort.currentMusicFade, 0.0001f)
            assertEquals(1f, audioPort.currentWhiteNoiseFade, 0.0001f)
            assertTrue("Cancel during fade should ramp smoothly back to 1f", audioPort.musicMultipliers.size >= 2)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun sleepTimerExpiry_takesPriorityOverPomodoroAudioLinkage() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var nowMs = 0L
            val sleepPort = FakeSleepAudioPort()
            var musicPlaying = true
            var whiteNoisePlaying = true
            var resumeMusicCalls = 0
            var restoreWhiteNoiseCalls = 0
            val savedSnapshot = WhiteNoiseSnapshot(
                enabledIds = setOf(WhiteNoiseId.RAIN.id),
                volumes = mapOf(WhiteNoiseId.RAIN.id to 0.6f),
                masterVolume = 0.7f
            )
            val linkage = PomodoroAudioLinkageController(
                scope = scope,
                delayFn = {},
                fadeSteps = 4,
                audioPort = object : PomodoroLinkageAudioPort {
                    override val isMusicPlaying: Boolean get() = musicPlaying
                    override val hasActiveMusicQueue: Boolean get() = true
                    override val isWhiteNoisePlaying: Boolean get() = whiteNoisePlaying
                    override fun captureWhiteNoiseSnapshot(): WhiteNoiseSnapshot = savedSnapshot
                    override fun getFallbackWhiteNoiseSnapshot(): WhiteNoiseSnapshot = savedSnapshot
                    override fun resumeMusic() {
                        musicPlaying = true
                        resumeMusicCalls++
                    }
                    override fun pauseMusic() {
                        musicPlaying = false
                    }
                    override fun setMusicLinkageGain(multiplier: Float) = Unit
                    override fun restoreWhiteNoiseFromSnapshot(snapshot: WhiteNoiseSnapshot) {
                        whiteNoisePlaying = true
                        restoreWhiteNoiseCalls++
                    }
                    override fun pauseWhiteNoise() {
                        whiteNoisePlaying = false
                    }
                    override fun setWhiteNoiseLinkageGain(multiplier: Float) = Unit
                }
            )
            val sleepTimer = AudioSleepTimerEngine(
                scope = scope,
                audioPort = sleepPort,
                elapsedRealtimeProvider = { nowMs },
                delayFn = {},
                autoStartLoop = false,
                onTimerExpired = linkage::onSleepTimerExpired
            )

            val prefs = UserPreferences(
                autoStartWhiteNoiseOnFocus = true,
                autoResumeMusicOnFocus = true,
                breakAudioBehavior = BreakAudioBehavior.PAUSE
            )

            // 专注中开启休息（暂停），此时定时淡出到期（ALL）
            linkage.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            linkage.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), prefs)
            assertFalse(musicPlaying)
            assertFalse(whiteNoisePlaying)

            sleepTimer.start(minutes = 1, timerScope = SleepTimerScope.ALL)
            nowMs += 60_000L
            sleepTimer.evaluateTickAtCurrentClock()
            assertEquals(1, sleepPort.stopMusicCalls)
            assertEquals(1, sleepPort.stopWhiteNoiseCalls)

            // 休息结束回到专注时，因定时淡出已到期，番茄钟联动绝不能把音频重新拉起！
            val events = mutableListOf<String>()
            val job = linkage.events.onEach { events += it }.launchIn(scope)
            linkage.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            assertEquals(0, resumeMusicCalls)
            assertEquals(0, restoreWhiteNoiseCalls)
            assertTrue(events.isEmpty())

            // 用户后续手动重新播放后，限制解除
            linkage.onUserManualMusicPlaybackAction()
            linkage.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), prefs)
            job.cancel()
        } finally {
            scope.cancel()
        }
    }
}
