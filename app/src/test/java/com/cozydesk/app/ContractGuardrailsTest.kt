package com.cozydesk.app

import androidx.compose.ui.unit.dp
import com.cozydesk.app.domain.model.WorkspaceDestination
import com.cozydesk.app.ui.theme.WindowLayoutPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CozyDesk 仓库级硬性契约守卫测试（本地 `testDebugUnitTest` 与 CI `PR Check` 共用同一门禁）。
 *
 * 将原本仅靠 AGENTS.md 散文约束的规则转化为可自动失败的检查，并附带针对历史真实回退的负例证明。
 */
class ContractGuardrailsTest {

    private fun resolveRepoRoot(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "app/src/main").isDirectory) {
                return dir
            }
            dir = dir.parentFile
        }
        error("无法从 ${File("").absolutePath} 定位 CozyDesk 仓库根目录")
    }

    private fun stripKotlinComments(source: String): String {
        val withoutBlock = Regex("""/\*[\s\S]*?\*/""").replace(source) { match ->
            match.value.replace(Regex("[^\n]"), " ")
        }
        return Regex("""//[^\n]*""").replace(withoutBlock, "")
    }

    private fun findPureBlackWhiteViolations(source: String): List<String> {
        val code = stripKotlinComments(source)
        val pattern = Regex("""\bColor\.(White|Black)\b|0x[Ff]{2}(?:000000|[Ff]{6})\b|#(?:000000|[Ff]{6})\b""")
        return pattern.findAll(code).map { it.value }.toList()
    }

    private fun findNonZeroShadowElevations(source: String): List<String> {
        val code = stripKotlinComments(source)
        val pattern = Regex("""shadowElevation\s*=\s*(?!0(?:\.0+)?\.dp\b)([^\s,)]+)""")
        return pattern.findAll(code).mapNotNull { match ->
            val windowStart = (match.range.first - 260).coerceAtLeast(0)
            val before = code.substring(windowStart, match.range.first)
            val isOpaqueAccentCircle =
                Regex("""shape\s*=\s*CircleShape""").containsMatchIn(before) &&
                    Regex("""color\s*=\s*(?:deskColors\.primaryAccent|activeAccent)\b""").containsMatchIn(before)
            if (isOpaqueAccentCircle) null else match.groupValues[0]
        }.toList()
    }

    private fun findDestructiveMigrationViolations(source: String): List<String> {
        val code = stripKotlinComments(source)
        return Regex("""\bfallbackToDestructiveMigration(?:OnDowngrade|From)?\b""")
            .findAll(code)
            .map { it.value }
            .toList()
    }

    private fun findWhiteNoiseAudioFocusViolations(source: String): List<String> {
        val code = stripKotlinComments(source)
        val violations = mutableListOf<String>()
        if (Regex("""handleAudioFocus\s*=\s*true""").containsMatchIn(code)) {
            violations += "WhiteNoiseMixerEngine 不得启用 handleAudioFocus = true"
        }
        if (Regex("""\brequestAudioFocus\b""").containsMatchIn(code)) {
            violations += "WhiteNoiseMixerEngine 不得调用 requestAudioFocus"
        }
        if (!Regex("""setAudioAttributes\s*\([^)]*false""").containsMatchIn(code)) {
            violations += "WhiteNoiseMixerEngine 必须显式配置 setAudioAttributes(..., false)"
        }
        return violations
    }

    private fun findMissingDialogBlurViolations(source: String): Boolean {
        val code = stripKotlinComments(source)
        return Regex("""\bDialog\s*\(""").containsMatchIn(code) &&
            !Regex("""\bDialogWindowBlurEffect\s*\(""").containsMatchIn(code)
    }

    private fun findUiOpenInputStreamViolations(source: String): List<String> {
        val code = stripKotlinComments(source)
        return Regex("""\bopenInputStream\s*\(""").findAll(code).map { it.value }.toList()
    }

    private fun findDefaultDestinationHardcoding(source: String): List<String> {
        val code = stripKotlinComments(source)
        return Regex("""val\s+destination\s*:\s*WorkspaceDestination\s*=\s*WorkspaceDestination\.(?!DEFAULT\b)\w+""")
            .findAll(code)
            .map { it.value }
            .toList()
    }

    private fun checkGradleLintVersion(gradleProps: String): Boolean =
        gradleProps.lines().any { it.trim() == "android.experimental.lint.version=8.13.0" }

    private fun findAiWorkflowDrift(yaml: String): List<String> {
        val issues = mutableListOf<String>()
        if (yaml.contains("WorkspaceDestination.FOCUS_SPACE")) {
            issues += "ai-issue-fix.yml 不得再硬编码过时的默认入口 WorkspaceDestination.FOCUS_SPACE，请仅引用 AGENTS.md"
        }
        if (!yaml.contains("./gradlew testDebugUnitTest lintDebug assembleDebug")) {
            issues += "ai-issue-fix.yml 必须执行完整门禁 ./gradlew testDebugUnitTest lintDebug assembleDebug"
        }
        return issues
    }

    private fun findReadmeDefaultEntryDrift(readme: String): Boolean =
        readme.contains("默认启动仍保持「专注空间」")

    // === 真实仓库守卫断言 ===

    @Test
    fun mainKotlinSources_respectColorShadowMigrationAndStreamContracts() {
        val root = resolveRepoRoot()
        val mainJavaDir = File(root, "app/src/main/java")
        val kotlinFiles = mainJavaDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("应扫描到 Kotlin 源码文件", kotlinFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        for (file in kotlinFiles) {
            val rel = file.relativeTo(root).path.replace('\\', '/')
            val content = file.readText(Charsets.UTF_8)

            findPureBlackWhiteViolations(content).forEach {
                violations += "$rel: 禁止硬编码纯白/纯黑 '$it'，请改用 LocalStudyDeskColors / CozyPalette"
            }
            findNonZeroShadowElevations(content).forEach {
                violations += "$rel: 禁止非零 '$it'（HWUI 半透明圆角阴影渗色，见 4a6f7ca），请保持 shadowElevation = 0.dp"
            }
            findDestructiveMigrationViolations(content).forEach {
                violations += "$rel: 禁止 Room '$it'，请提供显式 Migration"
            }
            if (rel.startsWith("app/src/main/java/com/cozydesk/app/ui/")) {
                if (findMissingDialogBlurViolations(content)) {
                    violations += "$rel: 使用 Dialog(...) 必须配对调用 DialogWindowBlurEffect(...)（见 FrostedGlass.kt）"
                }
                if (findUiOpenInputStreamViolations(content).isNotEmpty()) {
                    violations += "$rel: UI 层禁止直接调用 openInputStream（防 ColorOS 一次性流崩溃，见 645c416），请委托仓库/Manager"
                }
            }
            if (rel.endsWith("WorkspaceUiState.kt") || rel.endsWith("WorkspaceViewModel.kt")) {
                findDefaultDestinationHardcoding(content).forEach {
                    violations += "$rel: 请使用 WorkspaceDestination.DEFAULT 作为唯一默认入口源，避免 '$it'"
                }
            }
        }

        assertTrue("发现违反仓库硬性契约的源码:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun whiteNoiseMixerEngine_neverRequestsAudioFocus() {
        val root = resolveRepoRoot()
        val file = File(root, "app/src/main/java/com/cozydesk/app/core/audio/WhiteNoiseMixerEngine.kt")
        val violations = findWhiteNoiseAudioFocusViolations(file.readText(Charsets.UTF_8))
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun gradlePropertiesWorkflowAndDocs_stayAlignedWithSingleSourceOfTruth() {
        val root = resolveRepoRoot()
        val gradleProps = File(root, "gradle.properties").readText(Charsets.UTF_8)
        assertTrue(
            "gradle.properties 必须保留 android.experimental.lint.version=8.13.0 以兼容 android-37.2 SDK 目录",
            checkGradleLintVersion(gradleProps)
        )

        val aiWorkflow = File(root, ".github/workflows/ai-issue-fix.yml").readText(Charsets.UTF_8)
        val workflowIssues = findAiWorkflowDrift(aiWorkflow)
        assertTrue(workflowIssues.joinToString("\n"), workflowIssues.isEmpty())

        val readme = File(root, "README.md").readText(Charsets.UTF_8)
        assertFalse(
            "README.md 不得包含过时的「默认启动仍保持「专注空间」」表述",
            findReadmeDefaultEntryDrift(readme)
        )

        assertEquals(WorkspaceDestination.DASHBOARD, WorkspaceDestination.DEFAULT)
    }

    @Test
    fun windowLayoutPolicy_preservesTabletAndSplitScreenBreakpoints() {
        assertEquals(1100.dp, WindowLayoutPolicy.WIDE_SCREEN_MIN_WIDTH)
        assertEquals(720.dp, WindowLayoutPolicy.COMPACT_MIN_WIDTH)
        assertEquals(580.dp, WindowLayoutPolicy.COMPACT_MIN_HEIGHT)
        assertTrue(WindowLayoutPolicy.isWideScreen(1100.dp, 580.dp))
        assertFalse(WindowLayoutPolicy.isWideScreen(1099.dp, 580.dp))
        assertTrue(WindowLayoutPolicy.isCompactWindow(719.dp, 800.dp))
        assertTrue(WindowLayoutPolicy.isCompactWindow(1200.dp, 579.dp))
        assertEquals(78.dp, WindowLayoutPolicy.estimatedPomodoroBannerHeight(700.dp))
        assertEquals(96.dp, WindowLayoutPolicy.estimatedPomodoroBannerHeight(600.dp))
        assertEquals(114.dp, WindowLayoutPolicy.estimatedPomodoroBannerHeight(360.dp))
        assertEquals(142.dp, WindowLayoutPolicy.estimatedPomodoroBannerHeight(359.dp))
        assertEquals(760.dp, WindowLayoutPolicy.focusBannerMaxWidth(600.dp))
        assertEquals(560.dp, WindowLayoutPolicy.focusBannerMaxWidth(599.dp))
    }

    @Test
    fun appContainer_neverRunsInitBeforeLazyDelegates() {
        val root = resolveRepoRoot()
        val file = File(root, "app/src/main/java/com/cozydesk/app/core/di/AppContainer.kt")
        val source = file.readText(Charsets.UTF_8)
        assertFalse(
            "AppContainer 的 init 块不得位于 by lazy 委托之前，否则 Dispatchers.Main.immediate 在 Application.onCreate 中同步访问未初始化的 lazy delegate 会直接 NPE 崩溃",
            hasInitBeforeLazyDelegate(source)
        )
    }

    private fun hasInitBeforeLazyDelegate(source: String): Boolean {
        val initIdx = Regex("""\binit\s*\{""").find(source)?.range?.first ?: return false
        val lastLazyIdx = Regex("""\bby\s+lazy\b""").findAll(source).lastOrNull()?.range?.first ?: return false
        return initIdx < lastLazyIdx
    }

    // === 历史真实错误负例证明（证明每一条守卫确实会拦截回退） ===

    @Test
    fun guardrailValidators_catchKnownHistoricalRegressions() {
        assertTrue(findPureBlackWhiteViolations("val c = Color.White").isNotEmpty())
        assertTrue(findPureBlackWhiteViolations("val c = Color(0xFF000000)").isNotEmpty())
        assertTrue(findPureBlackWhiteViolations("// Color.White 仅注释应忽略").isEmpty())

        assertTrue(findNonZeroShadowElevations("Surface(shadowElevation = 6.dp)").isNotEmpty())
        assertTrue(findNonZeroShadowElevations("Surface(shadowElevation = 0.dp)").isEmpty())

        assertTrue(findDestructiveMigrationViolations("Room.databaseBuilder(...).fallbackToDestructiveMigration()").isNotEmpty())

        assertTrue(findWhiteNoiseAudioFocusViolations("builder.setAudioAttributes(attrs, true)").isNotEmpty())
        assertTrue(findWhiteNoiseAudioFocusViolations("builder.setAudioAttributes(attrs, handleAudioFocus = true)").isNotEmpty())

        assertTrue(findMissingDialogBlurViolations("@Composable fun D() { Dialog(onDismissRequest = {}) {} }"))
        assertFalse(findMissingDialogBlurViolations("@Composable fun D() { Dialog(onDismissRequest = {}) { DialogWindowBlurEffect() } }"))

        assertTrue(findUiOpenInputStreamViolations("resolver.openInputStream(uri)").isNotEmpty())
        assertTrue(findDefaultDestinationHardcoding("val destination: WorkspaceDestination = WorkspaceDestination.FOCUS_SPACE").isNotEmpty())
        assertTrue(findDefaultDestinationHardcoding("val destination: WorkspaceDestination = WorkspaceDestination.DEFAULT").isEmpty())

        assertFalse(checkGradleLintVersion("android.useAndroidX=true\n"))
        assertTrue(findAiWorkflowDrift("默认入口为 WorkspaceDestination.FOCUS_SPACE\n./gradlew testDebugUnitTest assembleDebug").size == 2)
        assertTrue(findReadmeDefaultEntryDrift("应用默认启动仍保持「专注空间」零干扰体验"))
        assertTrue(hasInitBeforeLazyDelegate("init { launch { repo.flow } }\nval repo by lazy { Repo() }"))
        assertFalse(hasInitBeforeLazyDelegate("val repo by lazy { Repo() }\ninit { launch { repo.flow } }"))
    }
}
