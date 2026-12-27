package com.cozydesk.app.core.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cozydesk.app.CozyDeskApp
import com.cozydesk.app.MainActivity
import com.cozydesk.app.R
import com.cozydesk.app.domain.model.PomodoroTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * 番茄钟与正计时前台保活服务：
 * - 低打扰常驻通知（IMPORTANCE_LOW，无提示音/震动，避免每秒刷新打扰学习）
 * - 实时展示当前模式、剩余/已用时间、关联任务名
 * - 提供「暂停 / 继续」与「重置」快捷操作按钮
 * - 运行期间持有带超时保护的 Partial WakeLock，确保熄屏计时精准不丢帧
 */
class PomodoroForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val engine: PomodoroTimerEngine
        get() = (application as CozyDeskApp).container.pomodoroEngine

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> {
                engine.toggleStartPause()
            }
            ACTION_RESET -> {
                engine.reset()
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

        val currentState = engine.state.value
        promoteToForeground(currentState)
        updateWakeLock(shouldHold = currentState.isRunning)
        observeEngineState()

        return START_NOT_STICKY
    }

    private fun observeEngineState() {
        if (stateObserverJob?.isActive == true) return
        stateObserverJob = serviceScope.launch {
            engine.state
                .distinctUntilChangedBy {
                    NotificationSnapshot(
                        mode = it.mode.name,
                        formattedTime = it.formattedTime,
                        isRunning = it.isRunning,
                        taskTitle = it.activeTaskTitle
                    )
                }
                .collect { state ->
                    updateWakeLock(shouldHold = state.isRunning)
                    val manager = getSystemService(NotificationManager::class.java)
                    runCatching {
                        manager?.notify(NOTIFICATION_ID, buildNotification(state))
                    }
                }
        }
    }

    private fun promoteToForeground(state: PomodoroTimerState) {
        val notification = buildNotification(state)
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
        }
    }

    private fun buildNotification(state: PomodoroTimerState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, PomodoroForegroundService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            REQ_TOGGLE,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resetIntent = Intent(this, PomodoroForegroundService::class.java).apply {
            action = ACTION_RESET
        }
        val resetPendingIntent = PendingIntent.getService(
            this,
            REQ_RESET,
            resetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusSuffix = if (state.isRunning) "进行中" else "已暂停"
        val title = "${state.mode.phaseTitle} · $statusSuffix"
        val taskSummary = state.activeTaskTitle ?: "自由专注"
        val body = "${state.formattedTime}  |  $taskSummary"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.isRunning)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                0,
                if (state.isRunning) "暂停" else "继续",
                togglePendingIntent
            )
            .addAction(
                0,
                "重置",
                resetPendingIntent
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "专注计时保活",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "在通知栏静默显示番茄钟或正计时进度，保障后台精准计时"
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
                    // 最长 3 小时安全上限，防止异常泄漏电量
                    wakeLock?.acquire(3 * 60 * 60 * 1_000L)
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
        val mode: String,
        val formattedTime: String,
        val isRunning: Boolean,
        val taskTitle: String?
    )

    companion object {
        private const val CHANNEL_ID = "cozydesk_pomodoro_timer"
        private const val NOTIFICATION_ID = 2001
        private const val WAKE_LOCK_TAG = "CozyDesk:PomodoroTimerWakeLock"

        private const val REQ_OPEN_APP = 100
        private const val REQ_TOGGLE = 101
        private const val REQ_RESET = 102

        const val ACTION_START_OR_SYNC = "com.cozydesk.app.timer.ACTION_START_OR_SYNC"
        const val ACTION_TOGGLE_PAUSE = "com.cozydesk.app.timer.ACTION_TOGGLE_PAUSE"
        const val ACTION_RESET = "com.cozydesk.app.timer.ACTION_RESET"
        const val ACTION_STOP = "com.cozydesk.app.timer.ACTION_STOP"

        fun startOrSync(context: Context) {
            val intent = Intent(context, PomodoroForegroundService::class.java).apply {
                action = ACTION_START_OR_SYNC
            }
            // Android 12+ 后台限制或通知权限拒绝时安全降级，绝不引发崩溃
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PomodoroForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
