package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.entity.QuickNoteEntity
import com.cozydesk.app.data.local.entity.TaskEntity
import com.cozydesk.app.domain.model.BackupQuickNote
import com.cozydesk.app.domain.model.BackupTask
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.TaskRepeatRule
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AutoBackupAndMergeTest {

    // === Fake Ports for AutoBackupManager ===

    private class FakeAutoBackupPreferencesPort(
        initial: UserPreferences = UserPreferences()
    ) : AutoBackupPreferencesPort {
        var prefs: UserPreferences = initial

        override suspend fun currentPreferences(): UserPreferences = prefs

        override suspend fun setAutoBackupFolder(uri: String?, name: String?) {
            prefs = prefs.copy(
                autoBackupFolderUri = uri,
                autoBackupFolderName = name,
                lastAutoBackupError = if (uri.isNullOrBlank()) prefs.lastAutoBackupError else null
            )
        }

        override suspend fun recordAutoBackupSuccess(timestampMillis: Long) {
            prefs = prefs.copy(
                lastAutoBackupAtMillis = timestampMillis,
                lastAutoBackupError = null
            )
        }

        override suspend fun recordAutoBackupFailure(errorMessage: String) {
            prefs = prefs.copy(lastAutoBackupError = errorMessage)
        }
    }

    private class FakeAutoBackupStoragePort : AutoBackupStoragePort {
        val files = linkedMapOf<String, String>()
        var failWithError: Throwable? = null
        var authorizeName: String = "CozyDeskBackups"
        var writeCount: Int = 0

        override suspend fun authorizeFolder(treeUriString: String): Result<String> {
            failWithError?.let { return Result.failure(it) }
            return Result.success(authorizeName)
        }

        override suspend fun writeDailyBackupAndCleanup(
            folderUri: String,
            fileName: String,
            jsonContent: String,
            retentionCount: Int
        ): Result<List<String>> {
            failWithError?.let { return Result.failure(it) }
            writeCount++
            // 覆盖同名当日文件，不产生重复堆叠
            files[fileName] = jsonContent
            val toDelete = AutoBackupPolicy.selectFilesToDelete(
                existingFileNames = files.keys.toList(),
                retentionCount = retentionCount,
                protectedFileName = fileName
            )
            toDelete.forEach { files.remove(it) }
            return Result.success(toDelete)
        }
    }

    // === 1. 自动备份命名、同日覆盖与滚动清理 ===

    @Test
    fun autoBackupPolicy_buildsDailyFileNameAndSanitizesRetention() {
        assertEquals(
            "cozydesk-auto-backup-2026-04-10.json",
            AutoBackupPolicy.buildDailyFileName(LocalDate.of(2026, 4, 10))
        )
        assertTrue(AutoBackupPolicy.isAutoBackupFileName("cozydesk-auto-backup-2026-04-10.json"))
        assertFalse(AutoBackupPolicy.isAutoBackupFileName("cozydesk-backup-20260410.json"))
        assertFalse(AutoBackupPolicy.isAutoBackupFileName("cozydesk-auto-backup-2026-99-99.json"))
        assertFalse(AutoBackupPolicy.isAutoBackupFileName("notes.txt"))

        assertEquals(3, AutoBackupPolicy.sanitizeRetentionCount(3))
        assertEquals(7, AutoBackupPolicy.sanitizeRetentionCount(7))
        assertEquals(14, AutoBackupPolicy.sanitizeRetentionCount(14))
        assertEquals(7, AutoBackupPolicy.sanitizeRetentionCount(5))
        assertEquals(7, AutoBackupPolicy.sanitizeRetentionCount(-1))
    }

    @Test
    fun autoBackupPolicy_rollingCleanupDeletesOnlyOldestAutoBackupsAndPreservesManualFiles() {
        val existing = listOf(
            "cozydesk-auto-backup-2026-04-01.json",
            "cozydesk-auto-backup-2026-04-02.json",
            "cozydesk-auto-backup-2026-04-03.json",
            "cozydesk-auto-backup-2026-04-04.json",
            "cozydesk-auto-backup-2026-04-05.json",
            "cozydesk-backup-20260301.json", // 手动导出备份，严禁删除
            "my-manual-export.json", // 无关 JSON，严禁删除
            "readme.txt", // 无关文件，严禁删除
            "cozydesk-auto-backup-2026-04-02 (1).json" // 非规范自动备份名，严禁误删
        )

        val toDelete = AutoBackupPolicy.selectFilesToDelete(
            existingFileNames = existing,
            retentionCount = 3,
            protectedFileName = "cozydesk-auto-backup-2026-04-05.json"
        )

        assertEquals(
            listOf(
                "cozydesk-auto-backup-2026-04-01.json",
                "cozydesk-auto-backup-2026-04-02.json"
            ),
            toDelete
        )
    }

    @Test
    fun autoBackupManager_sameDayTriggersOverwriteCleanlyAndRollingCleanupPreservesManualBackups() = runBlocking {
        var nowMs = LocalDate.of(2026, 4, 10)
            .atTime(9, 0)
            .atZone(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
        val clock = LocalCalendarClock(
            clockMillisProvider = { nowMs },
            zoneIdProvider = { ZoneId.of("UTC") }
        )
        val prefsPort = FakeAutoBackupPreferencesPort(
            UserPreferences(
                autoBackupEnabled = true,
                autoBackupRetentionCount = 3,
                autoBackupFolderUri = "content://tree/backup",
                autoBackupFolderName = "Backups"
            )
        )
        val storagePort = FakeAutoBackupStoragePort().apply {
            files["cozydesk-backup-20260401.json"] = """{"manual":true}"""
            files["cozydesk-auto-backup-2026-04-07.json"] = """{"day":7}"""
            files["cozydesk-auto-backup-2026-04-08.json"] = """{"day":8}"""
            files["cozydesk-auto-backup-2026-04-09.json"] = """{"day":9}"""
        }
        var exportCounter = 0
        val manager = AutoBackupManager(
            preferencesPort = prefsPort,
            storagePort = storagePort,
            exportBackupJson = { _, ts ->
                exportCounter++
                """{"schemaVersion":1,"exportedAt":$ts,"seq":$exportCounter}"""
            },
            calendarClock = clock,
            appVersionNameProvider = { "1.4.0" },
            ioDispatcher = Dispatchers.Unconfined
        )

        // 首次触发（应用启动）：写入 04-10 并滚动删除最旧的 04-07，手动备份完好无损
        val startupOutcome = manager.triggerStartupBackupOnce()
        assertTrue(startupOutcome is AutoBackupOutcome.Success)
        startupOutcome as AutoBackupOutcome.Success
        assertEquals("cozydesk-auto-backup-2026-04-10.json", startupOutcome.fileName)
        assertEquals(listOf("cozydesk-auto-backup-2026-04-07.json"), startupOutcome.deletedFileNames)
        assertTrue(storagePort.files.containsKey("cozydesk-backup-20260401.json"))
        assertFalse(storagePort.files.containsKey("cozydesk-auto-backup-2026-04-07.json"))
        assertEquals(nowMs, prefsPort.prefs.lastAutoBackupAtMillis)
        assertNull(prefsPort.prefs.lastAutoBackupError)

        // 重复启动调用应被幂等跳过
        val secondStartup = manager.triggerStartupBackupOnce()
        assertTrue(secondStartup is AutoBackupOutcome.Skipped)

        // 同日稍后（签到/番茄完成）：覆盖同一份 04-10 文件，不堆叠重复文件
        nowMs += 3_600_000L
        val checkInOutcome = manager.triggerAutoBackup(AutoBackupTrigger.DAILY_CHECK_IN)
        assertTrue(checkInOutcome is AutoBackupOutcome.Success)
        assertEquals(4, storagePort.files.size) // 1 manual + 3 auto (08, 09, 10)
        assertTrue(storagePort.files["cozydesk-auto-backup-2026-04-10.json"]!!.contains("\"seq\":2"))
        assertEquals(nowMs, prefsPort.prefs.lastAutoBackupAtMillis)
    }

    @Test
    fun autoBackupManager_permissionLostRecordsNonIntrusiveErrorAndClearsOnReauthorize() = runBlocking {
        val nowMs = LocalDate.of(2026, 4, 10)
            .atTime(10, 0)
            .atZone(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
        val clock = LocalCalendarClock(
            clockMillisProvider = { nowMs },
            zoneIdProvider = { ZoneId.of("UTC") }
        )
        val prefsPort = FakeAutoBackupPreferencesPort(
            UserPreferences(
                autoBackupEnabled = true,
                autoBackupRetentionCount = 7,
                autoBackupFolderUri = "content://tree/revoked",
                autoBackupFolderName = "OldFolder"
            )
        )
        val storagePort = FakeAutoBackupStoragePort().apply {
            failWithError = AutoBackupFolderUnavailableException("备份文件夹权限已失效，请重新选择文件夹")
        }
        val manager = AutoBackupManager(
            preferencesPort = prefsPort,
            storagePort = storagePort,
            exportBackupJson = { _, _ -> """{"schemaVersion":1}""" },
            calendarClock = clock,
            appVersionNameProvider = { "1.4.0" },
            ioDispatcher = Dispatchers.Unconfined
        )

        val outcome = manager.triggerAutoBackup(AutoBackupTrigger.POMODORO_FOCUS_COMPLETE)
        assertTrue(outcome is AutoBackupOutcome.Failure)
        outcome as AutoBackupOutcome.Failure
        assertTrue(outcome.permissionLost)
        assertEquals("备份文件夹权限已失效，请重新选择文件夹", prefsPort.prefs.lastAutoBackupError)

        // 用户重新选择有效目录后错误自动清除
        storagePort.failWithError = null
        storagePort.authorizeName = "NewCozyBackup"
        val reauth = manager.selectBackupFolder("content://tree/new-backup")
        assertTrue(reauth.isSuccess)
        assertEquals("content://tree/new-backup", prefsPort.prefs.autoBackupFolderUri)
        assertEquals("NewCozyBackup", prefsPort.prefs.autoBackupFolderName)
        assertNull(prefsPort.prefs.lastAutoBackupError)
    }

    @Test
    fun autoBackupManager_skipsSilentlyWhenDisabled() = runBlocking {
        val prefsPort = FakeAutoBackupPreferencesPort(
            UserPreferences(autoBackupEnabled = false, autoBackupFolderUri = "content://tree/backup")
        )
        val storagePort = FakeAutoBackupStoragePort()
        val manager = AutoBackupManager(
            preferencesPort = prefsPort,
            storagePort = storagePort,
            exportBackupJson = { _, _ -> """{"schemaVersion":1}""" },
            calendarClock = LocalCalendarClock(clockMillisProvider = { 1_000L }),
            appVersionNameProvider = { "1.4.0" },
            ioDispatcher = Dispatchers.Unconfined
        )

        val outcome = manager.triggerAutoBackup(AutoBackupTrigger.DAILY_CHECK_IN)
        assertTrue(outcome is AutoBackupOutcome.Skipped)
        assertEquals(0, storagePort.writeCount)
    }

    // === 2. 任务合并：取较新记录，且完成状态与进度永不回退 ===

    @Test
    fun taskMerge_neverRegressesCompletedStateAndKeepsMaxProgress() {
        val localCompleted = TaskEntity(
            id = 10L,
            title = "复习线代",
            subjectTag = "数学",
            estimatedPomodoros = 4,
            completedPomodoros = 4,
            isCompleted = true,
            createdAt = 1_000L,
            completedAt = 2_000L,
            repeatRule = TaskRepeatRule.NONE.name
        )
        // 备份中同一任务处于未完成且进度更少
        val incomingIncomplete = BackupTask(
            id = 10L,
            title = "复习线代",
            subjectTag = "数学",
            estimatedPomodoros = 4,
            completedPomodoros = 1,
            isCompleted = false,
            createdAt = 1_000L,
            completedAt = null
        )

        val merged1 = BackupMergeResolver.mergeTaskRecord(localCompleted, incomingIncomplete)
        assertTrue("本地已完成状态绝不能被未完成备份回退", merged1.isCompleted)
        assertEquals(4, merged1.completedPomodoros)
        assertEquals(2_000L, merged1.completedAt)

        // 反过来：本地未完成，备份已完成 -> 合并后晋升为已完成并取较新记录的元信息
        val localIncomplete = TaskEntity(
            id = 20L,
            title = "背诵英语核心词",
            subjectTag = "英语",
            estimatedPomodoros = 2,
            completedPomodoros = 1,
            isCompleted = false,
            createdAt = 1_000L,
            completedAt = null,
            isPinned = false
        )
        val incomingCompletedNewer = BackupTask(
            id = 20L,
            title = "背诵英语核心词（精简版）",
            subjectTag = "考研英语",
            estimatedPomodoros = 3,
            completedPomodoros = 3,
            isCompleted = true,
            createdAt = 1_000L,
            completedAt = 5_000L,
            isPinned = true
        )

        val plan = BackupMergeResolver.planTaskMerge(
            existingTasks = listOf(localIncomplete),
            incomingTasks = listOf(incomingCompletedNewer)
        )
        assertEquals(1, plan.tasksToUpdate.size)
        val merged2 = plan.tasksToUpdate.single()
        assertTrue(merged2.isCompleted)
        assertEquals(3, merged2.completedPomodoros)
        assertEquals(5_000L, merged2.completedAt)
        assertEquals("背诵英语核心词（精简版）", merged2.title)
        assertEquals("考研英语", merged2.subjectTag)
        assertTrue(merged2.isPinned)
    }

    // === 3. 签到合并：同日保留 updatedAt 更新的一方 ===

    @Test
    fun checkInMerge_sameEpochDayKeepsNewerUpdatedAt() {
        val localDay1 = DailyCheckIn(
            dateEpochDay = 20_500L,
            mood = CheckInMood.STEADY,
            note = "本地较旧心得",
            updatedAt = 10_000L
        )
        val localDay2 = DailyCheckIn(
            dateEpochDay = 20_501L,
            mood = CheckInMood.FOCUSED,
            note = "本地较新心得",
            updatedAt = 30_000L
        )

        val incoming = listOf(
            DailyCheckIn(20_500L, CheckInMood.FOCUSED, "备份更新心得", updatedAt = 20_000L),
            DailyCheckIn(20_501L, CheckInMood.TIRED, "备份较旧心得", updatedAt = 15_000L),
            DailyCheckIn(20_502L, CheckInMood.CALM, "全新一天签到", updatedAt = 25_000L)
        )

        val plan = BackupMergeResolver.planCheckInMerge(
            existingCheckIns = listOf(localDay1, localDay2),
            incomingCheckIns = incoming
        )

        assertEquals(2, plan.checkInsToUpsert.size)
        assertEquals(1, plan.skippedDuplicateCount)
        val byDay = plan.checkInsToUpsert.associateBy { it.dateEpochDay }
        assertEquals("备份更新心得", byDay[20_500L]?.note)
        assertEquals("全新一天签到", byDay[20_502L]?.note)
        assertNull(byDay[20_501L])
    }

    // === 4. 灵感便签冲突检测与即时编辑裁决 ===

    @Test
    fun quickNoteMerge_detectsIdAndCreatedAtConflictsAndAppliesInlineEditedResolution() {
        val localNotes = listOf(
            QuickNoteEntity(
                id = 1L,
                content = "本地修改后的公式推导",
                convertedToTask = false,
                createdAt = 1_000L,
                updatedAt = 2_000L
            ),
            QuickNoteEntity(
                id = 2L,
                content = "旧设备同时间创建的便签（本地版）",
                convertedToTask = false,
                createdAt = 3_000L,
                updatedAt = 3_500L
            ),
            QuickNoteEntity(
                id = 3L,
                content = "完全一致的便签",
                convertedToTask = true,
                createdAt = 4_000L,
                updatedAt = 4_100L
            )
        )

        val incomingNotes = listOf(
            // 同 id 但内容不同 -> 冲突 1
            BackupQuickNote(
                id = 1L,
                content = "备份里的公式推导补充",
                convertedToTask = true,
                createdAt = 1_000L,
                updatedAt = 2_500L
            ),
            // id = 0（旧版备份）但 createdAt 匹配且内容不同 -> 冲突 2
            BackupQuickNote(
                id = 0L,
                content = "旧设备同时间创建的便签（备份版）",
                convertedToTask = false,
                createdAt = 3_000L,
                updatedAt = 3_800L
            ),
            // 完全一致 -> 跳过重复，不报冲突
            BackupQuickNote(
                id = 3L,
                content = "完全一致的便签",
                convertedToTask = true,
                createdAt = 4_000L,
                updatedAt = 4_100L
            ),
            // 全新便签 -> 直接插入
            BackupQuickNote(
                id = 99L,
                content = "全新无冲突灵感",
                convertedToTask = false,
                createdAt = 9_000L,
                updatedAt = 9_000L
            )
        )

        val detectPlan = BackupMergeResolver.planQuickNoteMerge(
            existingNotes = localNotes,
            incomingNotes = incomingNotes
        )

        assertEquals(2, detectPlan.conflicts.size)
        assertEquals(1, detectPlan.notesToInsert.size)
        assertEquals("全新无冲突灵感", detectPlan.notesToInsert.single().content)
        assertEquals(1, detectPlan.skippedDuplicateCount)

        val conflict1 = detectPlan.conflicts[0]
        val conflict2 = detectPlan.conflicts[1]
        assertEquals(1L, conflict1.localNoteId)
        assertEquals(NoteConflictChoice.KEEP_BACKUP, conflict1.defaultChoice)
        assertEquals(2L, conflict2.localNoteId)

        // 用户对冲突 1 直接即时编辑合并内容，对冲突 2 选择保留本地
        val resolutions = mapOf(
            conflict1.conflictKey to QuickNoteConflictResolution(
                conflictKey = conflict1.conflictKey,
                localNoteId = conflict1.localNoteId,
                choice = NoteConflictChoice.CUSTOM_EDITED,
                resolvedContent = "融合后的公式推导（本地+备份）",
                resolvedConvertedToTask = true,
                resolvedUpdatedAt = 10_000L
            ),
            conflict2.conflictKey to QuickNoteConflictResolution(
                conflictKey = conflict2.conflictKey,
                localNoteId = conflict2.localNoteId,
                choice = NoteConflictChoice.KEEP_LOCAL,
                resolvedContent = conflict2.localContent,
                resolvedConvertedToTask = conflict2.localConvertedToTask,
                resolvedUpdatedAt = 10_000L
            )
        )

        val applyPlan = BackupMergeResolver.planQuickNoteMerge(
            existingNotes = localNotes,
            incomingNotes = incomingNotes,
            resolutions = resolutions
        )

        assertTrue(applyPlan.conflicts.isEmpty())
        assertEquals(1, applyPlan.notesToUpdate.size)
        val updated = applyPlan.notesToUpdate.single()
        assertEquals(1L, updated.id)
        assertEquals("融合后的公式推导（本地+备份）", updated.content)
        assertTrue(updated.convertedToTask)
        assertEquals(10_000L, updated.updatedAt)
        assertNotNull(applyPlan.notesToInsert.singleOrNull())
    }
}
