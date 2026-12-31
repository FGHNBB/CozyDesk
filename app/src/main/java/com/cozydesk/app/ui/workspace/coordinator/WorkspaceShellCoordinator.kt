package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WorkspaceDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 工作台外壳、导航、主题场景、自定义壁纸与提示胶囊的窄动作接口。
 */
@Immutable
data class ShellActions(
    val onSelectDestination: (WorkspaceDestination) -> Unit,
    val onToggleNavRail: () -> Unit,
    val onToggleMusicDrawer: () -> Unit,
    val onToggleQuickPlanner: () -> Unit,
    val onEnterPureFullscreen: () -> Unit,
    val onExitPureFullscreen: () -> Unit,
    val onToggleTheme: () -> Unit,
    val onSelectScene: (DeskScene) -> Unit,
    val onPickCustomWallpaper: () -> Unit,
    val onClearCustomWallpaper: () -> Unit,
    val onCustomWallpaperScrimChange: (Float) -> Unit,
    val onCustomWallpaperDarkThemeChange: (Boolean) -> Unit,
    val onSetStaticBackgroundPowerSave: (Boolean) -> Unit,
    val onToggleKeepScreenOn: () -> Unit,
    val onDismissNotice: () -> Unit
)

/**
 * 外壳层瞬态 UI 状态（默认入口唯一来源为 [WorkspaceDestination.DEFAULT]）。
 */
data class TransientShellState(
    val destination: WorkspaceDestination = WorkspaceDestination.DEFAULT,
    val isPureFullscreen: Boolean = false,
    val isQuickPlannerOverlayOpen: Boolean = false,
    val bannerMessage: String? = null
)

/**
 * 纯 Kotlin 偏好存储端口，由 `WorkspaceViewModel` 以 `UserPreferencesRepository` 适配。
 */
interface ShellPreferencesPort {
    val preferencesFlow: Flow<UserPreferences>
    suspend fun setNavRailCollapsed(collapsed: Boolean)
    suspend fun setMusicDrawerOpen(open: Boolean)
    suspend fun setNightMode(isNight: Boolean)
    suspend fun setSelectedScene(scene: DeskScene)
    suspend fun setCustomWallpaper(path: String?, selectImmediately: Boolean)
    suspend fun setCustomWallpaperScrimAlpha(alpha: Float)
    suspend fun setCustomWallpaperUseDarkTheme(useDark: Boolean)
    suspend fun setStaticBackgroundPowerSave(enabled: Boolean)
    suspend fun setKeepScreenOn(keepOn: Boolean)
}

/**
 * 纯 Kotlin 自定义壁纸导入/清理端口（使用字符串 URI，避免在协调器中引入 Android 依赖）。
 */
interface WallpaperImportPort {
    suspend fun importWallpaperFromUri(uriString: String): Result<String>
    suspend fun clearCustomWallpapers()
}

/**
 * 工作台外壳深模块协调器：管理导航与全屏叠加态、主题与场景切换、自定义壁纸导入与清理，
 * 以及带自动消失计时器重置/取消机制的顶部轻提示胶囊。
 */
class WorkspaceShellCoordinator(
    private val scope: CoroutineScope,
    private val preferencesPort: ShellPreferencesPort,
    private val wallpaperImportPort: WallpaperImportPort? = null,
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {

    private val _state = MutableStateFlow(TransientShellState())
    val state: StateFlow<TransientShellState> = _state.asStateFlow()

    private var bannerAutoDismissJob: Job? = null

    fun createActions(onPickCustomWallpaper: () -> Unit): ShellActions = ShellActions(
        onSelectDestination = ::selectDestination,
        onToggleNavRail = ::toggleNavRail,
        onToggleMusicDrawer = ::toggleMusicDrawer,
        onToggleQuickPlanner = ::toggleQuickPlanner,
        onEnterPureFullscreen = ::enterPureFullscreen,
        onExitPureFullscreen = ::exitPureFullscreen,
        onToggleTheme = ::toggleThemeMode,
        onSelectScene = ::selectScene,
        onPickCustomWallpaper = onPickCustomWallpaper,
        onClearCustomWallpaper = ::clearCustomWallpaper,
        onCustomWallpaperScrimChange = ::setCustomWallpaperScrimAlpha,
        onCustomWallpaperDarkThemeChange = ::setCustomWallpaperUseDarkTheme,
        onSetStaticBackgroundPowerSave = ::setStaticBackgroundPowerSave,
        onToggleKeepScreenOn = ::toggleKeepScreenOn,
        onDismissNotice = ::dismissNotice
    )

    // === 导航与布局 ===

    fun selectDestination(destination: WorkspaceDestination) {
        _state.update {
            it.copy(
                destination = destination,
                isQuickPlannerOverlayOpen = false
            )
        }
    }

    fun openFocusSpace() {
        selectDestination(WorkspaceDestination.FOCUS_SPACE)
    }

    fun toggleNavRail() {
        scope.launch {
            val nextCollapsed = !preferencesPort.preferencesFlow.first().isNavRailCollapsed
            preferencesPort.setNavRailCollapsed(nextCollapsed)
        }
    }

    fun toggleMusicDrawer() {
        scope.launch {
            val nextOpen = !preferencesPort.preferencesFlow.first().isMusicDrawerOpen
            preferencesPort.setMusicDrawerOpen(nextOpen)
        }
    }

    fun toggleQuickPlanner() {
        _state.update {
            it.copy(isQuickPlannerOverlayOpen = !it.isQuickPlannerOverlayOpen)
        }
    }

    fun enterPureFullscreen() {
        _state.update {
            it.copy(
                isPureFullscreen = true,
                isQuickPlannerOverlayOpen = false
            )
        }
    }

    fun exitPureFullscreen() {
        _state.update {
            it.copy(isPureFullscreen = false)
        }
    }

    // === 主题、场景、自定义壁纸、常亮与省电 ===

    fun toggleThemeMode() {
        scope.launch {
            val nextNight = !preferencesPort.preferencesFlow.first().isNightMode
            preferencesPort.setNightMode(nextNight)
        }
    }

    fun selectScene(scene: DeskScene) {
        scope.launch {
            val prefs = preferencesPort.preferencesFlow.first()
            if (scene == DeskScene.CUSTOM_WALLPAPER && prefs.customWallpaperPath.isNullOrBlank()) {
                showNotice(NOTICE_SELECT_WALLPAPER_FIRST)
                return@launch
            }
            preferencesPort.setSelectedScene(scene)
        }
    }

    fun importCustomWallpaper(uriString: String) {
        val manager = wallpaperImportPort ?: return
        scope.launch {
            try {
                val result = manager.importWallpaperFromUri(uriString)
                result.onSuccess { savedPath ->
                    preferencesPort.setCustomWallpaper(savedPath, selectImmediately = true)
                    showNotice(NOTICE_WALLPAPER_IMPORTED)
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    showNotice(error.message?.takeIf { it.isNotBlank() } ?: NOTICE_WALLPAPER_IMPORT_FAILED)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showNotice(e.message?.takeIf { it.isNotBlank() } ?: NOTICE_WALLPAPER_IMPORT_FAILED)
            }
        }
    }

    fun clearCustomWallpaper() {
        scope.launch {
            wallpaperImportPort?.clearCustomWallpapers()
            preferencesPort.setCustomWallpaper(null, selectImmediately = false)
            showNotice(NOTICE_WALLPAPER_CLEARED)
        }
    }

    fun setCustomWallpaperScrimAlpha(alpha: Float) {
        val clamped = if (alpha.isFinite()) {
            alpha.coerceIn(MIN_WALLPAPER_SCRIM_ALPHA, MAX_WALLPAPER_SCRIM_ALPHA)
        } else {
            DEFAULT_WALLPAPER_SCRIM_ALPHA
        }
        scope.launch {
            preferencesPort.setCustomWallpaperScrimAlpha(clamped)
        }
    }

    fun setCustomWallpaperUseDarkTheme(useDark: Boolean) {
        scope.launch {
            preferencesPort.setCustomWallpaperUseDarkTheme(useDark)
        }
    }

    fun setStaticBackgroundPowerSave(enabled: Boolean) {
        scope.launch {
            preferencesPort.setStaticBackgroundPowerSave(enabled)
        }
    }

    fun toggleKeepScreenOn() {
        scope.launch {
            val nextKeepOn = !preferencesPort.preferencesFlow.first().keepScreenOn
            preferencesPort.setKeepScreenOn(nextKeepOn)
        }
    }

    // === 顶部轻提示胶囊 ===

    fun showNotice(message: String) {
        _state.update { it.copy(bannerMessage = message) }
        bannerAutoDismissJob?.cancel()
        bannerAutoDismissJob = scope.launch {
            delayFn(NOTICE_AUTO_DISMISS_MS)
            _state.update { it.copy(bannerMessage = null) }
        }
    }

    fun dismissNotice() {
        bannerAutoDismissJob?.cancel()
        bannerAutoDismissJob = null
        _state.update { it.copy(bannerMessage = null) }
    }

    fun cancel() {
        bannerAutoDismissJob?.cancel()
        bannerAutoDismissJob = null
    }

    companion object {
        const val NOTICE_AUTO_DISMISS_MS: Long = 3_600L
        const val MIN_WALLPAPER_SCRIM_ALPHA: Float = 0f
        const val MAX_WALLPAPER_SCRIM_ALPHA: Float = 0.40f
        const val DEFAULT_WALLPAPER_SCRIM_ALPHA: Float = 0.18f

        internal const val NOTICE_SELECT_WALLPAPER_FIRST = "请先选择一张自定义壁纸图片"
        internal const val NOTICE_WALLPAPER_IMPORTED = "自定义壁纸已导入并持久化保存"
        internal const val NOTICE_WALLPAPER_IMPORT_FAILED = "导入自定义壁纸失败"
        internal const val NOTICE_WALLPAPER_CLEARED = "已清除自定义壁纸"
    }
}
