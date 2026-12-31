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

class PomodoroAudioLinkageControllerTest {

    private class FakeLinkageAudioPort(
        override var isMusicPlaying: Boolean = false,
        override var hasActiveMusicQueue: Boolean = true,
        override var isWhiteNoisePlaying: Boolean = false,
        var fallbackSnapshot: WhiteNoiseSnapshot? = WhiteNoiseSnapshot(
            enabledIds = setOf(WhiteNoiseId.RAIN.id),
            volumes = mapOf(WhiteNoiseId.RAIN.id to 0.55f),
            masterVolume = 0.7f
        )
    ) : PomodoroLinkageAudioPort {
        var musicGain: Float = 1f
        var whiteNoiseGain: Float = 1f
        val musicGainHistory = mutableListOf<Float>()
        val whiteNoiseGainHistory = mutableListOf<Float>()
        var resumeMusicCalls = 0
        var pauseMusicCalls = 0
        var restoreWhiteNoiseCalls = 0
        var pauseWhiteNoiseCalls = 0

        override fun captureWhiteNoiseSnapshot(): WhiteNoiseSnapshot? =
            if (isWhiteNoisePlaying) fallbackSnapshot else null

        override fun getFallbackWhiteNoiseSnapshot(): WhiteNoiseSnapshot? = fallbackSnapshot

        override fun resumeMusic() {
            isMusicPlaying = true
            resumeMusicCalls++
        }

        override fun pauseMusic() {
            isMusicPlaying = false
            pauseMusicCalls++
        }

        override fun setMusicLinkageGain(multiplier: Float) {
            musicGain = multiplier
            musicGainHistory += multiplier
        }

        override fun restoreWhiteNoiseFromSnapshot(snapshot: WhiteNoiseSnapshot) {
            isWhiteNoisePlaying = true
            restoreWhiteNoiseCalls++
        }

        override fun pauseWhiteNoise() {
            isWhiteNoisePlaying = false
            pauseWhiteNoiseCalls++
        }

        override fun setWhiteNoiseLinkageGain(multiplier: Float) {
            whiteNoiseGain = multiplier
            whiteNoiseGainHistory += multiplier
        }
    }

    @Test
    fun defaultPreferences_haveZeroImpactOnExistingBehavior() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val port = FakeLinkageAudioPort(isMusicPlaying = true, isWhiteNoisePlaying = true)
            val controller = PomodoroAudioLinkageController(scope = scope, audioPort = port, delayFn = {})
            val notices = mutableListOf<String>()
            val job = controller.events.onEach { notices += it }.launchIn(scope)

            val defaultPrefs = UserPreferences()
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), defaultPrefs)
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), defaultPrefs)
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), defaultPrefs)

            assertEquals(0, port.pauseMusicCalls)
            assertEquals(0, port.pauseWhiteNoiseCalls)
            assertEquals(0, port.resumeMusicCalls)
            assertEquals(0, port.restoreWhiteNoiseCalls)
            assertEquals(1f, port.musicGain, 0.0001f)
            assertEquals(1f, port.whiteNoiseGain, 0.0001f)
            assertTrue(notices.isEmpty())
            job.cancel()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun focusAutoStart_restoresWhiteNoiseSnapshotAndResumesMusicOnlyWithActiveQueue() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val port = FakeLinkageAudioPort(
                isMusicPlaying = false,
                hasActiveMusicQueue = false,
                isWhiteNoisePlaying = false
            )
            val controller = PomodoroAudioLinkageController(
                scope = scope,
                audioPort = port,
                delayFn = {},
                fadeSteps = 4
            )
            val notices = mutableListOf<String>()
            val job = controller.events.onEach { notices += it }.launchIn(scope)

            val prefs = UserPreferences(
                autoStartWhiteNoiseOnFocus = true,
                autoResumeMusicOnFocus = true
            )

            // 无活跃队列时仅恢复白噪音，不强拉音乐
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            assertEquals(0, port.resumeMusicCalls)
            assertEquals(1, port.restoreWhiteNoiseCalls)
            assertEquals(1f, port.whiteNoiseGain, 0.0001f)
            assertTrue(port.whiteNoiseGainHistory.size >= 3)
            assertEquals(1, notices.size)

            // 回到 idle 再开始专注（有活跃队列）时自动恢复音乐
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = false), prefs)
            port.hasActiveMusicQueue = true
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            assertEquals(1, port.resumeMusicCalls)
            assertEquals(1f, port.musicGain, 0.0001f)
            job.cancel()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun breakDuckVolume_smoothlyDucksAndRestoresWithoutOverridingManualAdjustment() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val port = FakeLinkageAudioPort(isMusicPlaying = true, isWhiteNoisePlaying = true)
            val controller = PomodoroAudioLinkageController(
                scope = scope,
                audioPort = port,
                delayFn = {},
                fadeSteps = 4
            )
            val notices = mutableListOf<String>()
            val job = controller.events.onEach { notices += it }.launchIn(scope)

            val prefs = UserPreferences(
                breakAudioBehavior = BreakAudioBehavior.DUCK_VOLUME,
                breakDuckVolumeRatio = 0.25f
            )

            // 进入休息：平滑压低至 0.25f
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), prefs)
            assertEquals(0.25f, port.musicGain, 0.001f)
            assertEquals(0.25f, port.whiteNoiseGain, 0.001f)
            assertTrue(notices.last().contains("已自动压低音量"))

            // 休息中用户手动调整音乐音量 -> 立即解除音乐压低，保留白噪音压低
            controller.onUserManualMusicVolumeChanged()
            assertEquals(1f, port.musicGain, 0.0001f)
            assertEquals(0.25f, port.whiteNoiseGain, 0.001f)

            // 回到专注：仅恢复白噪音增益，不再重复覆写音乐
            port.musicGainHistory.clear()
            port.whiteNoiseGainHistory.clear()
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            assertTrue(port.musicGainHistory.isEmpty())
            assertEquals(1f, port.whiteNoiseGain, 0.001f)
            job.cancel()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun breakPause_respectsManualUserOverrideAndResumesOtherwise() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val port = FakeLinkageAudioPort(isMusicPlaying = true, isWhiteNoisePlaying = true)
            val controller = PomodoroAudioLinkageController(
                scope = scope,
                audioPort = port,
                delayFn = {},
                fadeSteps = 4
            )
            val prefs = UserPreferences(breakAudioBehavior = BreakAudioBehavior.PAUSE)

            // 场景 1：无手动干预 -> 休息暂停，回专注自动恢复
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), prefs)
            assertEquals(1, port.pauseMusicCalls)
            assertEquals(1, port.pauseWhiteNoiseCalls)
            assertFalse(port.isMusicPlaying)
            assertFalse(port.isWhiteNoisePlaying)

            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            assertEquals(1, port.resumeMusicCalls)
            assertEquals(1, port.restoreWhiteNoiseCalls)
            assertTrue(port.isMusicPlaying)
            assertTrue(port.isWhiteNoisePlaying)

            // 场景 2：休息暂停后用户手动操作白噪音 -> 下次专注不再强制覆写白噪音
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), prefs)
            controller.onUserManualWhiteNoiseAction()
            val prevWhiteNoiseRestores = port.restoreWhiteNoiseCalls
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = true), prefs)
            assertEquals(prevWhiteNoiseRestores, port.restoreWhiteNoiseCalls)
            assertEquals(2, port.resumeMusicCalls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun leavingBreakToIdleFocus_restoresDuckGainSoVolumeNeverGetsStuck() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val port = FakeLinkageAudioPort(isMusicPlaying = true, isWhiteNoisePlaying = true)
            val controller = PomodoroAudioLinkageController(
                scope = scope,
                audioPort = port,
                delayFn = {},
                fadeSteps = 4
            )
            val prefs = UserPreferences(
                breakAudioBehavior = BreakAudioBehavior.DUCK_VOLUME,
                breakDuckVolumeRatio = 0.20f
            )

            controller.onStateObserved(PomodoroTimerState(PomodoroMode.SHORT_BREAK, isRunning = true), prefs)
            assertEquals(0.20f, port.musicGain, 0.001f)

            // 跳过休息回到专注待机
            controller.onStateObserved(PomodoroTimerState(PomodoroMode.FOCUS, isRunning = false), prefs)
            assertEquals(1f, port.musicGain, 0.001f)
            assertEquals(1f, port.whiteNoiseGain, 0.001f)
        } finally {
            scope.cancel()
        }
    }
}
