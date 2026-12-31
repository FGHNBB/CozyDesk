package com.cozydesk.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.cozydesk.app.data.remote.netease.NeteaseResponseParser
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 本地音乐同步歌词读取器：
 * - 当播放本地 SAF 曲目时，在同目录查找同名 `.lrc` 文件；
 * - 按 `UTF-8 BOM -> UTF-16 BOM -> 严格 UTF-8 -> GB18030 -> GBK -> UTF-16` 链式解码避免中文乱码；
 * - 复用 [NeteaseResponseParser.parseLrcLines] 解析时间戳，缺失或读取失败时静默返回 `null` 不报错。
 */
class LocalLyricsReader(
    context: Context
) {
    private val appContext: Context = context.applicationContext

    suspend fun loadLyricsForTrack(track: AudioTrack): SongLyrics? = withContext(Dispatchers.IO) {
        if (track.source != TrackSource.LOCAL || track.uri.isBlank()) return@withContext null

        val trackUri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: return@withContext null
        val bytes = when (trackUri.scheme?.lowercase()) {
            "file" -> readSiblingLrcFromFileUri(trackUri)
            else -> readSiblingLrcFromSaf(trackUri, track)
        } ?: return@withContext null

        parseLocalLrcBytes(bytes = bytes, trackId = track.id)
    }

    private fun readSiblingLrcFromFileUri(trackUri: Uri): ByteArray? = runCatching {
        val audioPath = trackUri.path ?: return null
        val audioFile = File(audioPath)
        val parentDir = audioFile.parentFile ?: return null
        val siblings = parentDir.list()?.toList().orEmpty()
        val matchedName = findMatchingLrcFileName(audioFile.name, siblings) ?: return null
        val lrcFile = File(parentDir, matchedName)
        if (!lrcFile.isFile || !lrcFile.canRead() || lrcFile.length() > MAX_LRC_BYTES) return null
        lrcFile.readBytes()
    }.getOrNull()

    private fun readSiblingLrcFromSaf(trackUri: Uri, track: AudioTrack): ByteArray? = runCatching {
        val folderUriStr = track.folderUri
        if (folderUriStr.isBlank() || folderUriStr == LocalMusicRepository.SINGLE_IMPORTS_FOLDER_URI) {
            return null
        }

        val treeUri = Uri.parse(folderUriStr)
        val rootDir = DocumentFile.fromTreeUri(appContext, treeUri) ?: return null
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) return null

        val audioFileName = resolveAudioDisplayName(trackUri) ?: return null
        val targetDir = resolveContainingDirectory(rootDir, treeUri, trackUri) ?: rootDir
        val lrcDoc = findSiblingLrcDocument(targetDir, audioFileName) ?: return null
        if (!lrcDoc.exists() || !lrcDoc.isFile || !lrcDoc.canRead()) return null
        if (lrcDoc.length() > MAX_LRC_BYTES) return null

        appContext.contentResolver.openInputStream(lrcDoc.uri)?.use { stream ->
            stream.readBytes()
        }
    }.getOrNull()

    private fun resolveAudioDisplayName(trackUri: Uri): String? {
        runCatching {
            appContext.contentResolver.query(
                trackUri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
        }
        return DocumentFile.fromSingleUri(appContext, trackUri)?.name?.takeIf { it.isNotBlank() }
            ?: trackUri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    /**
     * 通过 SAF Document ID 相对路径直接定位曲目所在子目录，避免全目录树递归扫描。
     */
    private fun resolveContainingDirectory(
        rootDir: DocumentFile,
        treeUri: Uri,
        trackUri: Uri
    ): DocumentFile? {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        val trackDocId = runCatching { DocumentsContract.getDocumentId(trackUri) }.getOrNull()
        if (treeDocId.isNullOrBlank() || trackDocId.isNullOrBlank()) return rootDir
        if (!trackDocId.startsWith(treeDocId)) return rootDir

        val relative = trackDocId.removePrefix(treeDocId).trimStart('/')
        val segments = relative.split('/').filter { it.isNotBlank() }
        if (segments.size <= 1) return rootDir

        var current: DocumentFile = rootDir
        for (i in 0 until segments.lastIndex) {
            val child = current.findFile(segments[i]) ?: return rootDir
            if (!child.isDirectory) return rootDir
            current = child
        }
        return current
    }

    private fun findSiblingLrcDocument(
        directory: DocumentFile,
        audioFileName: String
    ): DocumentFile? {
        val baseName = baseNameWithoutExtension(audioFileName)
        if (baseName.isBlank()) return null

        // 优先 O(1) 精确查找常见小写后缀，再回退大小写不敏感匹配
        directory.findFile("$baseName.lrc")?.takeIf { it.isFile }?.let { return it }
        val targetLower = "$baseName.lrc".lowercase()
        return directory.listFiles().firstOrNull { file ->
            file.isFile && file.name?.lowercase() == targetLower
        }
    }

    companion object {
        private const val MAX_LRC_BYTES: Long = 2L * 1024L * 1024L

        /**
         * 提取去除最后一个扩展名后的基础文件名（如 `"晴天.flac"` -> `"晴天"`）。
         */
        fun baseNameWithoutExtension(fileName: String): String {
            val clean = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
            val dotIndex = clean.lastIndexOf('.')
            return if (dotIndex > 0) clean.substring(0, dotIndex) else clean
        }

        /**
         * 在同目录文件名集合中大小写不敏感地查找与音频文件同名的 `.lrc` 文件。
         */
        fun findMatchingLrcFileName(
            audioFileName: String,
            siblingFileNames: Iterable<String>
        ): String? {
            val baseName = baseNameWithoutExtension(audioFileName)
            if (baseName.isBlank()) return null
            val expected = "$baseName.lrc"
            return siblingFileNames.firstOrNull { it.equals(expected, ignoreCase = true) }
        }

        /**
         * 多编码自动回退解码 LRC 字节流：
         * 1. BOM 识别：UTF-8 BOM / UTF-16LE BOM / UTF-16BE BOM；
         * 2. 无 BOM 严格校验顺序：UTF-8 -> GB18030 -> GBK -> UTF-16；
         * 3. 兜底宽容 UTF-8，确保绝不抛出异常。
         */
        fun decodeLrcBytes(bytes: ByteArray): String {
            if (bytes.isEmpty()) return ""

            // UTF-8 BOM: EF BB BF
            if (bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte()
            ) {
                return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            }

            // UTF-16LE BOM: FF FE
            if (bytes.size >= 2 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xFE.toByte()
            ) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }

            // UTF-16BE BOM: FE FF
            if (bytes.size >= 2 &&
                bytes[0] == 0xFE.toByte() &&
                bytes[1] == 0xFF.toByte()
            ) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }

            val candidateCharsets = buildList<Charset> {
                add(Charsets.UTF_8)
                runCatching { Charset.forName("GB18030") }.getOrNull()?.let(::add)
                runCatching { Charset.forName("GBK") }.getOrNull()?.let(::add)
                add(Charsets.UTF_16)
            }

            for (charset in candidateCharsets) {
                val decoded = tryStrictDecode(bytes, charset)
                if (decoded != null) return decoded
            }

            return String(bytes, Charsets.UTF_8)
        }

        /**
         * 解码并解析本地 `.lrc` 字节流为 [SongLyrics]；无有效时间轴歌词行时返回 `null`。
         */
        fun parseLocalLrcBytes(bytes: ByteArray, trackId: Long = 0L): SongLyrics? {
            if (bytes.isEmpty()) return null
            val rawText = decodeLrcBytes(bytes)
            val parsedLines = NeteaseResponseParser.parseLrcLines(rawText)
            if (parsedLines.isEmpty()) return null
            return SongLyrics(
                songId = trackId,
                lines = parsedLines.map { (timestampMs, text) ->
                    LyricLine(timestampMs = timestampMs, text = text)
                },
                hasTranslation = false,
                isInstrumental = false
            )
        }

        private fun tryStrictDecode(bytes: ByteArray, charset: Charset): String? = runCatching {
            val decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()
    }
}
