package com.cozydesk.app.data.remote.netease

import com.cozydesk.app.domain.model.LyricColorPreset
import com.cozydesk.app.domain.model.LyricFontFamily
import com.cozydesk.app.domain.model.LyricFontWeight
import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.NeteaseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseLyricsParserTest {

    @Test
    fun parseLrcLines_supportsCentisecondsMillisecondsColonAndPlainTimestamps() {
        val raw = """
            [00:05.12]两位厘秒
            [00:10.345]三位毫秒
            [01:02:50]冒号分隔
            [02:03]无小数部分
            [00:01.5]一位小数
        """.trimIndent()

        val lines = NeteaseResponseParser.parseLrcLines(raw)
        assertEquals(5, lines.size)
        assertEquals(1_500L to "一位小数", lines[0])
        assertEquals(5_120L to "两位厘秒", lines[1])
        assertEquals(10_345L to "三位毫秒", lines[2])
        assertEquals(62_500L to "冒号分隔", lines[3])
        assertEquals(123_000L to "无小数部分", lines[4])
    }

    @Test
    fun parseLrcLines_expandsMultiTimestampLineAndSortsChronologically() {
        val raw = """
            [01:30.00][00:20.00]副歌重复句
            [00:10.00]前奏开场句
        """.trimIndent()

        val lines = NeteaseResponseParser.parseLrcLines(raw)
        assertEquals(3, lines.size)
        assertEquals(10_000L to "前奏开场句", lines[0])
        assertEquals(20_000L to "副歌重复句", lines[1])
        assertEquals(90_000L to "副歌重复句", lines[2])
    }

    @Test
    fun parseLrcLines_filtersMetadataTagsAndBlankLines() {
        val raw = """
            [ti:Rainy Study Night]
            [ar:Cozy Artist]
            [al:Warm Desk]
            [by:Transcriber]
            [offset:500]
            [00:00.00]
            [00:04.20]   
            [00:08.00]第一句有效歌词
            纯文本无时间戳应忽略
        """.trimIndent()

        val lines = NeteaseResponseParser.parseLrcLines(raw)
        assertEquals(listOf(8_000L to "第一句有效歌词"), lines)
    }

    @Test
    fun mergeBilingualLyrics_matchesWithinToleranceAndRejectsFarTimestamps() {
        val original = listOf(
            10_000L to "Hello rain",
            20_000L to "Warm lamp glows",
            30_000L to "No match line"
        )
        val translation = listOf(
            10_150L to "你好，雨声",
            19_860L to "暖灯微亮",
            30_151L to "超出容差不匹配"
        )

        val merged = NeteaseResponseParser.mergeBilingualLyrics(original, translation)
        assertEquals(3, merged.size)
        assertEquals("你好，雨声", merged[0].translation)
        assertEquals("暖灯微亮", merged[1].translation)
        assertNull(merged[2].translation)
    }

    @Test
    fun mergeBilingualLyrics_deduplicatesIdenticalTranslationIgnoringCase() {
        val original = listOf(
            5_000L to "La la la",
            9_000L to "Starlight"
        )
        val translation = listOf(
            5_000L to "la la la",
            9_000L to "  STARLIGHT  "
        )

        val merged = NeteaseResponseParser.mergeBilingualLyrics(original, translation)
        assertEquals(2, merged.size)
        assertNull(merged[0].translation)
        assertNull(merged[1].translation)
    }

    @Test
    fun parseSongLyrics_parsesBilingualJsonResponse() {
        val json = """
            {
              "code": 200,
              "lrc": {
                "lyric": "[ti:Night Walk]\n[00:12.00]Walking under soft rain\n[00:18.50]Keep the warm light on"
              },
              "tlyric": {
                "lyric": "[00:12.08]漫步在温柔细雨中\n[00:18.50]让暖光一直亮着"
              }
            }
        """.trimIndent()

        val result = NeteaseResponseParser.parseSongLyrics(songId = 42L, rawJson = json)
        assertTrue(result is NeteaseResult.Success)
        val lyrics = (result as NeteaseResult.Success).data
        assertEquals(42L, lyrics.songId)
        assertTrue(lyrics.hasTranslation)
        assertFalse(lyrics.isInstrumental)
        assertEquals(2, lyrics.lines.size)
        assertEquals("Walking under soft rain", lyrics.lines[0].text)
        assertEquals("漫步在温柔细雨中", lyrics.lines[0].translation)
        assertEquals("让暖光一直亮着", lyrics.lines[1].translation)
    }

    @Test
    fun parseSongLyrics_setsHasTranslationFalseWhenTranslationsAreOnlyDuplicates() {
        val json = """
            {
              "code": 200,
              "lrc": { "lyric": "[00:01.00]Ooh yeah" },
              "tlyric": { "lyric": "[00:01.00]ooh yeah" }
            }
        """.trimIndent()

        val lyrics = (NeteaseResponseParser.parseSongLyrics(7L, json) as NeteaseResult.Success).data
        assertFalse(lyrics.hasTranslation)
        assertFalse(lyrics.isInstrumental)
        assertNull(lyrics.lines.first().translation)
    }

    @Test
    fun parseSongLyrics_detectsInstrumentalForNoLyricFlagAndEmptyLrc() {
        val noLyricJson = """{"code":200,"nolyric":true}"""
        val noLyric = (NeteaseResponseParser.parseSongLyrics(100L, noLyricJson) as NeteaseResult.Success).data
        assertTrue(noLyric.isInstrumental)
        assertFalse(noLyric.hasTranslation)
        assertTrue(noLyric.lines.isEmpty())

        val emptyLrcJson = """{"code":200,"lrc":{"lyric":"[ti:Piano]\n[ar:Desk]"}}"""
        val emptyLrc = (NeteaseResponseParser.parseSongLyrics(101L, emptyLrcJson) as NeteaseResult.Success).data
        assertTrue(emptyLrc.isInstrumental)
        assertTrue(emptyLrc.lines.isEmpty())
    }

    @Test
    fun parseSongLyrics_returnsErrorOnRiskControlAndMalformedJson() {
        val risk = NeteaseResponseParser.parseSongLyrics(1L, """{"code":-460,"msg":"cheating"}""")
        assertTrue(risk is NeteaseResult.Error)
        assertTrue((risk as NeteaseResult.Error).isRiskControl)

        val malformed = NeteaseResponseParser.parseSongLyrics(1L, "not-json")
        assertTrue(malformed is NeteaseResult.Error)
    }

    @Test
    fun findActiveLyricIndex_handlesEmptyBeforeStartExactBetweenAndAfterEnd() {
        assertEquals(-1, NeteaseResponseParser.findActiveLyricIndex(emptyList(), 5_000L))

        val lines = listOf(
            LyricLine(5_000L, "L1"),
            LyricLine(12_000L, "L2"),
            LyricLine(20_000L, "L3")
        )
        assertEquals(-1, NeteaseResponseParser.findActiveLyricIndex(lines, 0L))
        assertEquals(-1, NeteaseResponseParser.findActiveLyricIndex(lines, 4_999L))
        assertEquals(0, NeteaseResponseParser.findActiveLyricIndex(lines, 5_000L))
        assertEquals(0, NeteaseResponseParser.findActiveLyricIndex(lines, 11_999L))
        assertEquals(1, NeteaseResponseParser.findActiveLyricIndex(lines, 12_000L))
        assertEquals(1, NeteaseResponseParser.findActiveLyricIndex(lines, 19_500L))
        assertEquals(2, NeteaseResponseParser.findActiveLyricIndex(lines, 20_000L))
        assertEquals(2, NeteaseResponseParser.findActiveLyricIndex(lines, 999_999L))
    }

    @Test
    fun lyricStyleConfig_sanitizedClampsBoundsAndNonFiniteValues() {
        val tooLow = LyricStyleConfig(fontSizeSp = 4f, alpha = 0.05f).sanitized()
        assertEquals(LyricStyleConfig.MIN_FONT_SIZE_SP, tooLow.fontSizeSp, 0.001f)
        assertEquals(LyricStyleConfig.MIN_ALPHA, tooLow.alpha, 0.001f)

        val tooHigh = LyricStyleConfig(fontSizeSp = 99f, alpha = 2.5f).sanitized()
        assertEquals(LyricStyleConfig.MAX_FONT_SIZE_SP, tooHigh.fontSizeSp, 0.001f)
        assertEquals(LyricStyleConfig.MAX_ALPHA, tooHigh.alpha, 0.001f)

        val nonFinite = LyricStyleConfig(fontSizeSp = Float.NaN, alpha = Float.POSITIVE_INFINITY).sanitized()
        assertEquals(LyricStyleConfig.DEFAULT_FONT_SIZE_SP, nonFinite.fontSizeSp, 0.001f)
        assertEquals(LyricStyleConfig.DEFAULT_ALPHA, nonFinite.alpha, 0.001f)
    }

    @Test
    fun lyricStyleEnums_fallbackSafelyAndAvoidPureWhiteOrBlack() {
        assertEquals(LyricFontFamily.DEFAULT, LyricFontFamily.fromName("UNKNOWN"))
        assertEquals(LyricFontFamily.SERIF, LyricFontFamily.fromName("serif"))
        assertEquals(LyricFontWeight.MEDIUM, LyricFontWeight.fromName(null))
        assertEquals(LyricFontWeight.BOLD, LyricFontWeight.fromName("BOLD"))
        assertEquals(LyricColorPreset.THEME_PRIMARY, LyricColorPreset.fromName("INVALID"))
        assertEquals(LyricColorPreset.SAGE_GREEN, LyricColorPreset.fromName("sage_green"))

        for (preset in LyricColorPreset.entries) {
            assertNotEquals(0xFFFFFFFFL, preset.dayHex)
            assertNotEquals(0xFFFFFFFFL, preset.nightHex)
            assertNotEquals(0xFF000000L, preset.dayHex)
            assertNotEquals(0xFF000000L, preset.nightHex)
            assertNotEquals(0xFFFFFFFFL, preset.swatchHex)
            assertNotEquals(0xFF000000L, preset.swatchHex)
        }
    }
}
