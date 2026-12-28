package com.cozydesk.app.data.repository

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.cozydesk.app.data.local.dao.LocalTrackDao
import com.cozydesk.app.data.local.entity.LocalTrackEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * 本地音乐 SAF 目录/单曲导入结果摘要。
 */
data class MusicImportResult(
    val importedCount: Int,
    val skippedCount: Int,
    val folderName: String? = null,
    val errorMessage: String? = null
)

/**
 * 本地离线音乐库仓库（SAF DocumentFile 递归扫描 + MediaMetadataRetriever 元数据与封面压缩缓存 + Room 持久化）。
 */
class LocalMusicRepository(
    context: Context,
    private val localTrackDao: LocalTrackDao,
    private val preferencesRepository: UserPreferencesRepository
) {
    private val appContext: Context = context.applicationContext

    fun observeAllTracks(): Flow<List<AudioTrack>> =
        localTrackDao.observeAllTracks().map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun importFolder(treeUri: Uri): MusicImportResult = withContext(Dispatchers.IO) {
        val folderUriString = treeUri.toString()
        val fallbackName = AuthorizedMusicFolder.fallbackDisplayName(folderUriString)

        try {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            val rootDir = DocumentFile.fromTreeUri(appContext, treeUri)
            if (rootDir == null || !rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) {
                return@withContext MusicImportResult(
                    importedCount = 0,
                    skippedCount = 0,
                    folderName = fallbackName,
                    errorMessage = "无法读取所选目录，请重新授权文件夹访问权限"
                )
            }

            val folderName = rootDir.name?.takeIf { it.isNotBlank() } ?: fallbackName
            val existingByUri = localTrackDao.getTracksByFolder(folderUriString).associateBy { it.uri }

            val audioDocuments = mutableListOf<DocumentFile>()
            var skippedCount = 0
            collectAudioFiles(
                directory = rootDir,
                depth = 0,
                output = audioDocuments,
                onDirectoryReadError = { skippedCount++ }
            )

            val scannedTracks = mutableListOf<LocalTrackEntity>()
            val scanTimestamp = System.currentTimeMillis()
            for (doc in audioDocuments) {
                val trackUri = doc.uri
                val uriString = trackUri.toString()
                val existing = existingByUri[uriString]
                val extracted = extractTrackEntity(
                    fileUri = trackUri,
                    fallbackDisplayName = doc.name,
                    folderUri = folderUriString,
                    folderName = folderName,
                    existing = existing,
                    defaultAddedAt = scanTimestamp
                )
                if (extracted != null) {
                    scannedTracks.add(extracted)
                } else {
                    skippedCount++
                }
            }

            preferencesRepository.addAuthorizedMusicFolder(
                AuthorizedMusicFolder(uri = folderUriString, displayName = folderName)
            )

            if (scannedTracks.isNotEmpty()) {
                localTrackDao.upsertAll(scannedTracks)
            }

            val validUris = scannedTracks.map { it.uri }
            if (validUris.isEmpty()) {
                localTrackDao.deleteByFolderUri(folderUriString)
            } else if (validUris.size <= MAX_SQLITE_BIND_PARAMS) {
                localTrackDao.deleteStaleTracksInFolder(folderUriString, validUris)
            } else {
                val validUriSet = validUris.toHashSet()
                existingByUri.keys
                    .filter { it !in validUriSet }
                    .forEach { staleUri -> localTrackDao.deleteByUri(staleUri) }
            }
            pruneOrphanedArtworkCache()

            MusicImportResult(
                importedCount = scannedTracks.size,
                skippedCount = skippedCount,
                folderName = folderName,
                errorMessage = null
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            MusicImportResult(
                importedCount = 0,
                skippedCount = 0,
                folderName = fallbackName,
                errorMessage = "目录访问权限已失效，请重新授权该文件夹"
            )
        } catch (e: Exception) {
            MusicImportResult(
                importedCount = 0,
                skippedCount = 0,
                folderName = fallbackName,
                errorMessage = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "扫描本地音乐目录失败"
            )
        }
    }

    suspend fun importSingleFiles(uris: List<Uri>): MusicImportResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext MusicImportResult(
                importedCount = 0,
                skippedCount = 0,
                folderName = SINGLE_IMPORTS_FOLDER_NAME
            )
        }

        try {
            val existingByUri = localTrackDao.getTracksByFolder(SINGLE_IMPORTS_FOLDER_URI)
                .associateBy { it.uri }
            val importedTracks = mutableListOf<LocalTrackEntity>()
            var skippedCount = 0
            var lastError: String? = null
            val importTimestamp = System.currentTimeMillis()

            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                val displayName = resolveSingleUriDisplayName(uri)
                val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
                if (!isSupportedAudio(displayName, mimeType)) {
                    skippedCount++
                    continue
                }

                val uriString = uri.toString()
                val existing = existingByUri[uriString]
                try {
                    val entity = extractTrackEntity(
                        fileUri = uri,
                        fallbackDisplayName = displayName,
                        folderUri = SINGLE_IMPORTS_FOLDER_URI,
                        folderName = SINGLE_IMPORTS_FOLDER_NAME,
                        existing = existing,
                        defaultAddedAt = importTimestamp
                    )
                    if (entity != null) {
                        importedTracks.add(entity)
                    } else {
                        skippedCount++
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (se: SecurityException) {
                    skippedCount++
                    lastError = "部分音频文件缺少读取权限"
                } catch (e: Exception) {
                    skippedCount++
                    lastError = e.localizedMessage
                }
            }

            if (importedTracks.isNotEmpty()) {
                localTrackDao.upsertAll(importedTracks)
            }

            MusicImportResult(
                importedCount = importedTracks.size,
                skippedCount = skippedCount,
                folderName = SINGLE_IMPORTS_FOLDER_NAME,
                errorMessage = if (importedTracks.isEmpty()) lastError else null
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            MusicImportResult(
                importedCount = 0,
                skippedCount = uris.size,
                folderName = SINGLE_IMPORTS_FOLDER_NAME,
                errorMessage = "无法获取音频文件读取权限"
            )
        } catch (e: Exception) {
            MusicImportResult(
                importedCount = 0,
                skippedCount = uris.size,
                folderName = SINGLE_IMPORTS_FOLDER_NAME,
                errorMessage = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "导入单曲失败"
            )
        }
    }

    suspend fun rescanAuthorizedFolders(
        folders: List<AuthorizedMusicFolder>
    ): MusicImportResult = withContext(Dispatchers.IO) {
        if (folders.isEmpty()) {
            return@withContext MusicImportResult(
                importedCount = 0,
                skippedCount = 0,
                folderName = null,
                errorMessage = null
            )
        }

        var totalImported = 0
        var totalSkipped = 0
        val errors = mutableListOf<String>()

        for (folder in folders) {
            val parsedUri = runCatching { folder.uri.toUri() }.getOrNull()
            if (parsedUri == null || folder.uri.isBlank()) {
                errors.add("${folder.displayName}: 无效的目录地址")
                continue
            }

            val result = importFolder(parsedUri)
            totalImported += result.importedCount
            totalSkipped += result.skippedCount
            result.errorMessage?.let { msg ->
                errors.add("${result.folderName ?: folder.displayName}: $msg")
            }
        }

        val summaryFolderName = if (folders.size == 1) {
            folders.first().displayName
        } else {
            "${folders.size} 个目录"
        }

        MusicImportResult(
            importedCount = totalImported,
            skippedCount = totalSkipped,
            folderName = summaryFolderName,
            errorMessage = errors.takeIf { it.isNotEmpty() }?.joinToString("；")
        )
    }

    suspend fun removeFolder(folderUri: String) = withContext(Dispatchers.IO) {
        if (folderUri.isBlank()) return@withContext
        val tracksToRemove = runCatching { localTrackDao.getTracksByFolder(folderUri) }
            .getOrDefault(emptyList())
        tracksToRemove.forEach { track ->
            deleteArtworkFile(track.artworkPath)
        }
        localTrackDao.deleteByFolderUri(folderUri)
        preferencesRepository.removeAuthorizedMusicFolder(folderUri)
        pruneOrphanedArtworkCache()
    }

    suspend fun removeInvalidTrack(uri: String) = withContext(Dispatchers.IO) {
        if (uri.isBlank()) return@withContext
        localTrackDao.deleteByUri(uri)
        pruneOrphanedArtworkCache()
    }

    /**
     * 删除单首本地曲目记录并清理孤儿封面缓存。
     * @return 是否实际删除了至少一条记录。
     */
    suspend fun deleteLocalTrack(trackUri: String): Boolean = withContext(Dispatchers.IO) {
        if (trackUri.isBlank()) return@withContext false
        val deletedCount = localTrackDao.deleteByUri(trackUri)
        if (deletedCount > 0) {
            pruneOrphanedArtworkCache()
        }
        deletedCount > 0
    }

    /**
     * 清空所有通过「导入单曲」添加的本地曲目记录并清理孤儿封面缓存。
     * @return 实际删除的曲目数。
     */
    suspend fun clearSingleImportedTracks(): Int = withContext(Dispatchers.IO) {
        val deletedCount = localTrackDao.deleteByFolderUri(SINGLE_IMPORTS_FOLDER_URI)
        if (deletedCount > 0) {
            pruneOrphanedArtworkCache()
        }
        deletedCount
    }

    /**
     * 清理 `cacheDir/track_art/` 下已不再被任何 Room 本地曲目引用的废弃封面缓存文件。
     * @return 本次清理删除的文件数。
     */
    suspend fun pruneOrphanedArtworkCache(): Int = withContext(Dispatchers.IO) {
        val artDir = File(appContext.cacheDir, ARTWORK_CACHE_DIR)
        if (!artDir.exists() || !artDir.isDirectory) return@withContext 0

        val referencedPaths = runCatching {
            localTrackDao.getAllArtworkPaths().toHashSet()
        }.getOrDefault(emptySet())

        val files = artDir.listFiles() ?: return@withContext 0
        var removedCount = 0
        for (file in files) {
            if (file.isFile && file.absolutePath !in referencedPaths) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    removedCount++
                }
            }
        }
        removedCount
    }

    private fun collectAudioFiles(
        directory: DocumentFile,
        depth: Int,
        output: MutableList<DocumentFile>,
        onDirectoryReadError: () -> Unit
    ) {
        val children = runCatching { directory.listFiles() }
            .onFailure { onDirectoryReadError() }
            .getOrNull()
            ?: return

        for (child in children) {
            if (child.isDirectory) {
                if (depth < MAX_TRAVERSAL_DEPTH) {
                    collectAudioFiles(
                        directory = child,
                        depth = depth + 1,
                        output = output,
                        onDirectoryReadError = onDirectoryReadError
                    )
                }
            } else if (child.isFile && isSupportedAudio(child.name, child.type)) {
                output.add(child)
            }
        }
    }

    private fun extractTrackEntity(
        fileUri: Uri,
        fallbackDisplayName: String?,
        folderUri: String,
        folderName: String,
        existing: LocalTrackEntity?,
        defaultAddedAt: Long
    ): LocalTrackEntity? {
        val uriString = fileUri.toString()
        val fallbackTitle = fallbackDisplayName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::stripExtension)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_TRACK_TITLE

        var title: String = fallbackTitle
        var artist: String = DEFAULT_ARTIST
        var durationMs = 0L
        var artworkPath: String? = existing?.artworkPath?.takeIf { File(it).exists() }

        val retriever = MediaMetadataRetriever()
        val metadataSucceeded = try {
            retriever.setDataSource(appContext, fileUri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { artist = it }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            retriever.embeddedPicture?.let { pictureBytes ->
                saveCompressedArtwork(uriString, pictureBytes)?.let { savedPath ->
                    artworkPath = savedPath
                }
            }
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            return null
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }

        if (!metadataSucceeded) {
            val isReadable = runCatching {
                appContext.contentResolver.openAssetFileDescriptor(fileUri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (!isReadable) return null
        }

        return LocalTrackEntity(
            id = existing?.id ?: 0L,
            uri = uriString,
            title = title,
            artist = artist,
            durationMs = durationMs,
            folderUri = folderUri,
            folderName = folderName,
            artworkPath = artworkPath,
            addedAt = existing?.addedAt ?: defaultAddedAt
        )
    }

    private fun saveCompressedArtwork(uriString: String, pictureBytes: ByteArray): String? {
        return runCatching {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(pictureBytes, 0, pictureBytes.size, boundsOptions)
            val srcWidth = boundsOptions.outWidth
            val srcHeight = boundsOptions.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return@runCatching null

            var sampleSize = 1
            while ((srcWidth / sampleSize) > MAX_ARTWORK_DIMENSION_PX ||
                (srcHeight / sampleSize) > MAX_ARTWORK_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeByteArray(
                pictureBytes,
                0,
                pictureBytes.size,
                decodeOptions
            ) ?: return@runCatching null

            val finalBitmap = try {
                val maxSide = maxOf(decoded.width, decoded.height)
                if (maxSide > MAX_ARTWORK_DIMENSION_PX) {
                    val scale = MAX_ARTWORK_DIMENSION_PX.toFloat() / maxSide.toFloat()
                    val targetWidth = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val targetHeight = (decoded.height * scale).toInt().coerceAtLeast(1)
                    decoded.scale(targetWidth, targetHeight).also { scaled ->
                        if (scaled !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
            } catch (t: Throwable) {
                if (!decoded.isRecycled) decoded.recycle()
                throw t
            }

            try {
                val artDir = File(appContext.cacheDir, ARTWORK_CACHE_DIR).apply {
                    if (!exists()) mkdirs()
                }
                val outFile = File(artDir, "${sha256Hex(uriString)}.jpg")
                FileOutputStream(outFile).use { fos ->
                    finalBitmap.compress(Bitmap.CompressFormat.JPEG, ARTWORK_JPEG_QUALITY, fos)
                }
                outFile.absolutePath
            } finally {
                if (!finalBitmap.isRecycled) {
                    finalBitmap.recycle()
                }
            }
        }.getOrNull()
    }

    private fun resolveSingleUriDisplayName(uri: Uri): String? {
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) {
                        val name = cursor.getString(nameIndex)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return runCatching { DocumentFile.fromSingleUri(appContext, uri)?.name }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun isSupportedAudio(fileName: String?, mimeType: String?): Boolean {
        val normalizedMime = mimeType?.lowercase(Locale.ROOT)
        if (normalizedMime != null && normalizedMime.startsWith("audio/")) {
            return true
        }
        val ext = fileName
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        return ext in SUPPORTED_AUDIO_EXTENSIONS
    }

    private fun stripExtension(fileName: String): String {
        val lastDot = fileName.lastIndexOf('.')
        return if (lastDot > 0) fileName.substring(0, lastDot) else fileName
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte ->
            "%02x".format(byte)
        }
    }

    private fun deleteArtworkFile(artworkPath: String?) {
        if (artworkPath.isNullOrBlank()) return
        runCatching {
            val file = File(artworkPath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    companion object {
        const val SINGLE_IMPORTS_FOLDER_URI = "single_imports"
        const val SINGLE_IMPORTS_FOLDER_NAME = "单曲导入"

        private const val DEFAULT_TRACK_TITLE = "未命名音频"
        private const val DEFAULT_ARTIST = "未知歌手"
        private const val MAX_TRAVERSAL_DEPTH = 5
        private const val MAX_ARTWORK_DIMENSION_PX = 256
        private const val ARTWORK_JPEG_QUALITY = 82
        private const val ARTWORK_CACHE_DIR = "track_art"
        private const val MAX_SQLITE_BIND_PARAMS = 900

        private val SUPPORTED_AUDIO_EXTENSIONS = setOf(
            "mp3",
            "flac",
            "wav",
            "m4a",
            "ogg",
            "aac"
        )
    }
}
