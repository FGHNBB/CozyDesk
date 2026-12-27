package com.cozydesk.app.core.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cozydesk.app.CozyDeskApp
import com.cozydesk.app.MainActivity
import com.cozydesk.app.R
import com.cozydesk.app.domain.model.WhiteNoiseState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * 纯白噪音独立前台保活服务（适配 ColorOS / Android 14–15 严格后台策略）。
 *
 * - 仅当「开启了白噪音，且当前未播放音乐、未运行番茄钟」时自动挂载低打扰 `mediaPlayback` 通知，
 *   防止熄屏或切后台后被系统冻结；
 * - 通知附带「一键关闭」快捷 Action，全部关闭后自动撤销通知并退出服务；
 * - 音乐开播或番茄钟启动时，由对应前台服务接管保活，本服务自动退场避免重复通知。
 */
class WhiteNoiseForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val container
        get() = (application as CozyDeskApp).container

    private val mixerEngine: WhiteNoiseMixerEngine
        get() = container.whiteNoiseMixerEngine

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TURN_OFF_ALL -> {
                mixerEngine.turnOffAll()
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { container.userPreferencesRepository.turnOffAllWhiteNoises() }
                }
                stopServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopServiceCleanly()
                return START_NOT_STICKY
            }
            else -> {
                // ACTION_START_OR_SYNC or null
            }
        }

        val currentState = mixerEngine.state.value
        if (!currentState.hasActiveTrack) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        promoteToForeground(currentState)
        updateWakeLock(shouldHold = true)
        observeMixerState()

        return START_NOT_STICKY
    }

    private fun observeMixerState() {
        if (stateObserverJob?.isActive == true) return
        stateObserverJob = serviceScope.launch {
            mixerEngine.state
                .distinctUntilChangedBy { state ->
                    NotificationSnapshot(
                        hasActive = state.hasActiveTrack,
                        summary = state.summary,
                        masterPercent = (state.masterVolume * 100).toInt()
                    )
                }
                .collect { state ->
                    if (!state.hasActiveTrack) {
                        stopServiceCleanly()
                    } else {
                        val manager = getSystemService(NotificationManager::class.java)
                        runCatching {
                            manager?.notify(NOTIFICATION_ID, buildNotification(state))
                        }
                    }
                }
        }
    }

    private fun promoteToForeground(state: WhiteNoiseState) {
        val notification = buildNotification(state)
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        }
    }

    private fun buildNotification(state: WhiteNoiseState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val turnOffIntent = Intent(this, WhiteNoiseForegroundService::class.java).apply {
            action = ACTION_TURN_OFF_ALL
        }
        val turnOffPendingIntent = PendingIntent.getService(
            this,
            REQ_TURN_OFF,
            turnOffIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val masterPct = (state.masterVolume * 100f).toInt().coerceIn(0, 100)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle("自然白噪音 · 播放中")
            .setContentText("${state.summary} · 总音量 ${masterPct}%")
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                0,
                "一键关闭",
                turnOffPendingIntent
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "白噪音后台保活",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "仅开启白噪音时低打扰保活，避免锁屏或切后台后中断环境音"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateWakeLock(shouldHold: Boolean) {
        if (shouldHold) {
            if (wakeLock == null) {
                val pm = getSystemService(PowerManager::class.java)
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                    setReferenceCounted(false)
                }
            }
            runCatching {
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(MAX_WAKELOCK_MS)
                }
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun stopServiceCleanly() {
        stateObserverJob?.cancel()
        stateObserverJob = null
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private data class NotificationSnapshot(
        val hasActive: Boolean,
        val summary: String,
        val masterPercent: Int
    )

    companion object {
        private const val CHANNEL_ID = "cozydesk_white_noise_ambient"
        private const val NOTIFICATION_ID = 2002
        private const val WAKE_LOCK_TAG = "CozyDesk:WhiteNoiseWakeLock"
        private const val MAX_WAKELOCK_MS = 3 * 60 * 60 * 1_000L

        private const val REQ_OPEN_APP = 200
        private const val REQ_TURN_OFF = 201

        const val ACTION_START_OR_SYNC = "com.cozydesk.app.audio.WHITENOISE_START_OR_SYNC"
        const val ACTION_TURN_OFF_ALL = "com.cozydesk.app.audio.WHITENOISE_TURN_OFF_ALL"
        const val ACTION_STOP = "com.cozydesk.app.audio.WHITENOISE_STOP"

        fun startOrSync(context: Context) {
            val intent = Intent(context, WhiteNoiseForegroundService::class.java).apply {
                action = ACTION_START_OR_SYNC
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WhiteNoiseForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
