package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.domain.model.DeskScene
import com.cozydesk.app.domain.model.UserPreferences
import com.cozydesk.app.domain.model.WorkspaceDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceShellCoordinatorTest {

    private class FakeShellPreferencesPort(
        initial: UserPreferences = UserPreferences()
    ) : ShellPreferencesPort {
        val prefs = MutableStateFlow(initial)
        override val preferencesFlow: Flow<UserPreferences> = prefs

        override suspend fun setNavRailCollapsed(collapsed: Boolean) {
            prefs.update { it.copy(isNavRailCollapsed = collapsed) }
        }

        override suspend fun setMusicDrawerOpen(open: Boolean) {
            prefs.update { it.copy(isMusicDrawerOpen = open) }
        }

        override suspend fun setNightMode(isNight: Boolean) {
            prefs.update {
                val nextScene = if (it.selectedSceneId == DeskScene.CUSTOM_WALLPAPER.id) {
                    DeskScene.CUSTOM_WALLPAPER.id
                } else if (isNight) {
                    DeskScene.RAINY_LAMP.id
                } else {
                    DeskScene.AFTERNOON_SUN.id
                }
                it.copy(
                    isNightMode = isNight,
                    selectedSceneId = nextScene,
                    customWallpaperUseDarkTheme = if (nextScene == DeskScene.CUSTOM_WALLPAPER.id) isNight else it.customWallpaperUseDarkTheme
                )
            }
        }

        override suspend fun setSelectedScene(scene: DeskScene) {
            prefs.update { it.copy(selectedSceneId = scene.id) }
        }

        override suspend fun setCustomWallpaper(path: String?, selectImmediately: Boolean) {
            prefs.update {
                it.copy(
                    customWallpaperPath = path,
                    selectedSceneId = if (!path.isNullOrBlank() && selectImmediately) {
                        DeskScene.CUSTOM_WALLPAPER.id
                    } else if (path.isNullOrBlank() && it.selectedSceneId == DeskScene.CUSTOM_WALLPAPER.id) {
                        DeskScene.AFTERNOON_SUN.id
                    } else {
                        it.selectedSceneId
                    }
                )
            }
        }

        override suspend fun setCustomWallpaperScrimAlpha(alpha: Float) {
            prefs.update { it.copy(customWallpaperScrimAlpha = alpha) }
        }

        override suspend fun setCustomWallpaperUseDarkTheme(useDark: Boolean) {
            prefs.update { it.copy(customWallpaperUseDarkTheme = useDark) }
        }

        override suspend fun setStaticBackgroundPowerSave(enabled: Boolean) {
            prefs.update { it.copy(staticBackgroundPowerSave = enabled) }
        }

        override suspend fun setKeepScreenOn(keepOn: Boolean) {
            prefs.update { it.copy(keepScreenOn = keepOn) }
        }
    }

    private class FakeWallpaperImportPort : WallpaperImportPort {
        var nextImportResult: Result<String> = Result.success("/files/custom_wallpapers/saved.jpg")
        var throwOnImport: Throwable? = null
        var clearedCount: Int = 0
        var lastUriString: String? = null

        override suspend fun importWallpaperFromUri(uriString: String): Result<String> {
            lastUriString = uriString
            throwOnImport?.let { throw it }
            return nextImportResult
        }

        override suspend fun clearCustomWallpapers() {
            clearedCount++
        }
    }

    private fun newScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun initialState_usesWorkspaceDestinationDefault() {
        val scope = newScope()
        try {
            val coordinator = WorkspaceShellCoordinator(scope, FakeShellPreferencesPort())
            val state = coordinator.state.value
            assertEquals(WorkspaceDestination.DEFAULT, state.destination)
            assertFalse(state.isPureFullscreen)
            assertFalse(state.isQuickPlannerOverlayOpen)
            assertNull(state.bannerMessage)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun navigationAndFullscreen_autoCloseQuickPlannerOverlay() {
        val scope = newScope()
        try {
            val coordinator = WorkspaceShellCoordinator(scope, FakeShellPreferencesPort())
            coordinator.toggleQuickPlanner()
            assertTrue(coordinator.state.value.isQuickPlannerOverlayOpen)

            coordinator.selectDestination(WorkspaceDestination.PLANNER)
            assertEquals(WorkspaceDestination.PLANNER, coordinator.state.value.destination)
            assertFalse(coordinator.state.value.isQuickPlannerOverlayOpen)

            coordinator.toggleQuickPlanner()
            assertTrue(coordinator.state.value.isQuickPlannerOverlayOpen)

            coordinator.enterPureFullscreen()
            assertTrue(coordinator.state.value.isPureFullscreen)
            assertFalse(coordinator.state.value.isQuickPlannerOverlayOpen)

            coordinator.exitPureFullscreen()
            assertFalse(coordinator.state.value.isPureFullscreen)

            coordinator.openFocusSpace()
            assertEquals(WorkspaceDestination.FOCUS_SPACE, coordinator.state.value.destination)
            assertFalse(coordinator.state.value.isQuickPlannerOverlayOpen)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun selectScene_rejectsCustomWallpaperWhenPathIsBlank() = runBlocking {
        val scope = newScope()
        try {
            val prefs = FakeShellPreferencesPort(UserPreferences(customWallpaperPath = "   "))
            val coordinator = WorkspaceShellCoordinator(scope, prefs)

            coordinator.selectScene(DeskScene.CUSTOM_WALLPAPER)

            assertNull(prefs.prefs.value.selectedSceneId)
            assertEquals(
                WorkspaceShellCoordinator.NOTICE_SELECT_WALLPAPER_FIRST,
                coordinator.state.value.bannerMessage
            )

            // 路径有效时允许切换
            prefs.setCustomWallpaper("/files/custom_wallpapers/ok.jpg", selectImmediately = false)
            coordinator.selectScene(DeskScene.CUSTOM_WALLPAPER)
            assertEquals(DeskScene.CUSTOM_WALLPAPER.id, prefs.prefs.value.selectedSceneId)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun showNotice_requests3600msDelay_resetsOnNewNotice_andCancelsOnDismiss() {
        val scope = newScope()
        try {
            val recordedDelays = mutableListOf<Long>()
            val pendingGates = mutableListOf<CompletableDeferred<Unit>>()
            var cancelledCount = 0

            val coordinator = WorkspaceShellCoordinator(
                scope = scope,
                preferencesPort = FakeShellPreferencesPort(),
                delayFn = { ms ->
                    recordedDelays.add(ms)
                    val gate = CompletableDeferred<Unit>()
                    pendingGates.add(gate)
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelledCount++
                        throw e
                    }
                }
            )

            coordinator.showNotice("第一条提示")
            assertEquals("第一条提示", coordinator.state.value.bannerMessage)
            assertEquals(listOf(3_600L), recordedDelays)

            // 新提示应取消上一条自动消失计时并重新计时 3,600ms
            coordinator.showNotice("第二条提示")
            assertEquals("第二条提示", coordinator.state.value.bannerMessage)
            assertEquals(1, cancelledCount)
            assertEquals(listOf(3_600L, 3_600L), recordedDelays)

            // 第二条到期后自动清空
            pendingGates[1].complete(Unit)
            assertNull(coordinator.state.value.bannerMessage)

            // 手动关闭应取消未完成的计时器并清空提示
            coordinator.showNotice("第三条提示")
            assertEquals("第三条提示", coordinator.state.value.bannerMessage)
            coordinator.dismissNotice()
            assertNull(coordinator.state.value.bannerMessage)
            assertEquals(2, cancelledCount)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun customWallpaperImportAndClear_andPreferenceTogglesAndClamping() {
        val scope = newScope()
        try {
            val prefs = FakeShellPreferencesPort()
            val wallpaperPort = FakeWallpaperImportPort()
            val coordinator = WorkspaceShellCoordinator(scope, prefs, wallpaperPort)

            var pickInvoked = false
            val actions = coordinator.createActions { pickInvoked = true }
            actions.onPickCustomWallpaper()
            assertTrue(pickInvoked)

            // 导入成功
            coordinator.importCustomWallpaper("content://picker/1")
            assertEquals("content://picker/1", wallpaperPort.lastUriString)
            assertEquals("/files/custom_wallpapers/saved.jpg", prefs.prefs.value.customWallpaperPath)
            assertEquals(DeskScene.CUSTOM_WALLPAPER.id, prefs.prefs.value.selectedSceneId)
            assertEquals(
                WorkspaceShellCoordinator.NOTICE_WALLPAPER_IMPORTED,
                coordinator.state.value.bannerMessage
            )

            // 导入失败（空白错误消息时回退默认中文文案）
            wallpaperPort.nextImportResult = Result.failure(IllegalStateException("   "))
            coordinator.importCustomWallpaper("content://picker/2")
            assertEquals(
                WorkspaceShellCoordinator.NOTICE_WALLPAPER_IMPORT_FAILED,
                coordinator.state.value.bannerMessage
            )

            // 清除壁纸
            coordinator.clearCustomWallpaper()
            assertEquals(1, wallpaperPort.clearedCount)
            assertNull(prefs.prefs.value.customWallpaperPath)
            assertEquals(
                WorkspaceShellCoordinator.NOTICE_WALLPAPER_CLEARED,
                coordinator.state.value.bannerMessage
            )

            // 暗角透明度钳位与 NaN 防护
            actions.onCustomWallpaperScrimChange(0.95f)
            assertEquals(0.40f, prefs.prefs.value.customWallpaperScrimAlpha, 0.0001f)
            actions.onCustomWallpaperScrimChange(-0.5f)
            assertEquals(0f, prefs.prefs.value.customWallpaperScrimAlpha, 0.0001f)
            actions.onCustomWallpaperScrimChange(Float.NaN)
            assertEquals(
                WorkspaceShellCoordinator.DEFAULT_WALLPAPER_SCRIM_ALPHA,
                prefs.prefs.value.customWallpaperScrimAlpha,
                0.0001f
            )

            // 各类布尔开关翻转
            actions.onToggleNavRail()
            assertTrue(prefs.prefs.value.isNavRailCollapsed)
            actions.onToggleMusicDrawer()
            assertFalse(prefs.prefs.value.isMusicDrawerOpen)
            actions.onToggleTheme()
            assertTrue(prefs.prefs.value.isNightMode)
            actions.onToggleKeepScreenOn()
            assertFalse(prefs.prefs.value.keepScreenOn)
            actions.onSetStaticBackgroundPowerSave(true)
            assertTrue(prefs.prefs.value.staticBackgroundPowerSave)
            actions.onCustomWallpaperDarkThemeChange(false)
            assertFalse(prefs.prefs.value.customWallpaperUseDarkTheme)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun importCustomWallpaper_rethrowsCancellationException() {
        val scope = newScope()
        try {
            val prefs = FakeShellPreferencesPort()
            val wallpaperPort = FakeWallpaperImportPort().apply {
                throwOnImport = CancellationException("cancelled")
            }
            val coordinator = WorkspaceShellCoordinator(scope, prefs, wallpaperPort)

            coordinator.importCustomWallpaper("content://picker/cancel")

            // 取消异常不应被吞掉并转化为失败提示胶囊
            assertNull(coordinator.state.value.bannerMessage)
        } finally {
            scope.cancel()
        }
    }
}
