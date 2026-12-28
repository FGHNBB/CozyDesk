package com.cozydesk.app.core.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.DiagnosticsReport
import com.cozydesk.app.domain.model.MusicPlayerState
import com.cozydesk.app.domain.model.MusicSourceType
import com.cozydesk.app.domain.model.ThemeMode
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WhiteNoiseId
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/**
 * 脱敏诊断信息快照（纯 JVM 可测，结构上不包含 Cookie、账号、曲名、歌单、壁纸路径或 SAF URI）。
 */
data class DiagnosticsSnapshot(
    val appVersionName: String,
    val appVersionCode: Long,
    val androidVersion: String,
    val apiLevel: Int,
    val deviceBrand: String,
    val deviceModel: String,
    val windowWidthDp: Int,
    val windowHeightDp: Int,
    val deskScene: DeskScene,
    val isMusicPlaying: Boolean,
    val musicSourceType: MusicSourceType?,
    val enabledWhiteNoiseIds: Set<String>,
    val whiteNoiseMasterVolume: Float,
    val staticBackgroundPowerSave: Boolean,
    val isDarkMode: Boolean
)

/**
 * 脱敏诊断信息生成器与预填 GitHub Bug Issue 链接构造器。
 */
object DiagnosticsHelper {

    const val GITHUB_BUG_ISSUE_BASE_URL: String = "https://github.com/FGHNBB/CozyDesk/issues/new"
    const val GITHUB_BUG_ISSUE_TEMPLATE: String = "bug_report.yml"
    const val REDACTED_CUSTOM_WALLPAPER_LABEL: String = "自定义壁纸（本地路径已脱敏）"

    /**
     * 纯 JVM 生成脱敏 Markdown 诊断块及预填 GitHub Bug Issue URL。
     */
    fun buildDiagnosticsReport(snapshot: DiagnosticsSnapshot): DiagnosticsReport {
        val versionName = snapshot.appVersionName.cleanSingleLine().ifBlank { "unknown" }
        val androidVersion = snapshot.androidVersion.cleanSingleLine().ifBlank { "unknown" }
        val brand = snapshot.deviceBrand.cleanSingleLine().ifBlank { "unknown" }
        val model = snapshot.deviceModel.cleanSingleLine().ifBlank { "unknown" }

        val sceneText = if (snapshot.deskScene == DeskScene.CUSTOM_WALLPAPER) {
            REDACTED_CUSTOM_WALLPAPER_LABEL
        } else {
            "${snapshot.deskScene.displayName} (${snapshot.deskScene.id})"
        }

        val sourceText = when (snapshot.musicSourceType) {
            MusicSourceType.LOCAL -> "本地"
            MusicSourceType.NETEASE -> "网易云"
            null -> "空闲"
        }
        val playbackText = when {
            snapshot.isMusicPlaying -> "播放中"
            snapshot.musicSourceType != null -> "已暂停"
            else -> "空闲"
        }

        val whiteNoiseIds = snapshot.enabledWhiteNoiseIds
            .asSequence()
            .map { it.trim() }
            .filter { WhiteNoiseId.fromId(it) != null }
            .sorted()
            .toList()
        val whiteNoiseText = if (whiteNoiseIds.isEmpty()) "无" else whiteNoiseIds.joinToString(", ")
        val masterVolumePercent = (
            if (snapshot.whiteNoiseMasterVolume.isFinite()) {
                snapshot.whiteNoiseMasterVolume.coerceIn(0f, 1f)
            } else {
                0f
            } * 100f
            ).roundToInt()

        val markdown = buildString {
            appendLine("### CozyDesk 脱敏诊断信息")
            appendLine("- **App 版本**: $versionName (${snapshot.appVersionCode})")
            appendLine("- **Android / API**: Android $androidVersion (API ${snapshot.apiLevel})")
            appendLine("- **设备**: $brand $model")
            appendLine("- **窗口尺寸**: ${snapshot.windowWidthDp.coerceAtLeast(0)} x ${snapshot.windowHeightDp.coerceAtLeast(0)} dp")
            appendLine("- **当前场景**: $sceneText")
            appendLine("- **暗色模式**: ${if (snapshot.isDarkMode) "开启" else "关闭"}")
            appendLine("- **省电静态背景**: ${if (snapshot.staticBackgroundPowerSave) "开启" else "关闭"}")
            appendLine("- **音乐状态**: $playbackText")
            appendLine("- **音源类型**: $sourceText")
            append("- **白噪音通道**: $whiteNoiseText（总音量 ${masterVolumePercent}%）")
        }

        val deviceSummary = "$brand $model / Android $androidVersion (API ${snapshot.apiLevel}) / CozyDesk $versionName (${snapshot.appVersionCode})"
        val githubIssueUrl = buildString {
            append(GITHUB_BUG_ISSUE_BASE_URL)
            append("?template=")
            append(encodeQueryValue(GITHUB_BUG_ISSUE_TEMPLATE))
            append("&device=")
            append(encodeQueryValue(deviceSummary))
            append("&diagnostics=")
            append(encodeQueryValue(markdown))
        }

        return DiagnosticsReport(
            markdown = markdown,
            githubIssueUrl = githubIssueUrl
        )
    }

    /**
     * 从 Android Context 与实时状态采集脱敏诊断快照。
     */
    fun collectSnapshot(
        context: Context,
        preferences: UserPreferences,
        windowWidthDp: Int,
        windowHeightDp: Int,
        isMusicPlaying: Boolean,
        musicSourceType: MusicSourceType?
    ): DiagnosticsSnapshot {
        val (versionName, versionCode) = readPackageVersion(context)
        return DiagnosticsSnapshot(
            appVersionName = versionName,
            appVersionCode = versionCode,
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            apiLevel = Build.VERSION.SDK_INT,
            deviceBrand = Build.BRAND.orEmpty(),
            deviceModel = Build.MODEL.orEmpty(),
            windowWidthDp = windowWidthDp,
            windowHeightDp = windowHeightDp,
            deskScene = preferences.deskScene,
            isMusicPlaying = isMusicPlaying,
            musicSourceType = musicSourceType,
            enabledWhiteNoiseIds = preferences.enabledWhiteNoises,
            whiteNoiseMasterVolume = preferences.whiteNoiseMasterVolume,
            staticBackgroundPowerSave = preferences.staticBackgroundPowerSave,
            isDarkMode = preferences.themeMode == ThemeMode.NIGHT
        )
    }

    /**
     * 便捷重载：直接从 [MusicPlayerState] 脱敏提取播放状态与音源类型（绝不读取曲名或歌单信息）。
     */
    fun collectSnapshot(
        context: Context,
        preferences: UserPreferences,
        windowWidthDp: Int,
        windowHeightDp: Int,
        musicPlayerState: MusicPlayerState
    ): DiagnosticsSnapshot {
        val sourceType = when {
            musicPlayerState.currentTrack?.source == TrackSource.NETEASE -> MusicSourceType.NETEASE
            musicPlayerState.currentTrack?.source == TrackSource.LOCAL -> MusicSourceType.LOCAL
            musicPlayerState.isPlaying -> musicPlayerState.source
            else -> null
        }
        return collectSnapshot(
            context = context,
            preferences = preferences,
            windowWidthDp = windowWidthDp,
            windowHeightDp = windowHeightDp,
            isMusicPlaying = musicPlayerState.isPlaying,
            musicSourceType = sourceType
        )
    }

    private fun readPackageVersion(context: Context): Pair<String, Long> {
        return runCatching {
            val pm = context.packageManager
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val name = packageInfo.versionName.orEmpty().ifBlank { "unknown" }
            val code = packageInfo.longVersionCode
            name to code
        }.getOrDefault("unknown" to 0L)
    }

    private fun String.cleanSingleLine(): String =
        replace('\n', ' ').replace('\r', ' ').trim()

    private fun encodeQueryValue(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
