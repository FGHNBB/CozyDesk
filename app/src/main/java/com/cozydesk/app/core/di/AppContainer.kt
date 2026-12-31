package com.cozydesk.app.core.di

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.cozydesk.app.core.audio.AudioSleepTimerEngine
import com.cozydesk.app.core.audio.MusicPlayerController
import com.cozydesk.app.core.audio.PomodoroAudioLinkageController
import com.cozydesk.app.core.audio.PomodoroLinkageAudioPort
import com.cozydesk.app.core.audio.SleepTimerAudioPort
import com.cozydesk.app.core.audio.WhiteNoiseMixerEngine
import com.cozydesk.app.core.timer.PomodoroAlertHelper
import com.cozydesk.app.core.timer.PomodoroTimerEngine
import com.cozydesk.app.data.local.CozyDeskDatabase
import com.cozydesk.app.data.remote.netease.DirectNeteaseClient
import com.cozydesk.app.data.repository.AutoBackupManager
import com.cozydesk.app.data.repository.AutoBackupTrigger
import com.cozydesk.app.data.repository.BackupRepository
import com.cozydesk.app.data.repository.CheckInRepository
import com.cozydesk.app.data.repository.CountdownEventRepository
import com.cozydesk.app.data.repository.CustomWallpaperManager
import com.cozydesk.app.data.repository.FocusSessionRepository
import com.cozydesk.app.data.repository.LocalCalendarClock
import com.cozydesk.app.data.repository.LocalLyricsReader
import com.cozydesk.app.data.repository.LocalMusicRepository
import com.cozydesk.app.data.repository.LyricsDiskCache
import com.cozydesk.app.data.repository.NeteaseRepository
import com.cozydesk.app.data.repository.QuickNoteRepository
import com.cozydesk.app.data.repository.ScratchpadStore
import java.io.File
import com.cozydesk.app.data.repository.TaskRepository
import com.cozydesk.app.data.repository.UserPreferencesRepository
import com.cozydesk.app.domain.contract.NeteaseDataSource
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 轻量级应用依赖容器（手动依赖注入，零额外编译器开销）。
 * 为 ViewModel 与后台服务提供统一的数据库、仓库、计时引擎与音频引擎单例。
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext
    private val containerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var latestPreferencesSnapshot: UserPreferences = UserPreferences()

    val database: CozyDeskDatabase by lazy {
        CozyDeskDatabase.create(appContext)
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val customWallpaperManager: CustomWallpaperManager by lazy {
        CustomWallpaperManager(appContext)
    }

    val taskRepository: TaskRepository by lazy {
        TaskRepository(
            taskDao = database.taskDao(),
            calendarClock = localCalendarClock
        )
    }

    val quickNoteRepository: QuickNoteRepository by lazy {
        QuickNoteRepository(database.quickNoteDao())
    }

    val localCalendarClock: LocalCalendarClock by lazy {
        LocalCalendarClock()
    }

    val countdownEventRepository: CountdownEventRepository by lazy {
        CountdownEventRepository(
            countdownEventDao = database.countdownEventDao(),
            calendarClock = localCalendarClock
        )
    }

    val scratchpadStore: ScratchpadStore by lazy {
        ScratchpadStore(appContext.filesDir)
    }

    val focusSessionRepository: FocusSessionRepository by lazy {
        FocusSessionRepository(
            focusSessionDao = database.focusSessionDao(),
            calendarClock = localCalendarClock
        )
    }

    val checkInRepository: CheckInRepository by lazy {
        CheckInRepository(
            dailyCheckInDao = database.dailyCheckInDao(),
            focusSessionDao = database.focusSessionDao(),
            calendarClock = localCalendarClock
        )
    }

    val backupRepository: BackupRepository by lazy {
        BackupRepository(
            database = database,
            userPreferencesRepository = userPreferencesRepository
        )
    }

    val autoBackupManager: AutoBackupManager by lazy {
        AutoBackupManager(
            context = appContext,
            backupRepository = backupRepository,
            preferencesRepository = userPreferencesRepository,
            calendarClock = localCalendarClock,
            appVersionNameProvider = ::resolveAppVersionName
        )
    }

    val localMusicRepository: LocalMusicRepository by lazy {
        LocalMusicRepository(
            context = appContext,
            localTrackDao = database.localTrackDao(),
            preferencesRepository = userPreferencesRepository
        )
    }

    val pomodoroAlertHelper: PomodoroAlertHelper by lazy {
        PomodoroAlertHelper(appContext)
    }

    val pomodoroEngine: PomodoroTimerEngine by lazy {
        PomodoroTimerEngine(
            appContext = appContext,
            preferencesRepository = userPreferencesRepository,
            taskRepository = taskRepository,
            focusSessionRepository = focusSessionRepository,
            alertHelper = pomodoroAlertHelper,
            onFocusRoundCompleted = {
                autoBackupManager.triggerAutoBackup(AutoBackupTrigger.POMODORO_FOCUS_COMPLETE)
            }
        )
    }

    val neteaseDataSource: NeteaseDataSource by lazy {
        DirectNeteaseClient(
            cookieProvider = { userPreferencesRepository.preferencesFlow.first().neteaseCookies }
        )
    }

    val lyricsDiskCache: LyricsDiskCache by lazy {
        LyricsDiskCache(File(appContext.filesDir, LyricsDiskCache.CACHE_DIR_NAME))
    }

    val localLyricsReader: LocalLyricsReader by lazy {
        LocalLyricsReader(appContext)
    }

    val neteaseRepository: NeteaseRepository by lazy {
        NeteaseRepository(
            dataSource = neteaseDataSource,
            preferencesRepository = userPreferencesRepository,
            lyricsDiskCache = lyricsDiskCache
        )
    }

    val musicPlayerController: MusicPlayerController by lazy {
        MusicPlayerController(appContext, neteaseRepository)
    }

    val whiteNoiseMixerEngine: WhiteNoiseMixerEngine by lazy {
        WhiteNoiseMixerEngine(appContext).also { mixer ->
            // 全局监听音乐播放与番茄钟运行态，仅在纯白噪音场景下挂载独立前台服务防 ColorOS 冻结
            containerScope.launch {
                combine(
                    musicPlayerController.state,
                    pomodoroEngine.state
                ) { musicState, timerState ->
                    musicState.isPlaying to timerState.isRunning
                }
                    .distinctUntilChanged()
                    .collect { (isMusicPlaying, isPomodoroRunning) ->
                        mixer.updateExternalKeepAliveState(
                            isMusicPlaying = isMusicPlaying,
                            isPomodoroRunning = isPomodoroRunning
                        )
                    }
            }
        }
    }

    val pomodoroAudioLinkageController: PomodoroAudioLinkageController by lazy {
        PomodoroAudioLinkageController(
            scope = containerScope,
            audioPort = object : PomodoroLinkageAudioPort {
                override val isMusicPlaying: Boolean
                    get() = musicPlayerController.state.value.isPlaying
                override val hasActiveMusicQueue: Boolean
                    get() = musicPlayerController.state.value.hasActiveQueue
                override val isWhiteNoisePlaying: Boolean
                    get() = whiteNoiseMixerEngine.state.value.hasActiveTrack

                override fun captureWhiteNoiseSnapshot(): WhiteNoiseSnapshot? =
                    whiteNoiseMixerEngine.state.value.toSnapshot().sanitized()

                override fun getFallbackWhiteNoiseSnapshot(): WhiteNoiseSnapshot? {
                    val prefs = latestPreferencesSnapshot
                    return prefs.lastWhiteNoiseToggleSnapshot?.sanitized()
                        ?: prefs.activeWhiteNoisePresetSlot
                            ?.let { idx -> prefs.whiteNoisePresets.getOrNull(idx) }
                            ?.toSnapshot()
                }

                override fun resumeMusic() = musicPlayerController.resumePlayback()
                override fun pauseMusic() = musicPlayerController.pausePlayback()
                override fun setMusicLinkageGain(multiplier: Float) =
                    musicPlayerController.setLinkageGainMultiplier(multiplier)

                override fun restoreWhiteNoiseFromSnapshot(snapshot: WhiteNoiseSnapshot) {
                    whiteNoiseMixerEngine.restoreState(
                        enabledIds = snapshot.enabledIds,
                        volumes = snapshot.volumes,
                        masterVolume = snapshot.masterVolume
                    )
                }

                override fun pauseWhiteNoise() = whiteNoiseMixerEngine.turnOffAll()
                override fun setWhiteNoiseLinkageGain(multiplier: Float) =
                    whiteNoiseMixerEngine.setLinkageGainMultiplier(multiplier)
            }
        ).also { controller ->
            containerScope.launch {
                userPreferencesRepository.preferencesFlow.collect { prefs ->
                    latestPreferencesSnapshot = prefs
                }
            }
            controller.observe(
                timerStateFlow = pomodoroEngine.state,
                preferencesFlow = userPreferencesRepository.preferencesFlow
            )
        }
    }

    val audioSleepTimerEngine: AudioSleepTimerEngine by lazy {
        AudioSleepTimerEngine(
            scope = containerScope,
            audioPort = object : SleepTimerAudioPort {
                override fun setMusicFadeMultiplier(multiplier: Float) =
                    musicPlayerController.setSleepFadeGainMultiplier(multiplier)

                override fun setWhiteNoiseFadeMultiplier(multiplier: Float) =
                    whiteNoiseMixerEngine.setSleepFadeGainMultiplier(multiplier)

                override fun stopMusic() = musicPlayerController.pausePlayback()
                override fun stopWhiteNoise() = whiteNoiseMixerEngine.turnOffAll()
            },
            elapsedRealtimeProvider = { android.os.SystemClock.elapsedRealtime() },
            onTimerExpired = { expiredScope ->
                pomodoroAudioLinkageController.onSleepTimerExpired(expiredScope)
            }
        )
    }

    private fun resolveAppVersionName(): String {
        return runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
            packageInfo.versionName.orEmpty().ifBlank { "unknown" }
        }.getOrDefault("unknown")
    }
}
