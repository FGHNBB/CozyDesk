package com.cozydesk.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

class CustomWallpaperManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun calculateTargetSize_withinMax_returnsOriginalWithoutUpscaling() {
        assertEquals(1920 to 1080, CustomWallpaperManager.calculateTargetSize(1920, 1080, 2560))
        assertEquals(2560 to 1440, CustomWallpaperManager.calculateTargetSize(2560, 1440, 2560))
        assertEquals(1440 to 2560, CustomWallpaperManager.calculateTargetSize(1440, 2560, 2560))
    }

    @Test
    fun calculateTargetSize_landscapeOversized_preservesAspectRatio() {
        assertEquals(2560 to 1280, CustomWallpaperManager.calculateTargetSize(5120, 2560, 2560))
        assertEquals(2560 to 1920, CustomWallpaperManager.calculateTargetSize(4032, 3024, 2560))
    }

    @Test
    fun calculateTargetSize_portraitOversized_preservesAspectRatio() {
        assertEquals(1920 to 2560, CustomWallpaperManager.calculateTargetSize(3024, 4032, 2560))
        assertEquals(1440 to 2560, CustomWallpaperManager.calculateTargetSize(2160, 3840, 2560))
    }

    @Test
    fun calculateTargetSize_extremeAspectRatio_clampsMinimumToOne() {
        assertEquals(2560 to 1, CustomWallpaperManager.calculateTargetSize(10_000, 1, 2560))
        assertEquals(1 to 2560, CustomWallpaperManager.calculateTargetSize(1, 10_000, 2560))
    }

    @Test(expected = IllegalArgumentException::class)
    fun calculateTargetSize_zeroWidth_throws() {
        CustomWallpaperManager.calculateTargetSize(0, 1080, 2560)
    }

    @Test(expected = IllegalArgumentException::class)
    fun calculateTargetSize_negativeMax_throws() {
        CustomWallpaperManager.calculateTargetSize(1920, 1080, -1)
    }

    @Test
    fun calculateInSampleSize_computesExpectedPowerOfTwo() {
        assertEquals(1, CustomWallpaperManager.calculateInSampleSize(1920, 1080, 2560))
        assertEquals(1, CustomWallpaperManager.calculateInSampleSize(2560, 2560, 2560))
        assertEquals(2, CustomWallpaperManager.calculateInSampleSize(3000, 2000, 2560))
        assertEquals(4, CustomWallpaperManager.calculateInSampleSize(8160, 6120, 2560))
        assertEquals(8, CustomWallpaperManager.calculateInSampleSize(12000, 9000, 2560))
    }

    @Test(expected = IllegalArgumentException::class)
    fun calculateInSampleSize_invalidDimensions_throws() {
        CustomWallpaperManager.calculateInSampleSize(1080, 0, 2560)
    }

    @Test
    fun cleanupOldWallpapers_keepsOnlySpecifiedFileAndIgnoresMissingDir() {
        val missingDir = File(tempFolder.root, "does_not_exist")
        assertEquals(0, CustomWallpaperManager.cleanupOldWallpapers(missingDir, null))

        val dir = tempFolder.newFolder("wallpapers")
        val old1 = File(dir, "wallpaper_1.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val old2 = File(dir, "wallpaper_2.jpg").apply { writeBytes(byteArrayOf(3, 4)) }
        val keep = File(dir, "wallpaper_3.jpg").apply { writeBytes(byteArrayOf(5, 6)) }

        val deleted = CustomWallpaperManager.cleanupOldWallpapers(dir, keep)
        assertEquals(2, deleted)
        assertFalse(old1.exists())
        assertFalse(old2.exists())
        assertTrue(keep.exists())

        val clearedAll = CustomWallpaperManager.cleanupOldWallpapers(dir, null)
        assertEquals(1, clearedAll)
        assertFalse(keep.exists())
    }

    @Test
    fun copyAndProcessWallpaper_opensStreamOnce_replacesOldWallpaper_andCleansTempFiles() {
        val dir = tempFolder.newFolder("custom_wallpapers")
        val oldWallpaper = File(dir, "wallpaper_100.jpg").apply { writeBytes(byteArrayOf(9, 9, 9)) }
        val sourcePayload = byteArrayOf(10, 20, 30, 40)
        val jpegPayload = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
        var openCount = 0

        val savedPath = CustomWallpaperManager.copyAndProcessWallpaper(
            dir = dir,
            openInputStream = {
                openCount++
                ByteArrayInputStream(sourcePayload)
            },
            decodeAndWriteJpeg = { src, out ->
                assertTrue(src.readBytes().contentEquals(sourcePayload))
                out.writeBytes(jpegPayload)
                true
            },
            nowMs = { 200L }
        )

        assertEquals(1, openCount)
        assertFalse(oldWallpaper.exists())
        val savedFile = File(savedPath)
        assertTrue(savedFile.exists())
        assertEquals("wallpaper_200.jpg", savedFile.name)
        assertTrue(savedFile.readBytes().contentEquals(jpegPayload))
        assertEquals(listOf("wallpaper_200.jpg"), dir.listFiles()?.map { it.name })
    }

    @Test
    fun copyAndProcessWallpaper_sameTimestamp_usesUniqueFilenameAndDeletesPrevious() {
        val dir = tempFolder.newFolder("custom_wallpapers_collision")
        val existing = File(dir, "wallpaper_200.jpg").apply { writeBytes(byteArrayOf(1, 1)) }

        val savedPath = CustomWallpaperManager.copyAndProcessWallpaper(
            dir = dir,
            openInputStream = { ByteArrayInputStream(byteArrayOf(2, 2)) },
            decodeAndWriteJpeg = { _, out ->
                out.writeBytes(byteArrayOf(3, 3, 3))
                true
            },
            nowMs = { 200L }
        )

        assertFalse(existing.exists())
        assertEquals("wallpaper_200_1.jpg", File(savedPath).name)
        assertEquals(listOf("wallpaper_200_1.jpg"), dir.listFiles()?.map { it.name })
    }

    @Test
    fun copyAndProcessWallpaper_nullStream_preservesOldWallpaperAndCleansTemp() {
        val dir = tempFolder.newFolder("custom_wallpapers_null")
        val existing = File(dir, "wallpaper_1.jpg").apply { writeBytes(byteArrayOf(7, 7)) }

        try {
            CustomWallpaperManager.copyAndProcessWallpaper(
                dir = dir,
                openInputStream = { null },
                decodeAndWriteJpeg = { _, _ -> true },
                nowMs = { 300L }
            )
            fail("Expected IllegalStateException for null stream")
        } catch (e: IllegalStateException) {
            assertTrue(e.message.orEmpty().contains("无法读取所选壁纸图片"))
        }

        assertTrue(existing.exists())
        assertEquals(listOf("wallpaper_1.jpg"), dir.listFiles()?.map { it.name })
    }

    @Test
    fun copyAndProcessWallpaper_streamThrowsIOException_preservesOldWallpaper() {
        val dir = tempFolder.newFolder("custom_wallpapers_io")
        val existing = File(dir, "wallpaper_1.jpg").apply { writeBytes(byteArrayOf(7, 7)) }

        try {
            CustomWallpaperManager.copyAndProcessWallpaper(
                dir = dir,
                openInputStream = { throw IOException("provider closed") },
                decodeAndWriteJpeg = { _, _ -> true },
                nowMs = { 400L }
            )
            fail("Expected IOException")
        } catch (_: IOException) {
            // expected
        }

        assertTrue(existing.exists())
        assertEquals(listOf("wallpaper_1.jpg"), dir.listFiles()?.map { it.name })
    }

    @Test
    fun copyAndProcessWallpaper_emptyStream_failsAndPreservesOldWallpaper() {
        val dir = tempFolder.newFolder("custom_wallpapers_empty")
        val existing = File(dir, "wallpaper_1.jpg").apply { writeBytes(byteArrayOf(7, 7)) }

        try {
            CustomWallpaperManager.copyAndProcessWallpaper(
                dir = dir,
                openInputStream = { ByteArrayInputStream(ByteArray(0)) },
                decodeAndWriteJpeg = { _, _ -> true },
                nowMs = { 500L }
            )
            fail("Expected IllegalStateException for empty stream")
        } catch (e: IllegalStateException) {
            assertTrue(e.message.orEmpty().contains("为空"))
        }

        assertTrue(existing.exists())
        assertEquals(listOf("wallpaper_1.jpg"), dir.listFiles()?.map { it.name })
    }

    @Test
    fun copyAndProcessWallpaper_decoderReturnsFalseOrEmptyOutput_preservesOldWallpaper() {
        val dir = tempFolder.newFolder("custom_wallpapers_decode_fail")
        val existing = File(dir, "wallpaper_1.jpg").apply { writeBytes(byteArrayOf(7, 7)) }

        try {
            CustomWallpaperManager.copyAndProcessWallpaper(
                dir = dir,
                openInputStream = { ByteArrayInputStream(byteArrayOf(1, 2, 3)) },
                decodeAndWriteJpeg = { _, _ -> false },
                nowMs = { 600L }
            )
            fail("Expected IllegalStateException when compress returns false")
        } catch (_: IllegalStateException) {
            // expected
        }

        try {
            CustomWallpaperManager.copyAndProcessWallpaper(
                dir = dir,
                openInputStream = { ByteArrayInputStream(byteArrayOf(1, 2, 3)) },
                decodeAndWriteJpeg = { _, _ -> true },
                nowMs = { 700L }
            )
            fail("Expected IllegalStateException when output file is empty")
        } catch (_: IllegalStateException) {
            // expected
        }

        assertTrue(existing.exists())
        assertEquals(listOf("wallpaper_1.jpg"), dir.listFiles()?.map { it.name })
    }
}
