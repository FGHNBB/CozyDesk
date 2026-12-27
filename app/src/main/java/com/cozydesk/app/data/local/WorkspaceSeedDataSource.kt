package com.cozydesk.app.data.local

import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview

/**
 * 音乐播放器与白噪音占位数据源（Phase 3 / Phase 4 将替换为 Media3 与网易云 API 数据源）。
 * 主题偏好、学习任务与专注统计已在 Phase 2 迁移至 DataStore 与 Room 持久化。
 */
class WorkspaceSeedDataSource {

    fun seedMusicPlayer(): MusicPlayerPreviewState = MusicPlayerPreviewState()

    fun seedWhiteNoiseChannels(): List<WhiteNoiseChannelPreview> = listOf(
        WhiteNoiseChannelPreview(
            id = "rain",
            name = "窗外细雨",
            rawResName = "noise_rain",
            isActive = true,
            volume = 0.68f
        ),
        WhiteNoiseChannelPreview(
            id = "fireplace",
            name = "壁炉木柴",
            rawResName = "noise_fireplace",
            isActive = true,
            volume = 0.45f
        ),
        WhiteNoiseChannelPreview(
            id = "cafe",
            name = "咖啡馆",
            rawResName = "noise_cafe",
            isActive = false,
            volume = 0.50f
        ),
        WhiteNoiseChannelPreview(
            id = "library",
            name = "翻书微响",
            rawResName = "noise_library",
            isActive = false,
            volume = 0.40f
        ),
        WhiteNoiseChannelPreview(
            id = "wind",
            name = "松林晚风",
            rawResName = "noise_wind",
            isActive = false,
            volume = 0.55f
        ),
        WhiteNoiseChannelPreview(
            id = "clock",
            name = "老座钟",
            rawResName = "noise_clock",
            isActive = false,
            volume = 0.35f
        )
    )
}
