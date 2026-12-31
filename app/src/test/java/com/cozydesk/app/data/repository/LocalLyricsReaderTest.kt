package com.cozydesk.app.data.repository

import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.SongLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset

class LocalLyricsReaderTest {

    @Test
    fun decodeAndParse_supportsUtf8WithBomAndWithoutBom() {
        val lrc = "[00:01.20]晴天微风拂过书桌\n[00:05.50]翻开笔记本继续专注\n"
        val utf8Bytes = lrc.toByteArray(Charsets.UTF_8)
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + utf8Bytes

        val fromUtf8 = LocalLyricsReader.parseLocalLrcBytes(utf8Bytes, trackId = 11L)
        val fromBom = LocalLyricsReader.parseLocalLrcBytes(utf8BomBytes, trackId = 12L)

        assertNotNull(fromUtf8)
        assertNotNull(fromBom)
        assertEquals(2, fromUtf8!!.lines.size)
        assertEquals("晴天微风拂过书桌", fromUtf8.lines[0].text)
        assertEquals(1200L, fromUtf8.lines[0].timestampMs)
        assertEquals("翻开笔记本继续专注", fromBom!!.lines[1].text)
        assertEquals(5500L, fromBom.lines[1].timestampMs)
    }

    @Test
    fun decodeAndParse_supportsGb18030AndGbkWithoutMojibake() {
        val lrc = "[ti:夜曲]\n[00:10.00]为你弹奏肖邦的夜曲\n[00:14.25]纪念我死去的爱情\n"
        val gb18030Bytes = lrc.toByteArray(Charset.forName("GB18030"))
        val gbkBytes = lrc.toByteArray(Charset.forName("GBK"))

        val fromGb18030 = LocalLyricsReader.parseLocalLrcBytes(gb18030Bytes, trackId = 21L)
        val fromGbk = LocalLyricsReader.parseLocalLrcBytes(gbkBytes, trackId = 22L)

        assertNotNull(fromGb18030)
        assertNotNull(fromGbk)
        assertEquals(
            listOf(
                LyricLine(10_000L, "为你弹奏肖邦的夜曲"),
                LyricLine(14_250L, "纪念我死去的爱情")
            ),
            fromGb18030!!.lines
        )
        assertEquals(fromGb18030.lines, fromGbk!!.lines)
    }

    @Test
    fun decodeAndParse_supportsUtf16LeAndUtf16BeWithBom() {
        val lrc = "[00:03.00]雨滴敲打窗台\n"
        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + lrc.toByteArray(Charsets.UTF_16LE)
        val utf16Be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + lrc.toByteArray(Charsets.UTF_16BE)

        val parsedLe = LocalLyricsReader.parseLocalLrcBytes(utf16Le, trackId = 31L)
        val parsedBe = LocalLyricsReader.parseLocalLrcBytes(utf16Be, trackId = 32L)

        assertEquals("雨滴敲打窗台", parsedLe?.lines?.singleOrNull()?.text)
        assertEquals("雨滴敲打窗台", parsedBe?.lines?.singleOrNull()?.text)
    }

    @Test
    fun parseLocalLrcBytes_returnsNullForEmptyOrUntimedText() {
        assertNull(LocalLyricsReader.parseLocalLrcBytes(ByteArray(0)))
        assertNull(LocalLyricsReader.parseLocalLrcBytes("纯文本无时间戳".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun siblingMatching_handlesExtensionsAndCaseInsensitivity() {
        assertEquals("my.favorite.song", LocalLyricsReader.baseNameWithoutExtension("my.favorite.song.flac"))
        assertEquals(
            "River Flows In You.LRC",
            LocalLyricsReader.findMatchingLrcFileName(
                audioFileName = "River Flows In You.mp3",
                siblingFileNames = listOf("other.lrc", "River Flows In You.LRC", "cover.jpg")
            )
        )
        assertNull(
            LocalLyricsReader.findMatchingLrcFileName(
                audioFileName = "Missing.mp3",
                siblingFileNames = listOf("Other.lrc")
            )
        )
    }

    @Test
    fun lyricsDiskCache_persistsAndReloadsOfflineAndHandlesCorruptFile() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "cozydesk_lrc_cache_test_${System.nanoTime()}")
        try {
            val cache = LyricsDiskCache(tempDir)
            assertNull(cache.get(1001L))

            val lyrics = SongLyrics(
                songId = 1001L,
                lines = listOf(
                    LyricLine(1000L, "Hello desk", "你好书桌"),
                    LyricLine(4200L, "Stay focused", "保持专注")
                ),
                hasTranslation = true,
                isInstrumental = false
            )
            cache.put(lyrics)

            // 模拟冷启动新实例离线命中磁盘缓存
            val reopenedCache = LyricsDiskCache(tempDir)
            assertEquals(lyrics, reopenedCache.get(1001L))

            // 损坏的 JSON 文件必须静默返回 null，不抛异常
            File(tempDir, "lyric_2002.json").writeText("{corrupt_json", Charsets.UTF_8)
            assertNull(reopenedCache.get(2002L))

            reopenedCache.clear()
            assertNull(reopenedCache.get(1001L))
            assertTrue(tempDir.listFiles().orEmpty().none { it.name.startsWith("lyric_") })
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
