package com.cozydesk.app.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.cozydesk.app.domain.model.WhiteNoiseId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 轻量级程序化柔和环境音合成器（基于 [AudioTrack] `MODE_STREAM`）。
 *
 * - 采样率 22050 Hz、单声道 16-bit PCM，在 [Dispatchers.IO] 线程流式写入。
 * - **绝不申请系统音频焦点**，可与书桌音乐 ExoPlayer 及其他白噪音通道同时无限叠加混音。
 * - 内置逐采样平滑增益斜坡（gain ramping），调节滑块与启停均无爆音/咔哒声。
 * - 为全部 6 路 [WhiteNoiseId] 分别调校低疲劳温暖声学曲线，确保无 `res/raw` 音频文件时开箱即听。
 */
class ProceduralNoisePlayer(
    private val noiseId: WhiteNoiseId
) {

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var targetVolume: Float = 0.5f

    @Volatile
    private var shouldPlay: Boolean = false

    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    private var streamJob: Job? = null

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun start() {
        synchronized(lock) {
            if (shouldPlay && streamJob?.isActive == true) return
            shouldPlay = true
            val previousJob = streamJob
            streamJob = scope.launch {
                previousJob?.cancelAndJoin()
                if (!shouldPlay || !isActive) return@launch
                runAudioStreamLoop()
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            shouldPlay = false
            runCatching {
                activeAudioTrack?.pause()
                activeAudioTrack?.flush()
            }
            streamJob?.cancel()
            streamJob = null
        }
    }

    fun release() {
        synchronized(lock) {
            shouldPlay = false
            runCatching {
                activeAudioTrack?.pause()
                activeAudioTrack?.flush()
            }
            streamJob?.cancel()
            streamJob = null
            scope.cancel()
        }
    }

    private fun CoroutineScope.runAudioStreamLoop() {
        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_SAMPLES * 2)

        val bufferSizeBytes = maxOf(minBufBytes * 2, CHUNK_SAMPLES * 4)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { audioTrack.release() }
            return
        }

        val generator = createGenerator(noiseId)
        val pcmBuffer = ShortArray(CHUNK_SAMPLES)
        var currentGain = 0f
        activeAudioTrack = audioTrack

        try {
            audioTrack.play()
            while (shouldPlay && isActive) {
                val target = targetVolume
                for (i in 0 until CHUNK_SAMPLES) {
                    currentGain += (target - currentGain) * GAIN_SMOOTH_ALPHA
                    val rawSample = generator.nextSample()
                    val scaled = softLimit(rawSample * currentGain)
                    pcmBuffer[i] = (scaled * SHORT_SCALE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                val written = audioTrack.write(pcmBuffer, 0, CHUNK_SAMPLES, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    break
                }
            }
            // 停止时写出极短淡出尾部，彻底消除扬声器尾音咔哒声
            if (currentGain > 0.001f && audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
                val fadeSamples = 256
                for (i in 0 until fadeSamples) {
                    val fade = 1f - (i.toFloat() / fadeSamples.toFloat())
                    val rawSample = generator.nextSample()
                    val scaled = softLimit(rawSample * currentGain * fade)
                    pcmBuffer[i] = (scaled * SHORT_SCALE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                runCatching {
                    audioTrack.write(pcmBuffer, 0, fadeSamples, AudioTrack.WRITE_NON_BLOCKING)
                }
            }
        } catch (_: Throwable) {
            // 停止或音频路由切换时静默退出，绝不向上抛出崩溃
        } finally {
            if (activeAudioTrack === audioTrack) {
                activeAudioTrack = null
            }
            runCatching {
                if (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack.pause()
                }
                audioTrack.flush()
            }
            runCatching {
                audioTrack.release()
            }
        }
    }

    private fun softLimit(x: Float): Float {
        // 柔和饱和限幅，防止多路叠加或偶发瞬态产生刺耳削波
        return x / (1f + abs(x) * 0.45f)
    }

    private fun createGenerator(id: WhiteNoiseId): NoiseGenerator {
        val seed = (id.ordinal.toLong() + 1L) * 0x9E3779B97F4A7C15UL.toLong() xor System.nanoTime()
        return when (id) {
            WhiteNoiseId.RAIN -> RainGenerator(seed)
            WhiteNoiseId.FIREPLACE -> FireplaceGenerator(seed)
            WhiteNoiseId.WIND -> WindGenerator(seed)
            WhiteNoiseId.PENCIL -> PencilGenerator(seed)
            WhiteNoiseId.NIGHT_CRICKETS -> NightCricketsGenerator(seed)
            WhiteNoiseId.CAFE -> CafeGenerator(seed)
        }
    }

    private interface NoiseGenerator {
        fun nextSample(): Float
    }

    /**
     * 快速无锁伪随机发生器，返回 [-1f, 1f] 均匀分布白噪音样本。
     */
    private class FastRng(seed: Long) {
        private var state: Long = if (seed == 0L) 0x5DEECE66DL else seed

        fun nextLong(): Long {
            var x = state
            x = x xor (x shl 13)
            x = x xor (x ushr 7)
            x = x xor (x shl 17)
            state = x
            return x
        }

        fun nextFloat01(): Float {
            return ((nextLong() ushr 40).toFloat()) / 16777216f
        }

        fun nextBipolar(): Float {
            return nextFloat01() * 2f - 1f
        }
    }

    /**
     * Paul Kellet 柔和粉红噪音滤波器（-3 dB/oct，温暖耐听）。
     */
    private class PinkFilter {
        private var b0 = 0f
        private var b1 = 0f
        private var b2 = 0f
        private var b3 = 0f
        private var b4 = 0f
        private var b5 = 0f
        private var b6 = 0f

        fun process(white: Float): Float {
            b0 = 0.99886f * b0 + white * 0.0555179f
            b1 = 0.99332f * b1 + white * 0.0750759f
            b2 = 0.96900f * b2 + white * 0.1538520f
            b3 = 0.86650f * b3 + white * 0.3104856f
            b4 = 0.55000f * b4 + white * 0.5329522f
            b5 = -0.7616f * b5 - white * 0.0168980f
            val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362f
            b6 = white * 0.115926f
            return pink * 0.11f
        }
    }

    /**
     * 1. 窗外细雨：柔和粉红雨幕 + 缓慢雨势起伏 + 细密轻盈的雨滴落窗声。
     */
    private class RainGenerator(seed: Long) : NoiseGenerator {
        private val rng = FastRng(seed)
        private val pink = PinkFilter()
        private var lp1 = 0f
        private var lp2 = 0f
        private var swellPhase = 0.0
        private var dropEnv = 0f
        private var dropPhase = 0.0
        private var dropFreq = 1200.0

        override fun nextSample(): Float {
            val p = pink.process(rng.nextBipolar())
            // 两阶柔和低通去掉刺耳高频毛刺
            lp1 += 0.36f * (p - lp1)
            lp2 += 0.28f * (lp1 - lp2)

            swellPhase += TWO_PI * 0.07 / SAMPLE_RATE
            if (swellPhase > TWO_PI) swellPhase -= TWO_PI
            val swell = 0.86f + 0.14f * sin(swellPhase).toFloat()

            // 偶发轻柔雨滴敲打声（约每秒 7 滴）
            if (dropEnv < 0.002f && rng.nextFloat01() < 7.0f / SAMPLE_RATE) {
                dropEnv = 0.06f + rng.nextFloat01() * 0.08f
                dropFreq = 950.0 + rng.nextFloat01() * 1150.0
                dropPhase = 0.0
            }
            var dropSample = 0f
            if (dropEnv > 0.0005f) {
                dropPhase += TWO_PI * dropFreq / SAMPLE_RATE
                dropSample = sin(dropPhase).toFloat() * dropEnv
                dropEnv *= 0.992f
            }

            return (lp2 * 0.72f * swell + dropSample) * 0.65f
        }
    }

    /**
     * 2. 壁炉柴火：深沉温暖布朗低频炉火声 + 稀疏温暖木柴噼啪爆裂点缀。
     */
    private class FireplaceGenerator(seed: Long) : NoiseGenerator {
        private val rng = FastRng(seed)
        private var brown = 0f
        private var lowSmooth = 0f
        private var lfo1 = 0.0
        private var lfo2 = 0.0

        private var crackleEnv = 0f
        private var crackleLp = 0f
        private var crackleHp = 0f

        override fun nextSample(): Float {
            val white = rng.nextBipolar()
            brown = (brown * 0.986f + white * 0.048f).coerceIn(-1f, 1f)
            lowSmooth += 0.075f * (brown - lowSmooth)

            lfo1 += TWO_PI * 0.16 / SAMPLE_RATE
            lfo2 += TWO_PI * 0.39 / SAMPLE_RATE
            if (lfo1 > TWO_PI) lfo1 -= TWO_PI
            if (lfo2 > TWO_PI) lfo2 -= TWO_PI
            val flameMod = 0.78f + 0.14f * sin(lfo1).toFloat() + 0.08f * sin(lfo2).toFloat()

            // 稀疏木柴噼啪声（约每秒 3.5 次，温和不刺耳）
            if (crackleEnv < 0.004f && rng.nextFloat01() < 3.5f / SAMPLE_RATE) {
                crackleEnv = 0.14f + rng.nextFloat01() * 0.22f
            }
            var crackle = 0f
            if (crackleEnv > 0.001f) {
                val burst = rng.nextBipolar()
                crackleHp = 0.72f * (crackleHp + burst - crackleLp)
                crackleLp += 0.42f * (burst - crackleLp)
                crackle = crackleHp * crackleEnv
                crackleEnv *= 0.982f
            }

            return (lowSmooth * 1.15f * flameMod + crackle * 0.55f) * 0.68f
        }
    }

    /**
     * 3. 森林微风：双 LFO 缓慢调制的低通呼吸风声，宛如松林晚风拂过。
     */
    private class WindGenerator(seed: Long) : NoiseGenerator {
        private val rng = FastRng(seed)
        private val pink = PinkFilter()
        private var lp1 = 0f
        private var lp2 = 0f
        private var lfoA = 0.0
        private var lfoB = 1.7

        override fun nextSample(): Float {
            lfoA += TWO_PI * 0.062 / SAMPLE_RATE
            lfoB += TWO_PI * 0.105 / SAMPLE_RATE
            if (lfoA > TWO_PI) lfoA -= TWO_PI
            if (lfoB > TWO_PI) lfoB -= TWO_PI

            val gust = (0.5f + 0.32f * sin(lfoA).toFloat() + 0.18f * sin(lfoB).toFloat())
                .coerceIn(0.15f, 1f)
            val cutoffAlpha = 0.045f + gust * 0.15f

            val input = pink.process(rng.nextBipolar())
            lp1 += cutoffAlpha * (input - lp1)
            lp2 += (cutoffAlpha * 0.85f) * (lp1 - lp2)

            return lp2 * (0.45f + gust * 0.75f) * 0.72f
        }
    }

    /**
     * 4. 铅笔书写：温柔有节律的石墨摩擦纸面沙沙声，带自然停顿与笔画起伏。
     */
    private class PencilGenerator(seed: Long) : NoiseGenerator {
        private val rng = FastRng(seed)
        private var hpState = 0f
        private var prevWhite = 0f
        private var lpState = 0f
        private var paperLp = 0f

        private var inStroke = true
        private var segmentPos = 0
        private var segmentLen = 4200
        private var strokeBrightness = 0.32f
        private var strokesUntilLongPause = 5

        override fun nextSample(): Float {
            segmentPos++
            if (segmentPos >= segmentLen) {
                segmentPos = 0
                if (inStroke) {
                    inStroke = false
                    strokesUntilLongPause--
                    segmentLen = if (strokesUntilLongPause <= 0) {
                        strokesUntilLongPause = 4 + (rng.nextFloat01() * 5).toInt()
                        (SAMPLE_RATE * (0.32f + rng.nextFloat01() * 0.35f)).toInt()
                    } else {
                        (SAMPLE_RATE * (0.045f + rng.nextFloat01() * 0.085f)).toInt()
                    }
                } else {
                    inStroke = true
                    segmentLen = (SAMPLE_RATE * (0.12f + rng.nextFloat01() * 0.21f)).toInt()
                    strokeBrightness = 0.22f + rng.nextFloat01() * 0.18f
                }
            }

            val white = rng.nextBipolar()
            // 纸张微弱环境底噪
            paperLp += 0.06f * (white - paperLp)
            val ambientPaper = paperLp * 0.045f

            if (!inStroke) {
                return ambientPaper
            }

            // 平滑汉宁包络模拟落笔-运笔-抬笔力度
            val phase = segmentPos.toFloat() / segmentLen.coerceAtLeast(1)
            val env = 0.5f * (1f - cos(TWO_PI * phase).toFloat())

            // 带通滤波塑造柔和 2B 铅笔沙沙质感
            hpState = 0.78f * (hpState + white - prevWhite)
            prevWhite = white
            lpState += strokeBrightness * (hpState - lpState)

            return (ambientPaper + lpState * env * 0.52f) * 0.72f
        }
    }

    /**
     * 5. 夜间虫鸣：轻柔夏夜微风底噪 + 双声部温柔低增益 4 kHz 节奏虫鸣。
     */
    private class NightCricketsGenerator(seed: Long) : NoiseGenerator {
        private val rng = FastRng(seed)
        private val pink = PinkFilter()
        private var airLp = 0f

        private val cricketA = CricketVoice(baseFreqHz = 3850.0, seedOffset = 0, rng = rng)
        private val cricketB = CricketVoice(baseFreqHz = 4180.0, seedOffset = 14000, rng = rng)

        override fun nextSample(): Float {
            val air = pink.process(rng.nextBipolar())
            airLp += 0.12f * (air - airLp)

            val cA = cricketA.nextSample()
            val cB = cricketB.nextSample() * 0.65f

            return (airLp * 0.24f + cA * 0.13f + cB * 0.09f) * 0.78f
        }

        private class CricketVoice(
            private val baseFreqHz: Double,
            seedOffset: Int,
            private val rng: FastRng
        ) {
            private var phase = 0.0
            private var sampleCounter = seedOffset
            private var pulsesInChirp = 3
            private var resting = false
            private var restSamples = 26000

            fun nextSample(): Float {
                if (resting) {
                    sampleCounter++
                    if (sampleCounter >= restSamples) {
                        sampleCounter = 0
                        resting = false
                        pulsesInChirp = 3 + (rng.nextFloat01() * 2).toInt()
                    }
                    return 0f
                }

                val pulseDuration = 640 // ~29ms
                val pulseGap = 420      // ~19ms
                val totalSlot = pulseDuration + pulseGap
                val posInSlot = sampleCounter % totalSlot
                sampleCounter++

                if (sampleCounter >= pulsesInChirp * totalSlot) {
                    resting = true
                    sampleCounter = 0
                    restSamples = (SAMPLE_RATE * (1.15f + rng.nextFloat01() * 0.95f)).toInt()
                    return 0f
                }

                if (posInSlot >= pulseDuration) return 0f

                val env = sin(PI * posInSlot.toDouble() / pulseDuration.toDouble()).toFloat()
                phase += TWO_PI * baseFreqHz / SAMPLE_RATE
                if (phase > TWO_PI) phase -= TWO_PI
                return sin(phase).toFloat() * env * env
            }
        }
    }

    /**
     * 6. 咖啡馆：温暖中低频室内交谈低语氛围 + 有机慢速起伏 + 偶发极轻柔杯碟余韵。
     */
    private class CafeGenerator(seed: Long) : NoiseGenerator {
        private val rng = FastRng(seed)
        private val pink = PinkFilter()
        private var roomLp = 0f
        private var murmurLp1 = 0f
        private var murmurLp2 = 0f
        private var murmurHp = 0f
        private var prevPink = 0f

        private var modA = 0.0
        private var modB = 1.2
        private var modC = 2.4

        private var clinkEnv = 0f
        private var clinkPhase = 0.0
        private var clinkFreq = 1480.0

        override fun nextSample(): Float {
            val p = pink.process(rng.nextBipolar())
            // 温暖木质室内空间底噪
            roomLp += 0.14f * (p - roomLp)

            // 模拟远处人声交谈的闷暖中低频频段（250-950 Hz）
            murmurHp = 0.92f * (murmurHp + p - prevPink)
            prevPink = p
            murmurLp1 += 0.22f * (murmurHp - murmurLp1)
            murmurLp2 += 0.16f * (murmurLp1 - murmurLp2)

            modA += TWO_PI * 0.19 / SAMPLE_RATE
            modB += TWO_PI * 0.31 / SAMPLE_RATE
            modC += TWO_PI * 0.08 / SAMPLE_RATE
            if (modA > TWO_PI) modA -= TWO_PI
            if (modB > TWO_PI) modB -= TWO_PI
            if (modC > TWO_PI) modC -= TWO_PI

            val chatterMod = (0.58f +
                0.20f * sin(modA).toFloat() +
                0.14f * sin(modB).toFloat() +
                0.08f * sin(modC).toFloat()).coerceIn(0.25f, 1.0f)

            // 偶发极轻柔瓷杯轻碰余韵（约每 7 秒一次，低音量不突兀）
            if (clinkEnv < 0.0005f && rng.nextFloat01() < 0.14f / SAMPLE_RATE) {
                clinkEnv = 0.032f + rng.nextFloat01() * 0.02f
                clinkFreq = 1350.0 + rng.nextFloat01() * 380.0
                clinkPhase = 0.0
            }
            var clink = 0f
            if (clinkEnv > 0.0002f) {
                clinkPhase += TWO_PI * clinkFreq / SAMPLE_RATE
                clink = sin(clinkPhase).toFloat() * clinkEnv
                clinkEnv *= 0.9986f
            }

            return (roomLp * 0.56f + murmurLp2 * 0.85f * chatterMod + clink) * 0.72f
        }
    }

    companion object {
        private const val SAMPLE_RATE = 22_050
        private const val CHUNK_SAMPLES = 1024
        private const val GAIN_SMOOTH_ALPHA = 0.0025f
        private const val SHORT_SCALE = 28_000f
        private const val TWO_PI = 2.0 * PI
    }
}
