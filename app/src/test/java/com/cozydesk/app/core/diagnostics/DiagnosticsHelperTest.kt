package com.cozydesk.app.core.diagnostics

import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.WhiteNoiseId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class DiagnosticsHelperTest {

    @Test
    fun buildDiagnosticsReport_formatsSanitizedMarkdownAndPrefilledGitHubBugUrl() {
        val snapshot = DiagnosticsSnapshot(
            appVersionName = "1.0.0-beta",
            appVersionCode = 10000L,
            androidVersion = "15",
            apiLevel = 35,
            deviceBrand = "OPPO",
            deviceModel = "OPD2409",
            windowWidthDp = 1280,
            windowHeightDp = 800,
            deskScene = DeskScene.RAINY_LAMP,
            isMusicPlaying = true,
            musicSourceType = MusicSourceType.NETEASE,
            enabledWhiteNoiseIds = setOf(WhiteNoiseId.RAIN.id, WhiteNoiseId.FIREPLACE.id, "invalid_id"),
            whiteNoiseMasterVolume = 0.65f,
            staticBackgroundPowerSave = true,
            isDarkMode = true
        )

        val report = DiagnosticsHelper.buildDiagnosticsReport(snapshot)

        assertTrue(report.markdown.contains("### CozyDesk 脱敏诊断信息"))
        assertTrue(report.markdown.contains("1.0.0-beta (10000)"))
        assertTrue(report.markdown.contains("Android 15 (API 35)"))
        assertTrue(report.markdown.contains("OPPO OPD2409"))
        assertTrue(report.markdown.contains("1280 x 800 dp"))
        assertTrue(report.markdown.contains("${DeskScene.RAINY_LAMP.displayName} (${DeskScene.RAINY_LAMP.id})"))
        assertTrue(report.markdown.contains("暗色模式**: 开启"))
        assertTrue(report.markdown.contains("省电静态背景**: 开启"))
        assertTrue(report.markdown.contains("音乐状态**: 播放中"))
        assertTrue(report.markdown.contains("音源类型**: 网易云"))
        assertTrue(report.markdown.contains("fireplace, rain（总音量 65%）"))
        assertFalse(report.markdown.contains("invalid_id"))

        // 验证 GitHub Bug Issue 预填 URL 结构与参数解码一致性
        assertTrue(
            report.githubIssueUrl.startsWith(
                "https://github.com/FGHNBB/CozyDesk/issues/new?template=bug_report.yml&"
            )
        )
        val params = parseQueryParams(report.githubIssueUrl)
        assertEquals("bug_report.yml", params["template"])
        assertEquals(
            "OPPO OPD2409 / Android 15 (API 35) / CozyDesk 1.0.0-beta (10000)",
            params["device"]
        )
        assertEquals(report.markdown, params["diagnostics"])
    }

    @Test
    fun buildDiagnosticsReport_redactsCustomWallpaperAndNeverLeaksSensitiveTokens() {
        val snapshot = DiagnosticsSnapshot(
            appVersionName = "1.0.0-beta",
            appVersionCode = 10000L,
            androidVersion = "15",
            apiLevel = 35,
            deviceBrand = "OPPO",
            deviceModel = "Pad 5 Pro",
            windowWidthDp = 1120,
            windowHeightDp = 700,
            deskScene = DeskScene.CUSTOM_WALLPAPER,
            isMusicPlaying = false,
            musicSourceType = MusicSourceType.LOCAL,
            enabledWhiteNoiseIds = emptySet(),
            whiteNoiseMasterVolume = 0f,
            staticBackgroundPowerSave = false,
            isDarkMode = false
        )

        val report = DiagnosticsHelper.buildDiagnosticsReport(snapshot)
        val combined = "${report.markdown}\n${report.githubIssueUrl}"
        val lowered = combined.lowercase()

        // 自定义壁纸必须展示脱敏占位文案，绝不含本地文件路径
        assertTrue(report.markdown.contains(DiagnosticsHelper.REDACTED_CUSTOM_WALLPAPER_LABEL))
        assertTrue(report.markdown.contains("音乐状态**: 已暂停"))
        assertTrue(report.markdown.contains("音源类型**: 本地"))
        assertTrue(report.markdown.contains("白噪音通道**: 无（总音量 0%）"))

        // 硬性安全断言：绝不含 Cookie、MUSIC_U、壁纸路径或 SAF URI
        assertFalse(combined.contains("MUSIC_U"))
        assertFalse(combined.contains("neteaseCookies"))
        assertFalse(lowered.contains("cookie"))
        assertFalse(combined.contains("/data/user/"))
        assertFalse(combined.contains("/storage/emulated/"))
        assertFalse(combined.contains("custom_wallpapers"))
        assertFalse(combined.contains("content://"))
    }

    @Test
    fun buildDiagnosticsReport_idlePlaybackShowsIdleStatus() {
        val snapshot = DiagnosticsSnapshot(
            appVersionName = "",
            appVersionCode = 0L,
            androidVersion = "",
            apiLevel = 34,
            deviceBrand = "Generic\nBrand",
            deviceModel = "Tablet\rModel",
            windowWidthDp = -10,
            windowHeightDp = 600,
            deskScene = DeskScene.AFTERNOON_SUN,
            isMusicPlaying = false,
            musicSourceType = null,
            enabledWhiteNoiseIds = emptySet(),
            whiteNoiseMasterVolume = Float.NaN,
            staticBackgroundPowerSave = false,
            isDarkMode = false
        )

        val report = DiagnosticsHelper.buildDiagnosticsReport(snapshot)

        assertTrue(report.markdown.contains("App 版本**: unknown (0)"))
        assertTrue(report.markdown.contains("设备**: Generic Brand Tablet Model"))
        assertTrue(report.markdown.contains("窗口尺寸**: 0 x 600 dp"))
        assertTrue(report.markdown.contains("音乐状态**: 空闲"))
        assertTrue(report.markdown.contains("音源类型**: 空闲"))
        assertTrue(report.markdown.contains("总音量 0%"))
    }

    private fun parseQueryParams(url: String): Map<String, String> {
        val rawQuery = URI(url).rawQuery.orEmpty()
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split("&").associate { pair ->
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val rawValue = if (idx >= 0) pair.substring(idx + 1) else ""
            URLDecoder.decode(key, StandardCharsets.UTF_8.name()) to
                URLDecoder.decode(rawValue, StandardCharsets.UTF_8.name())
        }
    }
}
