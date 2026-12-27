package com.cozydesk.app.core.audio

import com.cozydesk.app.domain.model.PlaybackRepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSkipGuardTest {

    @Test
    fun allVip25SongPlaylist_stopsAtHardMax10SkipsAndNeverLoops() {
        val guard = PlaybackSkipGuard(hardMaxSkips = 10)
        val playlistSize = 25
        var currentIndex = 0
        val attemptedTracks = mutableListOf<String>()

        while (true) {
            val trackKey = "netease:${1000 + currentIndex}"
            attemptedTracks.add(trackKey)
            val canContinue = guard.recordFailureAndCanContinue(trackKey, playlistSize)
            if (!canContinue) break
            currentIndex = guard.nextIndex(currentIndex, playlistSize, PlaybackRepeatMode.LIST_LOOP)
        }

        assertEquals(10, attemptedTracks.size)
        assertEquals(10, guard.consecutiveFailureCount)
        assertEquals(10, attemptedTracks.toSet().size)
        assertFalse(guard.recordFailureAndCanContinue("netease:1010", playlistSize))
    }

    @Test
    fun small3SongAllVipPlaylist_stopsAfter3WithoutRevisiting() {
        val guard = PlaybackSkipGuard(hardMaxSkips = 10)
        val playlistSize = 3
        var currentIndex = 0
        val attemptedTracks = mutableListOf<String>()

        while (true) {
            val trackKey = "netease:${2000 + currentIndex}"
            attemptedTracks.add(trackKey)
            val canContinue = guard.recordFailureAndCanContinue(trackKey, playlistSize)
            if (!canContinue) break
            currentIndex = guard.nextIndex(currentIndex, playlistSize, PlaybackRepeatMode.LIST_LOOP)
        }

        assertEquals(listOf("netease:2000", "netease:2001", "netease:2002"), attemptedTracks)
        assertEquals(3, guard.consecutiveFailureCount)
        assertTrue(guard.hasFailedInCurrentBurst("netease:2000"))
    }

    @Test
    fun singleSongPlaylist_stopsImmediatelyOnFirstFailure() {
        val guard = PlaybackSkipGuard(hardMaxSkips = 10)

        val canContinue = guard.recordFailureAndCanContinue("netease:999", playlistSize = 1)

        assertFalse(canContinue)
        assertEquals(1, guard.consecutiveFailureCount)
    }

    @Test
    fun duplicateTrackKeyInSameBurst_stopsImmediatelyWithoutRevisiting() {
        val guard = PlaybackSkipGuard(hardMaxSkips = 10)

        assertTrue(guard.recordFailureAndCanContinue("netease:1", playlistSize = 20))
        assertTrue(guard.recordFailureAndCanContinue("netease:2", playlistSize = 20))
        assertFalse(guard.recordFailureAndCanContinue("netease:1", playlistSize = 20))
    }

    @Test
    fun reset_restoresFullSkipBudgetAfterPlayableTrackSucceeds() {
        val guard = PlaybackSkipGuard(hardMaxSkips = 10)
        val playlistSize = 25

        // 先连续失败 8 首
        for (i in 0 until 8) {
            assertTrue(guard.recordFailureAndCanContinue("netease:$i", playlistSize))
        }
        assertEquals(8, guard.consecutiveFailureCount)

        // 第 9 首播放成功 -> reset 恢复完整配额
        guard.reset()
        assertEquals(0, guard.consecutiveFailureCount)
        assertFalse(guard.hasFailedInCurrentBurst("netease:0"))

        // 之后再遇到连续 VIP，仍拥有完整 10 首配额（第 1..9 次允许继续，第 10 次触发熔断）
        for (i in 0 until 9) {
            assertTrue(
                "Expected continue at attempt $i after reset",
                guard.recordFailureAndCanContinue("netease:$i", playlistSize)
            )
        }
        assertFalse(guard.recordFailureAndCanContinue("netease:9", playlistSize))
    }

    @Test
    fun nextIndex_handlesListLoopSingleLoopAndShuffle() {
        val guard = PlaybackSkipGuard()

        // LIST_LOOP: 正常前进 & 末尾回绕
        assertEquals(1, guard.nextIndex(0, 4, PlaybackRepeatMode.LIST_LOOP))
        assertEquals(0, guard.nextIndex(3, 4, PlaybackRepeatMode.LIST_LOOP))
        assertEquals(0, guard.nextIndex(-1, 4, PlaybackRepeatMode.LIST_LOOP))

        // SINGLE_LOOP: 停留在当前索引
        assertEquals(2, guard.nextIndex(2, 4, PlaybackRepeatMode.SINGLE_LOOP))
        assertEquals(0, guard.nextIndex(-1, 4, PlaybackRepeatMode.SINGLE_LOOP))

        // SHUFFLE: 命中非当前索引直接返回，命中当前索引时自动顺延避免原地踏步
        assertEquals(3, guard.nextIndex(1, 5, PlaybackRepeatMode.SHUFFLE) { 3 })
        assertEquals(2, guard.nextIndex(1, 5, PlaybackRepeatMode.SHUFFLE) { 1 })
        assertEquals(0, guard.nextIndex(4, 5, PlaybackRepeatMode.SHUFFLE) { 4 })

        // 空队列与单曲队列边界
        assertEquals(-1, guard.nextIndex(0, 0, PlaybackRepeatMode.LIST_LOOP))
        assertEquals(0, guard.nextIndex(0, 1, PlaybackRepeatMode.SHUFFLE) { 0 })
    }

    @Test
    fun previousIndex_handlesListLoopSingleLoopAndShuffle() {
        val guard = PlaybackSkipGuard()

        // LIST_LOOP & SINGLE_LOOP: 正常回退 & 头部回绕至末首
        assertEquals(1, guard.previousIndex(2, 4, PlaybackRepeatMode.LIST_LOOP))
        assertEquals(3, guard.previousIndex(0, 4, PlaybackRepeatMode.LIST_LOOP))
        assertEquals(3, guard.previousIndex(0, 4, PlaybackRepeatMode.SINGLE_LOOP))
        assertEquals(3, guard.previousIndex(-1, 4, PlaybackRepeatMode.LIST_LOOP))

        // SHUFFLE: 命中非当前索引直接返回，命中当前索引时自动回退避免原地踏步
        assertEquals(4, guard.previousIndex(1, 5, PlaybackRepeatMode.SHUFFLE) { 4 })
        assertEquals(0, guard.previousIndex(1, 5, PlaybackRepeatMode.SHUFFLE) { 1 })
        assertEquals(4, guard.previousIndex(0, 5, PlaybackRepeatMode.SHUFFLE) { 0 })

        // 空队列与单曲队列边界
        assertEquals(-1, guard.previousIndex(0, 0, PlaybackRepeatMode.LIST_LOOP))
        assertEquals(0, guard.previousIndex(0, 1, PlaybackRepeatMode.SHUFFLE) { 0 })
    }
}
