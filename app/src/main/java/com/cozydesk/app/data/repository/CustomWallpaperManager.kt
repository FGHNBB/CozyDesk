package com.cozydesk.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 自定义壁纸本地持久化管理器：
 * - 通过 SAF 选图后，将图片安全降采样拷贝至 `filesDir/custom_wallpapers/`，不依赖系统临时 URI 权限。
 * - 自动清理旧壁纸文件，控制应用私有存储空间占用。
 */
class CustomWallpaperManager(context: Context) {

    private val appContext: Context = context.applicationContext

    suspend fun importWallpaperFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(appContext.filesDir, WALLPAPER_DIR).apply {
                if (!exists()) mkdirs()
            }

            // 第一遍仅读取尺寸，防止 12MP/50MP 相册原图 OOM
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("无法读取所选壁纸图片")

            val srcWidth = bounds.outWidth
            val srcHeight = bounds.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) {
                error("不支持的图片格式或图片已损坏")
            }

            var sampleSize = 1
            while ((srcWidth / sampleSize) > MAX_WALLPAPER_DIMENSION_PX ||
                (srcHeight / sampleSize) > MAX_WALLPAPER_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: error("壁纸解码失败，请更换其他图片")

            val finalBitmap = try {
                val maxSide = maxOf(decoded.width, decoded.height)
                if (maxSide > MAX_WALLPAPER_DIMENSION_PX) {
                    val scale = MAX_WALLPAPER_DIMENSION_PX.toFloat() / maxSide.toFloat()
                    val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                    decoded.scale(targetW, targetH).also { scaled ->
                        if (scaled !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
            } catch (t: Throwable) {
                if (!decoded.isRecycled) decoded.recycle()
                throw t
            }

            val targetFile = File(dir, "wallpaper_${System.currentTimeMillis()}.jpg")
            try {
                FileOutputStream(targetFile).use { fos ->
                    finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                }
            } finally {
                if (!finalBitmap.isRecycled) {
                    finalBitmap.recycle()
                }
            }

            // 清理除新壁纸之外的历史自定义壁纸文件
            dir.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.absolutePath != targetFile.absolutePath) {
                    runCatching { existing.delete() }
                }
            }

            targetFile.absolutePath
        }
    }

    suspend fun clearCustomWallpapers() = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, WALLPAPER_DIR)
        if (!dir.exists() || !dir.isDirectory) return@withContext
        dir.listFiles()?.forEach { file ->
            if (file.isFile) runCatching { file.delete() }
        }
    }

    companion object {
        const val WALLPAPER_DIR = "custom_wallpapers"
        private const val MAX_WALLPAPER_DIMENSION_PX = 2560
        private const val JPEG_QUALITY = 88
    }
}
