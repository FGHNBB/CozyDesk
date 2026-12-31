package com.cozydesk.app.data.repository

import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.SongLyrics
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 网易云歌词持久化缓存存储契约（纯 Kotlin，便于 JVM 单元测试与替换实现）。
 */
interface LyricsCacheStore {
    fun get(songId: Long): SongLyrics?
    fun put(lyrics: SongLyrics)
    fun clear()
}

@Serializable
private data class CachedLyricLineDto(
    val timestampMs: Long,
    val text: String,
    val translation: String? = null
)

@Serializable
private data class CachedSongLyricsDto(
    val songId: Long,
    val lines: List<CachedLyricLineDto> = emptyList(),
    val hasTranslation: Boolean = false,
    val isInstrumental: Boolean = false
)

/**
 * 网易云歌词离线磁盘缓存：按 `songId` 以 JSON 文件持久化至本地目录（如 `filesDir/lyrics_cache`）。
 *
 * - 读写异常静默降级为未命中/忽略，绝不阻断播放或抛出崩溃；
 * - 写入采用临时文件原子替换策略，避免并发读写或中途退出导致半截损坏 JSON。
 */
class LyricsDiskCache(
    private val cacheDir: File
) : LyricsCacheStore {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun get(songId: Long): SongLyrics? {
        if (songId <= 0L) return null
        synchronized(lock) {
            val file = cacheFileFor(songId)
            if (!file.isFile || !file.canRead()) return null
            return runCatching {
                val raw = file.readText(Charsets.UTF_8)
                val dto = json.decodeFromString<CachedSongLyricsDto>(raw)
                if (dto.songId != songId) return null
                SongLyrics(
                    songId = dto.songId,
                    lines = dto.lines.map { line ->
                        LyricLine(
                            timestampMs = line.timestampMs,
                            text = line.text,
                            translation = line.translation
                        )
                    },
                    hasTranslation = dto.hasTranslation,
                    isInstrumental = dto.isInstrumental
                )
            }.getOrNull()
        }
    }

    override fun put(lyrics: SongLyrics) {
        if (lyrics.songId <= 0L) return
        synchronized(lock) {
            runCatching {
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }
                val dto = CachedSongLyricsDto(
                    songId = lyrics.songId,
                    lines = lyrics.lines.map { line ->
                        CachedLyricLineDto(
                            timestampMs = line.timestampMs,
                            text = line.text,
                            translation = line.translation
                        )
                    },
                    hasTranslation = lyrics.hasTranslation,
                    isInstrumental = lyrics.isInstrumental
                )
                val encoded = json.encodeToString(dto)
                val target = cacheFileFor(lyrics.songId)
                val tmp = File(cacheDir, "${target.name}.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    override fun clear() {
        synchronized(lock) {
            runCatching {
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.startsWith(FILE_PREFIX)) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun cacheFileFor(songId: Long): File =
        File(cacheDir, "${FILE_PREFIX}${songId}${FILE_SUFFIX}")

    companion object {
        const val CACHE_DIR_NAME: String = "lyrics_cache"
        private const val FILE_PREFIX: String = "lyric_"
        private const val FILE_SUFFIX: String = ".json"
    }
}
