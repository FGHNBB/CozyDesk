package com.cozydesk.app.core.audio

/**
 * 网易云直链失效/403 首次静默重解析单次重试策略（纯 JVM 可测，线程安全）。
 *
 * 规则：
 * - 同一曲目在当前播放尝试中首次遭遇可恢复的直链错误（如 HTTP 403/404/410 过期、网络瞬断）时，
 *   允许静默失效缓存并重新解析重试一次（不弹出跳过提示，不触发跳歌计数）。
 * - 若重解析后的同一曲目再次失败，则拒绝再次重试，交由 [PlaybackSkipGuard] 执行跳过与防死循环熔断。
 * - 一旦任意曲目成功进入播放态，调用 [reset] 或 [clear] 恢复该曲目的重试额度。
 */
class NeteaseStreamRetryPolicy(
    private val maxRetriesPerTrack: Int = 1
) {
    private val lock = Any()
    private val retryCounts = mutableMapOf<String, Int>()

    /**
     * 判断当前曲目是否消耗一次静默重试机会。
     * @return true 表示允许静默重解析并重试同一首歌；false 表示应直接放弃并交由跳过逻辑处理。
     */
    fun tryConsumeRetry(trackKey: String, isRecoverableError: Boolean): Boolean {
        if (!isRecoverableError || trackKey.isBlank() || maxRetriesPerTrack <= 0) {
            return false
        }
        synchronized(lock) {
            val used = retryCounts[trackKey] ?: 0
            if (used >= maxRetriesPerTrack) {
                return false
            }
            retryCounts[trackKey] = used + 1
            return true
        }
    }

    fun hasRetried(trackKey: String): Boolean {
        if (trackKey.isBlank()) return false
        synchronized(lock) {
            return (retryCounts[trackKey] ?: 0) > 0
        }
    }

    fun clear(trackKey: String) {
        if (trackKey.isBlank()) return
        synchronized(lock) {
            retryCounts.remove(trackKey)
        }
    }

    fun reset() {
        synchronized(lock) {
            retryCounts.clear()
        }
    }

    companion object {
        private val RECOVERABLE_HTTP_CODES = setOf(403, 404, 410, 416)

        fun isRecoverableHttpStatus(statusCode: Int): Boolean =
            statusCode in RECOVERABLE_HTTP_CODES
    }
}
