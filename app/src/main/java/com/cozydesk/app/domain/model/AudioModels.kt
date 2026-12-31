package com.cozydesk.app.domain.model

import kotlinx.serialization.Serializable
import java.net.URLDecoder

/**
 * 音频曲目来源（Phase 3 本地 SAF 目录 / Phase 4 网易云直连）。
 */
enum class TrackSource {
    LOCAL,
    NETEASE
}

/**
 * 本地扫描或扩展音源的音频曲目领域模型（对应 Room `audio_tracks` 表及网易云直连曲目）。
 */
data class AudioTrack(
    val id: Long = 0L,
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val folderUri: String,
    val folderName: String,
    val artworkPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val source: TrackSource = TrackSource.LOCAL,
    val neteaseId: Long? = null,
    val coverUrl: String? = null,
    val isVipOnly: Boolean = false
) {
    val formattedDuration: String
        get() = formatAudioDuration(durationMs)
}

/**
 * 已通过 SAF (ACTION_OPEN_DOCUMENT_TREE) 授权的本地音乐目录。
 * 持久化至 DataStore `authorizedMusicFolders` 时使用 `"uri|||displayName"` 编码，
 * 同时也兼容直接读取原始 tree URI 字符串并自动解析回退目录名。
 */
data class AuthorizedMusicFolder(
    val uri: String,
    val displayName: String
) {
    fun encode(): String = "$uri$DELIMITER$displayName"

    companion object {
        const val DELIMITER = "|||"

        fun decode(raw: String): AuthorizedMusicFolder {
            val delimiterIndex = raw.indexOf(DELIMITER)
            return if (delimiterIndex >= 0) {
                val uri = raw.substring(0, delimiterIndex)
                val name = raw.substring(delimiterIndex + DELIMITER.length)
                    .ifBlank { fallbackDisplayName(uri) }
                AuthorizedMusicFolder(uri = uri, displayName = name)
            } else {
                AuthorizedMusicFolder(uri = raw, displayName = fallbackDisplayName(raw))
            }
        }

        fun fallbackDisplayName(uri: String): String {
            val decoded = runCatching {
                URLDecoder.decode(uri, "UTF-8")
            }.getOrDefault(uri)
            return decoded
                .substringAfterLast('/')
                .substringAfterLast(':')
                .ifBlank { "本地文件夹" }
        }
    }
}

/**
 * 书桌音乐播放循环模式。
 */
enum class PlaybackRepeatMode(val label: String) {
    LIST_LOOP("列表循环"),
    SINGLE_LOOP("单曲循环"),
    SHUFFLE("随机播放");

    fun next(): PlaybackRepeatMode = when (this) {
        LIST_LOOP -> SINGLE_LOOP
        SINGLE_LOOP -> SHUFFLE
        SHUFFLE -> LIST_LOOP
    }
}

/**
 * 书桌音乐播放器对外暴露的实时状态。
 */
data class MusicPlayerState(
    val source: MusicSourceType = MusicSourceType.NETEASE,
    val playlist: List<AudioTrack> = emptyList(),
    val currentTrack: AudioTrack? = null,
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.LIST_LOOP,
    val volume: Float = 0.8f,
    val isScanning: Boolean = false,
    val authorizedFolders: List<AuthorizedMusicFolder> = emptyList(),
    val selectedFolderUri: String? = null,
    val localTrackCount: Int = 0,
    val activeQueueSize: Int = 0,
    val activeQueue: List<AudioTrack> = emptyList(),
    val activeQueueIndex: Int = -1,
    val priorityNextCount: Int = 0
) {
    val filteredPlaylist: List<AudioTrack>
        get() = if (selectedFolderUri.isNullOrBlank()) {
            playlist
        } else {
            playlist.filter { it.folderUri == selectedFolderUri }
        }

    val progress: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    val formattedPosition: String
        get() = formatAudioDuration(positionMs)

    val formattedDuration: String
        get() = formatAudioDuration(durationMs)

    val hasTracks: Boolean
        get() = playlist.isNotEmpty()

    /**
     * 当前是否存在可切歌的活跃播放队列（跨音源切回空 Tab 时仍保持可用）。
     */
    val hasActiveQueue: Boolean
        get() = activeQueueSize > 0 || currentTrack != null || playlist.isNotEmpty()
}

/**
 * 6 路内置环境白噪音标识与对应 `res/raw` 资源名。
 */
enum class WhiteNoiseId(
    val id: String,
    val displayName: String,
    val rawResName: String
) {
    RAIN("rain", "窗外细雨", "noise_rain"),
    FIREPLACE("fireplace", "壁炉柴火", "noise_fireplace"),
    WIND("wind", "森林微风", "noise_wind"),
    PENCIL("pencil", "铅笔书写", "noise_pencil"),
    NIGHT_CRICKETS("night_crickets", "夜间虫鸣", "noise_night_crickets"),
    CAFE("cafe", "咖啡馆", "noise_cafe");

    companion object {
        fun fromId(id: String): WhiteNoiseId? = entries.firstOrNull { it.id == id }
    }
}

/**
 * 单路白噪音音轨状态。
 */
data class WhiteNoiseTrack(
    val id: WhiteNoiseId,
    val isEnabled: Boolean = false,
    val volume: Float = 0.5f
)

/**
 * 6 路环境白噪音混音器状态。
 */
data class WhiteNoiseState(
    val tracks: List<WhiteNoiseTrack> = WhiteNoiseId.entries.map { WhiteNoiseTrack(it) },
    val masterVolume: Float = 0.7f
) {
    val activeTracks: List<WhiteNoiseTrack>
        get() = tracks.filter { it.isEnabled }

    val activeCount: Int
        get() = activeTracks.size

    val hasActiveTrack: Boolean
        get() = activeCount > 0

    val summary: String
        get() = when {
            activeTracks.isEmpty() -> "已静音"
            activeTracks.size <= 2 -> activeTracks.joinToString(" · ") { it.id.displayName }
            else -> "${activeTracks[0].id.displayName} 等 ${activeTracks.size} 路"
        }

    fun trackOf(id: WhiteNoiseId): WhiteNoiseTrack =
        tracks.firstOrNull { it.id == id } ?: WhiteNoiseTrack(id)

    fun toSnapshot(): WhiteNoiseSnapshot {
        val enabled = tracks.filter { it.isEnabled }.map { it.id.id }.toSet()
        val volumes = tracks.associate { it.id.id to it.volume.coerceIn(0f, 1f) }
        return WhiteNoiseSnapshot(
            enabledIds = enabled,
            volumes = volumes,
            masterVolume = masterVolume.coerceIn(0f, 1f)
        )
    }
}

/**
 * 白噪音混音快照（用于一键关闭/恢复以及预设槽位持久化）。
 */
@Serializable
data class WhiteNoiseSnapshot(
    val enabledIds: Set<String> = emptySet(),
    val volumes: Map<String, Float> = emptyMap(),
    val masterVolume: Float = 0.7f
) {
    val hasActiveTrack: Boolean
        get() = enabledIds.isNotEmpty()

    fun sanitized(): WhiteNoiseSnapshot? {
        val validIds = WhiteNoiseId.entries.map { it.id }.toSet()
        val cleanEnabled = enabledIds.filter { it in validIds }.toSet()
        val cleanVolumes = volumes.entries
            .filter { (id, v) -> id in validIds && v.isFinite() }
            .associate { (id, v) -> id to v.coerceIn(0f, 1f) }
        val cleanMaster = if (masterVolume.isFinite()) masterVolume.coerceIn(0f, 1f) else 0.7f
        return if (cleanEnabled.isEmpty()) {
            null
        } else {
            WhiteNoiseSnapshot(
                enabledIds = cleanEnabled,
                volumes = cleanVolumes,
                masterVolume = cleanMaster
            )
        }
    }
}

/**
 * 单槽位白噪音预设（5 槽位默认全部置空，绝不自动覆盖，仅响应用户手动「保存 / 清空」）。
 */
@Serializable
data class WhiteNoisePresetSlot(
    val index: Int,
    val enabledIds: Set<String> = emptySet(),
    val volumes: Map<String, Float> = emptyMap(),
    val masterVolume: Float = 0.7f
) {
    val isEmpty: Boolean
        get() = enabledIds.isEmpty()

    val label: String
        get() = "预设 ${index + 1}"

    val summary: String
        get() {
            if (isEmpty) return "空槽位"
            val names = WhiteNoiseId.entries
                .filter { it.id in enabledIds }
                .map { it.displayName }
            return when {
                names.isEmpty() -> "空槽位"
                names.size <= 2 -> names.joinToString(" · ")
                else -> "${names[0]} 等 ${names.size} 路"
            }
        }

    fun toSnapshot(): WhiteNoiseSnapshot? =
        WhiteNoiseSnapshot(
            enabledIds = enabledIds,
            volumes = volumes,
            masterVolume = masterVolume
        ).sanitized()

    companion object {
        const val SLOT_COUNT: Int = 5

        fun emptySlots(): List<WhiteNoisePresetSlot> =
            List(SLOT_COUNT) { index -> WhiteNoisePresetSlot(index = index) }

        fun sanitizeList(raw: List<WhiteNoisePresetSlot>): List<WhiteNoisePresetSlot> {
            val byIndex = raw.associateBy { it.index }
            return List(SLOT_COUNT) { index ->
                val item = byIndex[index]
                val clean = item?.toSnapshot()
                if (clean == null) {
                    WhiteNoisePresetSlot(index = index)
                } else {
                    WhiteNoisePresetSlot(
                        index = index,
                        enabledIds = clean.enabledIds,
                        volumes = clean.volumes,
                        masterVolume = clean.masterVolume
                    )
                }
            }
        }
    }
}

/**
 * Phase 6 左侧 NavigationRail 一级分区目标（默认进入 [DASHBOARD]）。
 */
enum class WorkspaceDestination(val label: String) {
    DASHBOARD("工作台总览"),
    FOCUS_SPACE("专注空间"),
    PLANNER("待办计划"),
    CHECK_IN("签到打卡"),
    SETTINGS("设置");

    companion object {
        val DEFAULT: WorkspaceDestination = DASHBOARD
    }
}

/**
 * 将毫秒时长格式化为 `mm:ss` 或 `h:mm:ss`。
 */
fun formatAudioDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
