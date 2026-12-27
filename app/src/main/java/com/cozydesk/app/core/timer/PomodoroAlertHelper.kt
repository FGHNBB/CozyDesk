package com.cozydesk.app.core.timer

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 番茄钟结束柔和提示工具：
 * 1. 提示音：优先加载 `res/raw/sfx_timer_focus_end` 或 `sfx_timer_break_end`；
 *    若尚未放入真实音频素材，则合成一段温暖轻柔的双音风铃声（绝不刺耳），失败时降级系统通知音。
 * 2. 震动：触发短促柔和的双脉冲触觉反馈。
 */
class PomodoroAlertHelper(
    private val context: Context
) {

    @SuppressLint("DiscouragedApi")
    suspend fun playCompletionFeedback(
        isBreakEnd: Boolean,
        enableSound: Boolean,
        enableVibration: Boolean
    ) {
        if (enableVibration) {
            triggerSoftDoubleVibration()
        }
        if (enableSound) {
            val resName = if (isBreakEnd) "sfx_timer_break_end" else "sfx_timer_focus_end"
            val rawId = context.resources.getIdentifier(resName, "raw", context.packageName)
            if (rawId != 0) {
                playRawSound(rawId)
            } else {
                playSoftSynthesizedChime(isBreakEnd = isBreakEnd)
            }
        }
    }

    private fun playRawSound(rawResId: Int) {
        runCatching {
            val player = MediaPlayer.create(context, rawResId) ?: return
            player.setOnCompletionListener { mp ->
                runCatching { mp.release() }
            }
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                true
            }
            player.start()
        }
    }

    /**
     * 使用 AudioTrack 合成温暖柔和的双音铃声（C5 -> E5 或 G5 -> E5，带指数自然衰减包络）。
     */
    private suspend fun playSoftSynthesizedChime(isBreakEnd: Boolean) = withContext(Dispatchers.IO) {
        val played = runCatching {
            val sampleRate = 22_050
            val noteDurationSec = 0.34
            val gapSec = 0.06
            val totalSamples = ((noteDurationSec * 2 + gapSec) * sampleRate).toInt()
            val pcm = ShortArray(totalSamples)

            val freq1 = if (isBreakEnd) 659.25 else 523.25 // E5 / C5
            val freq2 = if (isBreakEnd) 523.25 else 659.25 // C5 / E5

            fun writeBellNote(startSample: Int, freqHz: Double) {
                val length = (noteDurationSec * sampleRate).toInt()
                for (i in 0 until length) {
                    val idx = startSample + i
                    if (idx >= totalSamples) break
                    val t = i.toDouble() / sampleRate
                    val attack = (t / 0.018).coerceAtMost(1.0)
                    val decay = exp(-6.2 * t)
                    val fundamental = sin(2.0 * PI * freqHz * t)
                    val overtone = 0.25 * sin(2.0 * PI * freqHz * 2.0 * t)
                    val sample = (fundamental + overtone) * attack * decay * 0.28
                    val mixed = (pcm[idx] / Short.MAX_VALUE.toDouble() + sample).coerceIn(-0.95, 0.95)
                    pcm[idx] = (mixed * Short.MAX_VALUE).toInt().toShort()
                }
            }

            writeBellNote(0, freq1)
            writeBellNote(((noteDurationSec + gapSec) * sampleRate).toInt(), freq2)

            val bufferSizeBytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferSizeBytes)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            kotlinx.coroutines.delay(((noteDurationSec * 2 + gapSec) * 1000).toLong() + 120L)
            track.stop()
            track.release()
            true
        }.getOrDefault(false)

        if (!played) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.play()
            }
        }
    }

    private fun triggerSoftDoubleVibration() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return

            val timings = longArrayOf(0L, 85L, 115L, 120L)
            val amplitudes = intArrayOf(0, 95, 0, 130)
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            vibrator.vibrate(effect)
        }
    }
}
