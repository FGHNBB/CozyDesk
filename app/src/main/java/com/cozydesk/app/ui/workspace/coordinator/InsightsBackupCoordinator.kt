package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.data.repository.AutoBackupOutcome
import com.cozydesk.app.data.repository.AutoBackupTrigger
import com.cozydesk.app.data.repository.PendingNoteConflictMerge
import com.cozydesk.app.data.repository.QuickNoteConflict
import com.cozydesk.app.data.repository.QuickNoteConflictResolution
import com.cozydesk.app.domain.model.BackupRestoreMode
import com.cozydesk.app.domain.model.BackupRestoreResult
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.CheckInStats
import com.cozydesk.app.domain.model.DailyCheckIn
import com.cozydesk.app.domain.model.FocusSessionRecord
import com.cozydesk.app.domain.model.HeatmapCell
import com.cozydesk.app.domain.model.RecentCheckInRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 签到打卡、本地脱敏备份、自动静默备份与诊断 UI 动作集合。
 */
@Immutable
data class InsightsBackupActions(
    val onSaveCheckIn: (CheckInMood, String) -> Unit,
    val onExportBackupJson: () -> Unit,
    val onImportBackupJson: (BackupRestoreMode) -> Unit,
    val onCopyDiagnostics: () -> Unit,
    val onOpenGitHubBugIssue: () -> Unit,
    val onSetAutoBackupEnabled: (Boolean) -> Unit = {},
    val onSetAutoBackupRetentionCount: (Int) -> Unit = {},
    val onPickAutoBackupFolder: () -> Unit = {},
    val onTriggerManualAutoBackup: () -> Unit = {},
    val onResolveNoteConflicts: (List<QuickNoteConflictResolution>) -> Unit = {},
    val onDismissNoteConflicts: () -> Unit = {}
)

/**
 * 签到、热力图与本周专注聚合状态切片。
 */
data class InsightsUiSlice(
    val checkInStats: CheckInStats = CheckInStats(),
    val todayCheckIn: DailyCheckIn? = null,
    val allCheckIns: List<DailyCheckIn> = emptyList(),
    val heatmapCells: List<HeatmapCell> = emptyList(),
    val recentCheckIns: List<RecentCheckInRecord> = emptyList(),
    val weeklyFocusMinutes: Int = 0,
    val focusSessions: List<FocusSessionRecord> = emptyList()
)

/**
 * 本地备份与恢复任务状态切片。
 */
data class BackupUiSlice(
    val isBackupBusy: Boolean = false,
    val backupStatusMessage: String? = null,
    val pendingNoteConflictMerge: PendingNoteConflictMerge? = null
)

/**
 * 签到数据纯 Kotlin 端口（隔离 Room/Repository 实现）。
 */
interface CheckInStorePort {
    fun observeStats(): Flow<CheckInStats>
    fun observeTodayCheckIn(): Flow<DailyCheckIn?>
    fun observeAllCheckIns(): Flow<List<DailyCheckIn>>
    fun observeHeatmap365(): Flow<List<HeatmapCell>>
    fun observeRecentRecords(): Flow<List<RecentCheckInRecord>>
    suspend fun saveCheckIn(mood: CheckInMood, note: String)
}

/**
 * 本地脱敏 JSON 备份纯 Kotlin 端口（隔离 Room 事务与序列化实现）。
 */
interface BackupPort {
    suspend fun exportBackupJson(appVersionName: String): String

    suspend fun inspectMergeNoteConflicts(rawJson: String): Result<List<QuickNoteConflict>> =
        Result.success(emptyList())

    suspend fun importBackupJson(
        rawJson: String,
        mode: BackupRestoreMode,
        noteConflictResolutions: Map<String, QuickNoteConflictResolution> = emptyMap()
    ): Result<BackupRestoreResult>
}

/**
 * 自动静默本地备份纯 Kotlin 端口（隔离 DataStore 与 SAF 实现）。
 */
interface AutoBackupPort {
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setRetentionCount(count: Int)
    suspend fun selectFolder(treeUriString: String): Result<String>
    suspend fun trigger(trigger: AutoBackupTrigger): AutoBackupOutcome
}

/**
 * 签到统计、每日打卡与本地脱敏备份协调器（零 Android 依赖）。
 */
class InsightsBackupCoordinator(
    private val checkInStore: CheckInStorePort,
    private val backupPort: BackupPort,
    weeklyFocusMinutesFlow: Flow<Int>,
    private val scope: CoroutineScope,
    private val onNotice: (String) -> Unit,
    private val onPreferencesRestored: suspend () -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    focusSessionsFlow: Flow<List<FocusSessionRecord>> = flowOf(emptyList()),
    private val autoBackupPort: AutoBackupPort? = null
) {
    private val _backupState = MutableStateFlow(BackupUiSlice())
    val backupState: StateFlow<BackupUiSlice> = _backupState.asStateFlow()

    private val checkInCoreFlow = combine(
        checkInStore.observeStats(),
        checkInStore.observeTodayCheckIn(),
        checkInStore.observeAllCheckIns()
    ) { stats, todayCheckIn, allCheckIns ->
        Triple(stats, todayCheckIn, allCheckIns)
    }

    val insightsFlow: Flow<InsightsUiSlice> = combine(
        checkInCoreFlow,
        checkInStore.observeHeatmap365(),
        checkInStore.observeRecentRecords(),
        weeklyFocusMinutesFlow,
        focusSessionsFlow
    ) { (stats, todayCheckIn, allCheckIns), heatmapCells, recentCheckIns, weeklyFocusMinutes, focusSessions ->
        InsightsUiSlice(
            checkInStats = stats,
            todayCheckIn = todayCheckIn,
            allCheckIns = allCheckIns,
            heatmapCells = heatmapCells,
            recentCheckIns = recentCheckIns,
            weeklyFocusMinutes = weeklyFocusMinutes,
            focusSessions = focusSessions
        )
    }

    fun updateBackupStatusMessage(message: String?) {
        _backupState.update { it.copy(backupStatusMessage = message) }
    }

    fun saveDailyCheckIn(mood: CheckInMood, note: String) {
        scope.launch {
            try {
                val wasCheckedInToday = checkInStore.observeTodayCheckIn().first() != null
                checkInStore.saveCheckIn(mood = mood, note = note)
                val message = if (wasCheckedInToday) {
                    "今日签到已更新（${mood.emoji} ${mood.label}）"
                } else {
                    "今日签到完成（${mood.emoji} ${mood.label}）"
                }
                onNotice(message)
                autoBackupPort?.let { port ->
                    scope.launch(ioDispatcher) {
                        runCatching { port.trigger(AutoBackupTrigger.DAILY_CHECK_IN) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onNotice(
                    e.message?.takeIf { it.isNotBlank() } ?: "保存签到记录失败，请重试"
                )
            }
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        val port = autoBackupPort ?: return
        scope.launch {
            try {
                port.setEnabled(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onNotice(e.message?.takeIf { it.isNotBlank() } ?: "更新自动备份开关失败")
            }
        }
    }

    fun setAutoBackupRetentionCount(count: Int) {
        val port = autoBackupPort ?: return
        scope.launch {
            try {
                port.setRetentionCount(count)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onNotice(e.message?.takeIf { it.isNotBlank() } ?: "更新备份保留份数失败")
            }
        }
    }

    fun selectAutoBackupFolder(treeUriString: String) {
        val port = autoBackupPort ?: return
        scope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    port.selectFolder(treeUriString)
                }
                result.onSuccess { folderName ->
                    onNotice("已设置自动备份目录：$folderName")
                    // 若自动备份已开启，选完目录后静默同步一次以确认目录可写
                    runCatching {
                        withContext(ioDispatcher) {
                            port.trigger(AutoBackupTrigger.APP_STARTUP)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 非侵入式错误已持久化至 lastAutoBackupError，不弹错误弹窗
            }
        }
    }

    fun triggerManualAutoBackup() {
        val port = autoBackupPort ?: return
        scope.launch {
            try {
                when (val outcome = withContext(ioDispatcher) { port.trigger(AutoBackupTrigger.MANUAL_SYNC) }) {
                    is AutoBackupOutcome.Success -> {
                        val msg = "已静默备份至 ${outcome.fileName}"
                        _backupState.update { it.copy(backupStatusMessage = msg) }
                        onNotice(msg)
                    }
                    is AutoBackupOutcome.Skipped -> Unit
                    is AutoBackupOutcome.Failure -> {
                        // 错误状态非侵入地展示在自动备份卡片内，不弹错误对话框
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 静默兜底
            }
        }
    }

    suspend fun exportBackupJson(appVersionName: String): Result<String> {
        if (!tryAcquireBackupLock()) {
            return Result.failure(IllegalStateException(BACKUP_BUSY_MESSAGE))
        }
        return try {
            val rawJson = withContext(ioDispatcher) {
                backupPort.exportBackupJson(appVersionName = appVersionName)
            }
            val msg = "已导出脱敏 JSON 备份（不含网易云 Cookie 与壁纸路径）"
            _backupState.update { it.copy(backupStatusMessage = msg) }
            onNotice(msg)
            Result.success(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = "导出备份失败：${e.message?.takeIf { it.isNotBlank() } ?: "未知错误"}"
            _backupState.update { it.copy(backupStatusMessage = msg) }
            onNotice(msg)
            Result.failure(e)
        } finally {
            _backupState.update { it.copy(isBackupBusy = false) }
        }
    }

    fun importBackupJson(rawJson: String, mode: BackupRestoreMode) {
        if (!tryAcquireBackupLock()) {
            onNotice(BACKUP_BUSY_MESSAGE)
            return
        }
        scope.launch {
            try {
                if (mode == BackupRestoreMode.MERGE_DEDUPLICATE) {
                    val inspectResult = withContext(ioDispatcher) {
                        backupPort.inspectMergeNoteConflicts(rawJson)
                    }
                    val conflicts = inspectResult.getOrElse { error ->
                        val msg = error.message?.takeIf { it.isNotBlank() } ?: "导入备份失败"
                        _backupState.update { it.copy(backupStatusMessage = msg) }
                        onNotice(msg)
                        return@launch
                    }
                    if (conflicts.isNotEmpty()) {
                        _backupState.update {
                            it.copy(
                                pendingNoteConflictMerge = PendingNoteConflictMerge(
                                    rawJson = rawJson,
                                    mode = mode,
                                    conflicts = conflicts
                                )
                            )
                        }
                        return@launch
                    }
                }

                executeImportLocked(
                    rawJson = rawJson,
                    mode = mode,
                    noteConflictResolutions = emptyMap()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "导入备份失败"
                _backupState.update { it.copy(backupStatusMessage = msg) }
                onNotice(msg)
            } finally {
                _backupState.update { it.copy(isBackupBusy = false) }
            }
        }
    }

    fun resolvePendingNoteConflicts(resolutions: List<QuickNoteConflictResolution>) {
        val pending = _backupState.value.pendingNoteConflictMerge ?: return
        if (!tryAcquireBackupLock()) {
            onNotice(BACKUP_BUSY_MESSAGE)
            return
        }
        _backupState.update { it.copy(pendingNoteConflictMerge = null) }
        scope.launch {
            try {
                executeImportLocked(
                    rawJson = pending.rawJson,
                    mode = pending.mode,
                    noteConflictResolutions = resolutions.associateBy { it.conflictKey }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "导入备份失败"
                _backupState.update { it.copy(backupStatusMessage = msg) }
                onNotice(msg)
            } finally {
                _backupState.update { it.copy(isBackupBusy = false) }
            }
        }
    }

    fun dismissPendingNoteConflicts() {
        if (_backupState.value.pendingNoteConflictMerge == null) return
        _backupState.update {
            it.copy(
                pendingNoteConflictMerge = null,
                backupStatusMessage = "已取消合并恢复"
            )
        }
    }

    private suspend fun executeImportLocked(
        rawJson: String,
        mode: BackupRestoreMode,
        noteConflictResolutions: Map<String, QuickNoteConflictResolution>
    ) {
        val result = withContext(ioDispatcher) {
            backupPort.importBackupJson(
                rawJson = rawJson,
                mode = mode,
                noteConflictResolutions = noteConflictResolutions
            )
        }
        result.onSuccess { restoreResult ->
            onPreferencesRestored()
            val msg = restoreResult.summaryMessage.ifBlank {
                "已通过${mode.label}恢复 ${restoreResult.totalImportedCount} 条数据"
            }
            _backupState.update { it.copy(backupStatusMessage = msg) }
            onNotice(msg)
        }.onFailure { error ->
            val msg = error.message?.takeIf { it.isNotBlank() } ?: "导入备份失败"
            _backupState.update { it.copy(backupStatusMessage = msg) }
            onNotice(msg)
        }
    }

    fun createActions(
        onExportBackupJson: () -> Unit,
        onImportBackupJson: (BackupRestoreMode) -> Unit,
        onCopyDiagnostics: () -> Unit,
        onOpenGitHubBugIssue: () -> Unit,
        onPickAutoBackupFolder: () -> Unit = {}
    ): InsightsBackupActions = InsightsBackupActions(
        onSaveCheckIn = ::saveDailyCheckIn,
        onExportBackupJson = onExportBackupJson,
        onImportBackupJson = onImportBackupJson,
        onCopyDiagnostics = onCopyDiagnostics,
        onOpenGitHubBugIssue = onOpenGitHubBugIssue,
        onSetAutoBackupEnabled = ::setAutoBackupEnabled,
        onSetAutoBackupRetentionCount = ::setAutoBackupRetentionCount,
        onPickAutoBackupFolder = onPickAutoBackupFolder,
        onTriggerManualAutoBackup = ::triggerManualAutoBackup,
        onResolveNoteConflicts = ::resolvePendingNoteConflicts,
        onDismissNoteConflicts = ::dismissPendingNoteConflicts
    )

    private fun tryAcquireBackupLock(): Boolean {
        while (true) {
            val current = _backupState.value
            if (current.isBackupBusy) return false
            if (_backupState.compareAndSet(current, current.copy(isBackupBusy = true))) {
                return true
            }
        }
    }

    companion object {
        internal const val BACKUP_BUSY_MESSAGE = "备份任务正在进行中，请稍候"
    }
}
