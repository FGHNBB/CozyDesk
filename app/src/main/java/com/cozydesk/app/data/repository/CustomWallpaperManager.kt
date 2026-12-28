package com.cozydesk.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.graphics.scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.roundToInt

/**
 * 自定义壁纸本地持久化管理器：
 * - 通过 SAF 选图后，单次读取流至应用私有临时文件，避免 ColorOS / Android PhotoPicker 一次性流或非可定位流失败。
 * - API 29+ 优先使用 `ImageDecoder`（原生支持 PNG / JPG / WebP / HEIF 及自动 EXIF 方向校正与降采样），
 *   失败时回退至基于本地临时文件的两阶段 `BitmapFactory.decodeFile` 解码。
 * - 写入临时 JPEG 校验成功后再原子替换并清理旧壁纸，控制应用私有存储空间占用。
 */
class CustomWallpaperManager(context: Context) {

    private val appContext: Context = context.applicationContext

    suspend fun importWallpaperFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val dir = File(appContext.filesDir, WALLPAPER_DIR)
            val savedPath = copyAndProcessWallpaper(
                dir = dir,
                openInputStream = { openWallpaperInputStream(uri) },
                decodeAndWriteJpeg = { sourceFile, outputTempFile ->
                    decodeAndCompressToJpeg(sourceFile, outputTempFile)
                }
            )
            Result.success(savedPath)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun clearCustomWallpapers() = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, WALLPAPER_DIR)
        cleanupOldWallpapers(dir = dir, keepFile = null)
    }

    private fun openWallpaperInputStream(uri: Uri): InputStream? {
        val resolver = appContext.contentResolver
        var lastError: Throwable? = null

        val direct = try {
            resolver.openInputStream(uri)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            lastError = t
            null
        }
        if (direct != null) return direct

        val typedAfd = try {
            resolver.openTypedAssetFileDescriptor(uri, "image/*", null)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (lastError == null) lastError = t
            null
        }
        if (typedAfd != null) {
            return try {
                typedAfd.createInputStream()
            } catch (ce: CancellationException) {
                runCatching { typedAfd.close() }
                throw ce
            } catch (t: Throwable) {
                runCatching { typedAfd.close() }
                if (lastError == null) lastError = t
                null
            }
        }

        val afd = try {
            resolver.openAssetFileDescriptor(uri, "r")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (lastError == null) lastError = t
            null
        }
        if (afd != null) {
            return try {
                afd.createInputStream()
            } catch (ce: CancellationException) {
                runCatching { afd.close() }
                throw ce
            } catch (t: Throwable) {
                runCatching { afd.close() }
                if (lastError == null) lastError = t
                null
            }
        }

        if (lastError is SecurityException) {
            error("没有权限读取所选壁纸图片，请重新选择")
        }
        return null
    }

    private fun decodeAndCompressToJpeg(sourceFile: File, outputTempFile: File): Boolean {
        val bitmap = decodeWallpaperBitmap(sourceFile)
        return try {
            FileOutputStream(outputTempFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun decodeWallpaperBitmap(sourceFile: File): Bitmap {
        val imageDecoderBitmap = try {
            decodeWithImageDecoder(sourceFile)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
        if (imageDecoderBitmap != null) {
            return imageDecoderBitmap
        }
        return decodeWithBitmapFactory(sourceFile)
    }

    private fun decodeWithImageDecoder(sourceFile: File): Bitmap {
        val source = ImageDecoder.createSource(sourceFile)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Bitmap.compress 需要软件位图，避免 HARDWARE allocator 导致保存失败
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcWidth = info.size.width
            val srcHeight = info.size.height
            if (srcWidth > 0 && srcHeight > 0) {
                val (targetWidth, targetHeight) = calculateTargetSize(
                    srcWidth = srcWidth,
                    srcHeight = srcHeight,
                    maxDimensionPx = MAX_WALLPAPER_DIMENSION_PX
                )
                if (targetWidth != srcWidth || targetHeight != srcHeight) {
                    decoder.setTargetSize(targetWidth, targetHeight)
                }
            }
        }
        return scaleDownIfNeeded(decoded, MAX_WALLPAPER_DIMENSION_PX)
    }

    private fun decodeWithBitmapFactory(sourceFile: File): Bitmap {
        // 第一遍仅读取尺寸：inJustDecodeBounds=true 时 decodeFile 恒返回 null，仅通过 outWidth/outHeight 判定
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)

        val srcWidth = bounds.outWidth
        val srcHeight = bounds.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            error("不支持的图片格式或图片已损坏")
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(srcWidth, srcHeight, MAX_WALLPAPER_DIMENSION_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions)
            ?: error("壁纸解码失败，请更换其他图片")

        return scaleDownIfNeeded(decoded, MAX_WALLPAPER_DIMENSION_PX)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimensionPx: Int): Bitmap {
        return try {
            val maxSide = maxOf(bitmap.width, bitmap.height)
            if (maxSide > maxDimensionPx) {
                val (targetW, targetH) = calculateTargetSize(bitmap.width, bitmap.height, maxDimensionPx)
                bitmap.scale(targetW, targetH).also { scaled ->
                    if (scaled !== bitmap) bitmap.recycle()
                }
            } else {
                bitmap
            }
        } catch (t: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw t
        }
    }

    companion object {
        const val WALLPAPER_DIR = "custom_wallpapers"
        internal const val MAX_WALLPAPER_DIMENSION_PX = 2560
        private const val JPEG_QUALITY = 88

        internal fun calculateTargetSize(
            srcWidth: Int,
            srcHeight: Int,
            maxDimensionPx: Int = MAX_WALLPAPER_DIMENSION_PX
        ): Pair<Int, Int> {
            require(srcWidth > 0 && srcHeight > 0) { "图片尺寸无效：${srcWidth}x$srcHeight" }
            require(maxDimensionPx > 0) { "目标最大边长必须大于 0" }

            val maxSide = maxOf(srcWidth, srcHeight)
            if (maxSide <= maxDimensionPx) {
                return srcWidth to srcHeight
            }
            val scale = maxDimensionPx.toDouble() / maxSide.toDouble()
            val targetWidth = (srcWidth * scale).roundToInt().coerceIn(1, maxDimensionPx)
            val targetHeight = (srcHeight * scale).roundToInt().coerceIn(1, maxDimensionPx)
            return targetWidth to targetHeight
        }

        internal fun calculateInSampleSize(
            srcWidth: Int,
            srcHeight: Int,
            maxDimensionPx: Int = MAX_WALLPAPER_DIMENSION_PX
        ): Int {
            require(srcWidth > 0 && srcHeight > 0) { "图片尺寸无效：${srcWidth}x$srcHeight" }
            require(maxDimensionPx > 0) { "目标最大边长必须大于 0" }

            var sampleSize = 1
            while ((srcWidth / sampleSize) > maxDimensionPx ||
                (srcHeight / sampleSize) > maxDimensionPx
            ) {
                sampleSize *= 2
            }
            return sampleSize
        }

        internal fun copyStreamToFile(input: InputStream, targetFile: File): Long {
            return input.use { src ->
                FileOutputStream(targetFile).use { dst ->
                    src.copyTo(dst)
                }
            }
        }

        internal fun createUniqueWallpaperFile(dir: File, timestampMs: Long): File {
            val base = File(dir, "wallpaper_$timestampMs.jpg")
            if (!base.exists()) return base
            var suffix = 1
            while (true) {
                val candidate = File(dir, "wallpaper_${timestampMs}_$suffix.jpg")
                if (!candidate.exists()) return candidate
                suffix++
            }
        }

        internal fun finalizeTempWallpaper(tempFile: File, targetFile: File): File {
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                error("壁纸保存失败，请检查可用存储空间")
            }
            if (tempFile.renameTo(targetFile)) {
                return targetFile
            }
            tempFile.copyTo(targetFile, overwrite = true)
            runCatching { tempFile.delete() }
            if (!targetFile.exists() || targetFile.length() <= 0L) {
                error("壁纸保存失败，请检查可用存储空间")
            }
            return targetFile
        }

        internal fun cleanupOldWallpapers(dir: File, keepFile: File?): Int {
            if (!dir.exists() || !dir.isDirectory) return 0
            val keepPath = keepFile?.let { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
            var deletedCount = 0
            dir.listFiles()?.forEach { existing ->
                if (!existing.isFile) return@forEach
                val existingPath = runCatching { existing.canonicalPath }.getOrDefault(existing.absolutePath)
                if (keepPath == null || existingPath != keepPath) {
                    if (runCatching { existing.delete() }.getOrDefault(false)) {
                        deletedCount++
                    }
                }
            }
            return deletedCount
        }

        internal fun copyAndProcessWallpaper(
            dir: File,
            openInputStream: () -> InputStream?,
            decodeAndWriteJpeg: (sourceFile: File, outputTempFile: File) -> Boolean,
            nowMs: () -> Long = System::currentTimeMillis
        ): String {
            if (!dir.exists() && !dir.mkdirs()) {
                error("无法创建壁纸存储目录")
            }

            val timestamp = nowMs()
            val sourceTempFile = File(dir, ".wallpaper_src_$timestamp.tmp")
            val outputTempFile = File(dir, ".wallpaper_out_$timestamp.tmp")
            try {
                val input = openInputStream() ?: error("无法读取所选壁纸图片")
                val copiedBytes = copyStreamToFile(input, sourceTempFile)
                if (copiedBytes <= 0L || sourceTempFile.length() <= 0L) {
                    error("无法读取所选壁纸图片，文件内容为空")
                }

                val compressed = decodeAndWriteJpeg(sourceTempFile, outputTempFile)
                if (!compressed || !outputTempFile.exists() || outputTempFile.length() <= 0L) {
                    error("壁纸保存失败，请更换其他图片")
                }

                val targetFile = createUniqueWallpaperFile(dir, timestamp)
                val finalFile = finalizeTempWallpaper(outputTempFile, targetFile)
                cleanupOldWallpapers(dir = dir, keepFile = finalFile)
                return finalFile.absolutePath
            } finally {
                if (sourceTempFile.exists()) {
                    runCatching { sourceTempFile.delete() }
                }
                if (outputTempFile.exists()) {
                    runCatching { outputTempFile.delete() }
                }
            }
        }
    }
}
