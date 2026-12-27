package com.cozydesk.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.cozydesk.app.core.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * CozyDesk Application 入口，持有全局轻量依赖容器 AppContainer 与 Coil 缓存上限配置。
 */
class CozyDeskApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // 启动时异步清理废弃的本地专辑封面缓存并触发遗留明文 Cookie 加密迁移
        appScope.launch {
            runCatching { container.userPreferencesRepository.migrateLegacyPlaintextCookiesIfNeeded() }
            runCatching { container.localMusicRepository.pruneOrphanedArtworkCache() }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(COIL_MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, COIL_DISK_CACHE_DIR))
                    .maxSizeBytes(COIL_DISK_CACHE_MAX_BYTES)
                    .build()
            }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        private const val COIL_MEMORY_CACHE_PERCENT = 0.20
        private const val COIL_DISK_CACHE_DIR = "coil_image_cache"
        private const val COIL_DISK_CACHE_MAX_BYTES = 50L * 1024L * 1024L
    }
}
