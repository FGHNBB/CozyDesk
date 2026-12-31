package com.cozydesk.app.ui.workspace.coordinator

import com.cozydesk.app.data.repository.AutoBackupOutcome
import com.cozydesk.app.data.repository.AutoBackupTrigger
import com.cozydesk.app.data.repository.NoteConflictChoice
import com.cozydesk.app.data.repository.QuickNoteConflict
import com.cozydesk.app.data.repository.QuickNoteConflictResolution
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupRestoreResult
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.RecentCheckInRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsBackupCoordinatorTest {

    private class FakeCheckInStore(
        initialTodayCheckIn: DailyCheckIn? = null
    ) : CheckInStorePort {
        val statsFlow = MutableStateFlow(CheckInStats())
        val todayFlow = MutableStateFlow(initialTodayCheckIn)
        val allFlow = MutableStateFlow<List<DailyCheckIn>>(emptyList())
        val heatmapFlow = MutableStateFlow<List<HeatmapCell>>(emptyList())
        val recentFlow = MutableStateFlow<List<RecentCheckInRecord>>(emptyList())

        val savedCalls = mutableListOf<Pair<CheckInMood, String>>()
        var saveHandler: suspend (CheckInMood, String) -> Unit = { mood, note ->
            val record = DailyCheckIn(
                dateEpochDay = 20_500L,
                mood = mood,
                note = note.trim(),
                updatedAt = 1_760_000_000_000L
            )
            todayFlow.value = record
            allFlow.value = listOf(record)
        }

        override fun observeStats(): Flow<CheckInStats> = statsFlow
        override fun observeTodayCheckIn(): Flow<DailyCheckIn?> = todayFlow
        override fun observeAllCheckIns(): Flow<List<DailyCheckIn>> = allFlow
        override fun observeHeatmap365(): Flow<List<HeatmapCell>> = heatmapFlow
        override fun observeRecentRecords(): Flow<List<RecentCheckInRecord>> = recentFlow

        override suspend fun saveCheckIn(mood: CheckInMood, note: String) {
            savedCalls += mood to note
            saveHandler(mood, note)
        }
    }

    private class FakeBackupPort : BackupPort {
        var exportCallCount = 0
        var importCallCount = 0
        var lastExportVersion: String? = null
        var lastImportRequest: Pair<String, BackupRestoreMode>? = null
        var lastNoteConflictResolutions: Map<String, QuickNoteConflictResolution> = emptyMap()

        var exportHandler: suspend (String) -> String = { "{\"schemaVersion\":1}" }
        var inspectConflictsHandler: suspend (String) -> Result<List<QuickNoteConflict>> =
            { Result.success(emptyList()) }
        var importHandler: suspend (String, BackupRestoreMode) -> Result<BackupRestoreResult> =
            { _, mode ->
                Result.success(
                    BackupRestoreResult(
                        mode = mode,
                        importedTaskCount = 2,
                        importedSessionCount = 1,
                        importedCheckInCount = 0,
                        restoredPreferences = true
                    )
                )
            }

        override suspend fun exportBackupJson(appVersionName: String): String {
            exportCallCount++
            lastExportVersion = appVersionName
            return exportHandler(appVersionName)
        }

        override suspend fun inspectMergeNoteConflicts(rawJson: String): Result<List<QuickNoteConflict>> =
            inspectConflictsHandler(rawJson)

        override suspend fun importBackupJson(
            rawJson: String,
            mode: BackupRestoreMode,
            noteConflictResolutions: Map<String, QuickNoteConflictResolution>
        ): Result<BackupRestoreResult> {
            importCallCount++
            lastImportRequest = rawJson to mode
            lastNoteConflictResolutions = noteConflictResolutions
            return importHandler(rawJson, mode)
        }
    }

    private class FakeAutoBackupPort : AutoBackupPort {
        val triggers = mutableListOf<AutoBackupTrigger>()
        var enabledValue: Boolean = false
        var retentionValue: Int = 7
        var lastFolderUri: String? = null

        override suspend fun setEnabled(enabled: Boolean) {
            enabledValue = enabled
        }

        override suspend fun setRetentionCount(count: Int) {
            retentionValue = count
        }

        override suspend fun selectFolder(treeUriString: String): Result<String> {
            lastFolderUri = treeUriString
            return Result.success("Backups")
        }

        override suspend fun trigger(trigger: AutoBackupTrigger): AutoBackupOutcome {
            triggers += trigger
            return AutoBackupOutcome.Success("cozydesk-auto-backup-2026-04-10.json", emptyList(), 1_000L)
        }
    }

    private class Harness(
        initialTodayCheckIn: DailyCheckIn? = null,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        val autoBackupPort: FakeAutoBackupPort? = null
    ) {
        val checkInStore = FakeCheckInStore(initialTodayCheckIn)
        val backupPort = FakeBackupPort()
        val weeklyFocusMinutesFlow = MutableStateFlow(0)
        val notices = mutableListOf<String>()
        val events = mutableListOf<String>()
        var preferencesRestoredCount = 0
        var onPreferencesRestoredHandler: suspend () -> Unit = {
            preferencesRestoredCount++
            events += "preferences_restored"
        }

        val coordinator = InsightsBackupCoordinator(
            checkInStore = checkInStore,
            backupPort = backupPort,
            weeklyFocusMinutesFlow = weeklyFocusMinutesFlow,
            scope = scope,
            onNotice = { msg ->
                notices += msg
                events += "notice:$msg"
            },
            onPreferencesRestored = { onPreferencesRestoredHandler() },
            ioDispatcher = Dispatchers.Unconfined,
            autoBackupPort = autoBackupPort
        )
    }

    @Test
    fun insightsFlow_combinesAllStreamsIntoInsightsUiSlice() = runBlocking {
        val today = DailyCheckIn(20_500L, CheckInMood.FOCUSED, "完成高数", 100L)
        val stats = CheckInStats(currentStreak = 5, longestStreak = 12, totalDays = 20, isCheckedInToday = true)
        val cells = listOf(HeatmapCell(dateEpochDay = 20_500L, focusMinutes = 90, focusRounds = 3, checkedIn = true, level = 3))
        val recents = listOf(RecentCheckInRecord(checkIn = today, focusMinutes = 90, focusRounds = 3))

        val harness = Harness(initialTodayCheckIn = today)
        harness.checkInStore.statsFlow.value = stats
        harness.checkInStore.allFlow.value = listOf(today)
        harness.checkInStore.heatmapFlow.value = cells
        harness.checkInStore.recentFlow.value = recents
        harness.weeklyFocusMinutesFlow.value = 340

        val slice = harness.coordinator.insightsFlow.first()

        assertEquals(stats, slice.checkInStats)
        assertEquals(today, slice.todayCheckIn)
        assertEquals(listOf(today), slice.allCheckIns)
        assertEquals(cells, slice.heatmapCells)
        assertEquals(recents, slice.recentCheckIns)
        assertEquals(340, slice.weeklyFocusMinutes)
    }

    @Test
    fun saveDailyCheckIn_firstCheckInShowsCompletedNoticeAndSecondShowsUpdatedNotice() = runBlocking {
        val harness = Harness(initialTodayCheckIn = null)

        harness.coordinator.saveDailyCheckIn(CheckInMood.FOCUSED, "心流在线")
        harness.coordinator.saveDailyCheckIn(CheckInMood.CALM, "复盘错题")

        assertEquals(
            listOf(
                CheckInMood.FOCUSED to "心流在线",
                CheckInMood.CALM to "复盘错题"
            ),
            harness.checkInStore.savedCalls
        )
        assertEquals(
            listOf(
                "今日签到完成（${CheckInMood.FOCUSED.emoji} ${CheckInMood.FOCUSED.label}）",
                "今日签到已更新（${CheckInMood.CALM.emoji} ${CheckInMood.CALM.label}）"
            ),
            harness.notices
        )
    }

    @Test
    fun saveDailyCheckIn_failureShowsMessageOrChineseFallback() = runBlocking {
        val harness = Harness()

        harness.checkInStore.saveHandler = { _, _ -> throw IllegalStateException("磁盘空间不足") }
        harness.coordinator.saveDailyCheckIn(CheckInMood.TIRED, "记录")

        harness.checkInStore.saveHandler = { _, _ -> throw IllegalStateException("   ") }
        harness.coordinator.saveDailyCheckIn(CheckInMood.STEADY, "记录")

        assertEquals(
            listOf("磁盘空间不足", "保存签到记录失败，请重试"),
            harness.notices
        )
    }

    @Test
    fun saveDailyCheckIn_rethrowsCancellationExceptionWithoutErrorNotice() = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        val harness = Harness(scope = scope)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var completionCause: Throwable? = null

        harness.checkInStore.saveHandler = { _, _ ->
            started.complete(Unit)
            release.await()
            throw CancellationException("check-in cancelled")
        }
        harness.coordinator.saveDailyCheckIn(CheckInMood.FOCUSED, "取消测试")
        started.await()

        val child = job.children.single()
        child.invokeOnCompletion { completionCause = it }
        release.complete(Unit)
        child.join()

        assertTrue("child job 应处于已取消状态", child.isCancelled)
        assertTrue("完成原因应为 CancellationException", completionCause is CancellationException)
        assertEquals("check-in cancelled", completionCause?.message)
        assertTrue("CancellationException 必须向上传播而不是被吞掉", harness.notices.isEmpty())
        job.cancel()
    }

    @Test
    fun exportBackupJson_successUpdatesStatusPostsNoticeAndResetsBusy() = runBlocking {
        val harness = Harness()
        harness.backupPort.exportHandler = { version -> """{"version":"$version"}""" }

        val result = harness.coordinator.exportBackupJson("1.1.0")

        assertTrue(result.isSuccess)
        assertEquals("""{"version":"1.1.0"}""", result.getOrNull())
        assertEquals("1.1.0", harness.backupPort.lastExportVersion)
        val expected = "已导出脱敏 JSON 备份（不含网易云 Cookie 与壁纸路径）"
        assertEquals(expected, harness.coordinator.backupState.value.backupStatusMessage)
        assertEquals(listOf(expected), harness.notices)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
    }

    @Test
    fun exportBackupJson_failureUpdatesStatusPostsNoticeAndResetsBusy() = runBlocking {
        val harness = Harness()

        harness.backupPort.exportHandler = { throw IllegalStateException("序列化失败") }
        val firstFailure = harness.coordinator.exportBackupJson("1.1.0")
        assertTrue(firstFailure.isFailure)
        assertEquals("导出备份失败：序列化失败", harness.coordinator.backupState.value.backupStatusMessage)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)

        harness.backupPort.exportHandler = { throw IllegalStateException("") }
        val secondFailure = harness.coordinator.exportBackupJson("1.1.0")
        assertTrue(secondFailure.isFailure)
        assertEquals("导出备份失败：未知错误", harness.coordinator.backupState.value.backupStatusMessage)
        assertEquals(
            listOf("导出备份失败：序列化失败", "导出备份失败：未知错误"),
            harness.notices
        )
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
    }

    @Test
    fun exportBackupJson_rejectsReentrantExportWhileBusy() = runBlocking {
        val harness = Harness()
        val exportStarted = CompletableDeferred<Unit>()
        val releaseExport = CompletableDeferred<String>()
        harness.backupPort.exportHandler = {
            exportStarted.complete(Unit)
            releaseExport.await()
        }

        val firstExport = async { harness.coordinator.exportBackupJson("1.1.0") }
        exportStarted.await()

        assertTrue(harness.coordinator.backupState.value.isBackupBusy)
        val secondExport = harness.coordinator.exportBackupJson("1.1.0")

        assertTrue(secondExport.isFailure)
        assertEquals("备份任务正在进行中，请稍候", secondExport.exceptionOrNull()?.message)
        assertEquals(1, harness.backupPort.exportCallCount)

        releaseExport.complete("{\"ok\":true}")
        assertEquals("{\"ok\":true}", firstExport.await().getOrNull())
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
    }

    @Test
    fun exportBackupJson_rethrowsCancellationExceptionAndResetsBusy() = runBlocking {
        val harness = Harness()
        val expectedCancel = CancellationException("export cancelled")
        harness.backupPort.exportHandler = { throw expectedCancel }

        var caught: CancellationException? = null
        try {
            harness.coordinator.exportBackupJson("1.1.0")
        } catch (e: CancellationException) {
            caught = e
        }

        assertEquals(expectedCancel, caught)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
        assertNull(harness.coordinator.backupState.value.backupStatusMessage)
        assertTrue(harness.notices.isEmpty())
    }

    @Test
    fun importBackupJson_successInvokesOnPreferencesRestoredAndUsesSummaryOrFallback() = runBlocking {
        val harness = Harness()

        harness.backupPort.importHandler = { _, mode ->
            Result.success(
                BackupRestoreResult(
                    mode = mode,
                    importedTaskCount = 2,
                    importedSessionCount = 1,
                    importedCheckInCount = 0,
                    restoredPreferences = true,
                    summaryMessage = ""
                )
            )
        }
        harness.coordinator.importBackupJson("{}", BackupRestoreMode.MERGE_DEDUPLICATE)

        assertEquals("{}" to BackupRestoreMode.MERGE_DEDUPLICATE, harness.backupPort.lastImportRequest)
        assertEquals(1, harness.preferencesRestoredCount)
        val fallbackMsg = "已通过合并去重恢复 3 条数据"
        assertEquals(listOf("preferences_restored", "notice:$fallbackMsg"), harness.events)
        assertEquals(fallbackMsg, harness.coordinator.backupState.value.backupStatusMessage)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)

        harness.backupPort.importHandler = { _, mode ->
            Result.success(
                BackupRestoreResult(
                    mode = mode,
                    importedTaskCount = 4,
                    restoredPreferences = true,
                    summaryMessage = "自定义恢复完成摘要"
                )
            )
        }
        harness.coordinator.importBackupJson("{\"v\":1}", BackupRestoreMode.REPLACE_ALL)

        assertEquals(2, harness.preferencesRestoredCount)
        assertEquals("自定义恢复完成摘要", harness.coordinator.backupState.value.backupStatusMessage)
        assertEquals(listOf(fallbackMsg, "自定义恢复完成摘要"), harness.notices)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
    }

    @Test
    fun importBackupJson_failureSkipsOnPreferencesRestoredAndResetsBusy() = runBlocking {
        val harness = Harness()

        harness.backupPort.importHandler = { _, _ -> Result.failure(IllegalArgumentException("JSON 无效")) }
        harness.coordinator.importBackupJson("{bad", BackupRestoreMode.MERGE_DEDUPLICATE)

        harness.backupPort.importHandler = { _, _ -> Result.failure(IllegalArgumentException("  ")) }
        harness.coordinator.importBackupJson("{}", BackupRestoreMode.REPLACE_ALL)

        assertEquals(0, harness.preferencesRestoredCount)
        assertEquals(listOf("JSON 无效", "导入备份失败"), harness.notices)
        assertEquals("导入备份失败", harness.coordinator.backupState.value.backupStatusMessage)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
    }

    @Test
    fun importBackupJson_guardsReentrancyAgainstConcurrentImportAndExport() = runBlocking {
        val harness = Harness()
        val importStarted = CompletableDeferred<Unit>()
        val releaseImport = CompletableDeferred<Result<BackupRestoreResult>>()
        harness.backupPort.importHandler = { _, _ ->
            importStarted.complete(Unit)
            releaseImport.await()
        }

        harness.coordinator.importBackupJson("{}", BackupRestoreMode.MERGE_DEDUPLICATE)
        importStarted.await()

        assertTrue(harness.coordinator.backupState.value.isBackupBusy)

        // 并发导入应被拒并提示忙碌
        harness.coordinator.importBackupJson("{\"second\":true}", BackupRestoreMode.REPLACE_ALL)
        assertEquals(1, harness.backupPort.importCallCount)
        assertEquals(listOf("备份任务正在进行中，请稍候"), harness.notices)

        // 并发导出同样受 isBackupBusy 互斥保护
        val exportResult = harness.coordinator.exportBackupJson("1.1.0")
        assertTrue(exportResult.isFailure)
        assertEquals("备份任务正在进行中，请稍候", exportResult.exceptionOrNull()?.message)
        assertEquals(0, harness.backupPort.exportCallCount)

        releaseImport.complete(
            Result.success(
                BackupRestoreResult(
                    mode = BackupRestoreMode.MERGE_DEDUPLICATE,
                    importedTaskCount = 1,
                    summaryMessage = "恢复成功"
                )
            )
        )
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
        assertEquals(1, harness.preferencesRestoredCount)
        assertEquals("恢复成功", harness.coordinator.backupState.value.backupStatusMessage)
    }

    @Test
    fun importBackupJson_rethrowsCancellationExceptionWithoutRestoringPrefsAndResetsBusy() = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        val harness = Harness(scope = scope)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var completionCause: Throwable? = null

        harness.backupPort.importHandler = { _, _ ->
            started.complete(Unit)
            release.await()
            throw CancellationException("import cancelled")
        }

        harness.coordinator.importBackupJson("{}", BackupRestoreMode.REPLACE_ALL)
        started.await()

        val child = job.children.single()
        child.invokeOnCompletion { completionCause = it }
        release.complete(Unit)
        child.join()

        assertTrue("child job 应处于已取消状态", child.isCancelled)
        assertTrue("完成原因应为 CancellationException", completionCause is CancellationException)
        assertEquals("import cancelled", completionCause?.message)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
        assertEquals(0, harness.preferencesRestoredCount)
        assertNull(harness.coordinator.backupState.value.backupStatusMessage)
        assertTrue(harness.notices.isEmpty())
        job.cancel()
    }

    @Test
    fun updateBackupStatusMessage_andCreateActionsWorkAsExpected() = runBlocking {
        val harness = Harness()
        harness.coordinator.updateBackupStatusMessage("准备就绪")
        assertEquals("准备就绪", harness.coordinator.backupState.value.backupStatusMessage)
        harness.coordinator.updateBackupStatusMessage(null)
        assertNull(harness.coordinator.backupState.value.backupStatusMessage)

        val invoked = mutableListOf<String>()
        val actions = harness.coordinator.createActions(
            onExportBackupJson = { invoked += "export" },
            onImportBackupJson = { mode -> invoked += "import:${mode.name}" },
            onCopyDiagnostics = { invoked += "copy_diag" },
            onOpenGitHubBugIssue = { invoked += "open_issue" }
        )

        actions.onSaveCheckIn(CheckInMood.STEADY, "测试")
        actions.onExportBackupJson()
        actions.onImportBackupJson(BackupRestoreMode.MERGE_DEDUPLICATE)
        actions.onCopyDiagnostics()
        actions.onOpenGitHubBugIssue()

        assertEquals(listOf(CheckInMood.STEADY to "测试"), harness.checkInStore.savedCalls)
        assertEquals(
            listOf("export", "import:MERGE_DEDUPLICATE", "copy_diag", "open_issue"),
            invoked
        )
    }

    @Test
    fun importBackupJson_mergeWithNoteConflictsPausesUntilResolvedWithInlineEdits() = runBlocking {
        val harness = Harness()
        val conflict = QuickNoteConflict(
            conflictKey = "note-1-1-1000-0",
            localNoteId = 1L,
            localContent = "本地笔记内容",
            localConvertedToTask = false,
            localCreatedAt = 1_000L,
            localUpdatedAt = 2_000L,
            backupContent = "备份笔记内容",
            backupConvertedToTask = true,
            backupCreatedAt = 1_000L,
            backupUpdatedAt = 3_000L
        )
        harness.backupPort.inspectConflictsHandler = { Result.success(listOf(conflict)) }

        harness.coordinator.importBackupJson("""{"schemaVersion":1}""", BackupRestoreMode.MERGE_DEDUPLICATE)

        // 有冲突时应暂停导入并暴露待解决冲突给对话框
        assertEquals(0, harness.backupPort.importCallCount)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
        assertEquals(
            listOf(conflict),
            harness.coordinator.backupState.value.pendingNoteConflictMerge?.conflicts
        )

        // 提交即时编辑后的解决结果
        val editedResolution = QuickNoteConflictResolution(
            conflictKey = conflict.conflictKey,
            localNoteId = conflict.localNoteId,
            choice = NoteConflictChoice.CUSTOM_EDITED,
            resolvedContent = "合并后的自定义笔记内容",
            resolvedConvertedToTask = true,
            resolvedUpdatedAt = 5_000L
        )
        harness.coordinator.resolvePendingNoteConflicts(listOf(editedResolution))

        assertNull(harness.coordinator.backupState.value.pendingNoteConflictMerge)
        assertEquals(1, harness.backupPort.importCallCount)
        assertEquals(
            mapOf(conflict.conflictKey to editedResolution),
            harness.backupPort.lastNoteConflictResolutions
        )
        assertEquals(1, harness.preferencesRestoredCount)
        assertFalse(harness.coordinator.backupState.value.isBackupBusy)
    }

    @Test
    fun saveDailyCheckIn_triggersAutoBackupOnSuccess() = runBlocking {
        val autoBackupPort = FakeAutoBackupPort()
        val harness = Harness(autoBackupPort = autoBackupPort)

        harness.coordinator.saveDailyCheckIn(CheckInMood.FOCUSED, "完成高数复盘")

        assertEquals(listOf(AutoBackupTrigger.DAILY_CHECK_IN), autoBackupPort.triggers)
    }
}
