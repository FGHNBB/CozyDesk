package com.cozydesk.app.ui.components

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * 全局动效策略：
 * - 系统开启「移除动画」（`ANIMATOR_DURATION_SCALE == 0f`）时，自动关闭全部环境与微动效；
 * - 用户在设置页开启「省电静态背景」时，仅关闭底层书房 Canvas 持续循环动画，保留轻量交互反馈。
 */
@Immutable
data class DeskMotionConfig(
    val isSystemReduceMotion: Boolean = false,
    val isStaticBackgroundEnabled: Boolean = false
) {
    val allowMicroAnimations: Boolean
        get() = !isSystemReduceMotion

    val allowAmbientBackgroundAnimations: Boolean
        get() = !isSystemReduceMotion && !isStaticBackgroundEnabled
}

val LocalDeskMotionConfig = staticCompositionLocalOf { DeskMotionConfig() }

@Composable
fun rememberDeskMotionConfig(staticBackgroundPowerSave: Boolean): DeskMotionConfig {
    val context = LocalContext.current
    var systemDisabled by remember(context) {
        mutableStateOf(readSystemAnimationsDisabled(context))
    }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemDisabled = readSystemAnimationsDisabled(context)
            }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        runCatching {
            context.contentResolver.registerContentObserver(uri, false, observer)
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    return remember(systemDisabled, staticBackgroundPowerSave) {
        DeskMotionConfig(
            isSystemReduceMotion = systemDisabled,
            isStaticBackgroundEnabled = staticBackgroundPowerSave
        )
    }
}

private fun readSystemAnimationsDisabled(context: Context): Boolean {
    return runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale <= 0.01f
    }.getOrDefault(false)
}
