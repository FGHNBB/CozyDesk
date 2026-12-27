package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.model.PlaybackRepeatMode
import kotlin.random.Random

/**
 * 连续跳过熔断保护与播放队列索引导航器（纯 Kotlin，可独立 JVM 单元测试）。
 *
 * - 限制单次连续失败突发中的最大尝试次数不超过 `minOf(playlistSize.coerceAtLeast(1), hardMaxSkips)`，
 *   且在同一失败突发中绝不重复访问同一 `trackKey`，彻底杜绝全 VIP / 全失效歌单导致的切歌死循环。
 * - 当任意曲目成功进入可播状态后调用 [reset]，重置熔断计数与已失败集合。
 */
class PlaybackSkipGuard(
    private val hardMaxSkips: Int = 10
) {
    private val safeHardMaxSkips: Int = hardMaxSkips.coerceAtLeast(1)
    private var consecutiveFailures: Int = 0
    private val failedTrackKeys = linkedSetOf<String>()

    /** 当前连续失败突发中已记录的失败曲目数。 */
    val consecutiveFailureCount: Int
        get() = consecutiveFailures

    /**
     * 清空连续失败计数与已失败曲目集合（在播放成功、用户手动切歌或熔断停止后调用）。
     */
    fun reset() {
        consecutiveFailures = 0
        failedTrackKeys.clear()
    }

    /**
     * 判断给定 [trackKey] 在当前失败突发中是否已被记录为失败。
     */
    fun hasFailedInCurrentBurst(trackKey: String): Boolean {
        return trackKey.isNotBlank() && trackKey in failedTrackKeys
    }

    /**
     * 记录一次曲目解析或播放失败，并返回是否允许继续自动跳往下一首。
     *
     * 返回 `false` 的条件（满足任一即触发熔断停止）：
     * - 歌单为空或仅 1 首曲目
     * - 同一 [trackKey] 在本次连续失败突发中再次出现（防止循环重访）
     * - 连续失败次数达到 `minOf(playlistSize.coerceAtLeast(1), hardMaxSkips)` 上限
     */
    fun recordFailureAndCanContinue(trackKey: String, playlistSize: Int): Boolean {
        val cap = minOf(playlistSize.coerceAtLeast(1), safeHardMaxSkips)
        if (playlistSize <= 1) {
            if (trackKey.isNotBlank()) {
                failedTrackKeys.add(trackKey)
            }
            consecutiveFailures++
            return false
        }
        if (trackKey.isNotBlank() && !failedTrackKeys.add(trackKey)) {
            consecutiveFailures++
            return false
        }
        consecutiveFailures++
        return consecutiveFailures < cap
    }

    /**
     * 根据当前索引、队列长度与循环模式计算下一首索引。
     *
     * - 空列表返回 `-1`，单曲列表返回 `0`。
     * - [PlaybackRepeatMode.LIST_LOOP]：顺序前进并在末尾回绕到 `0`。
     * - [PlaybackRepeatMode.SINGLE_LOOP]：停留在当前曲目索引。
     * - [PlaybackRepeatMode.SHUFFLE]：调用 [randomInt] 选取随机索引；多曲目时保证不重复停留在当前索引。
     */
    fun nextIndex(
        currentIndex: Int,
        playlistSize: Int,
        repeatMode: PlaybackRepeatMode,
        randomInt: (Int) -> Int = { Random.nextInt(it) }
    ): Int {
        if (playlistSize <= 0) return -1
        if (playlistSize == 1) return 0

        val hasValidCurrent = currentIndex in 0 until playlistSize
        val safeCurrent = if (hasValidCurrent) currentIndex else 0

        return when (repeatMode) {
            PlaybackRepeatMode.LIST_LOOP -> {
                if (hasValidCurrent) (safeCurrent + 1).mod(playlistSize) else 0
            }
            PlaybackRepeatMode.SINGLE_LOOP -> safeCurrent
            PlaybackRepeatMode.SHUFFLE -> {
                val candidate = randomInt(playlistSize).mod(playlistSize)
                if (hasValidCurrent && candidate == safeCurrent) {
                    (safeCurrent + 1).mod(playlistSize)
                } else {
                    candidate
                }
            }
        }
    }

    /**
     * 根据当前索引、队列长度与循环模式计算上一首索引。
     *
     * - 空列表返回 `-1`，单曲列表返回 `0`。
     * - [PlaybackRepeatMode.LIST_LOOP] 与 [PlaybackRepeatMode.SINGLE_LOOP]：向前一首回退并在头部回绕至末首。
     * - [PlaybackRepeatMode.SHUFFLE]：调用 [randomInt] 选取随机索引；多曲目时保证不重复停留在当前索引。
     */
    fun previousIndex(
        currentIndex: Int,
        playlistSize: Int,
        repeatMode: PlaybackRepeatMode,
        randomInt: (Int) -> Int = { Random.nextInt(it) }
    ): Int {
        if (playlistSize <= 0) return -1
        if (playlistSize == 1) return 0

        val hasValidCurrent = currentIndex in 0 until playlistSize
        val safeCurrent = if (hasValidCurrent) currentIndex else playlistSize - 1

        return when (repeatMode) {
            PlaybackRepeatMode.LIST_LOOP,
            PlaybackRepeatMode.SINGLE_LOOP -> {
                if (hasValidCurrent) (safeCurrent - 1).mod(playlistSize) else playlistSize - 1
            }
            PlaybackRepeatMode.SHUFFLE -> {
                val candidate = randomInt(playlistSize).mod(playlistSize)
                if (hasValidCurrent && candidate == safeCurrent) {
                    (safeCurrent - 1).mod(playlistSize)
                } else {
                    candidate
                }
            }
        }
    }
}
