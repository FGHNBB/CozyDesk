package com.cozydesk.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.cozydesk.app.domain.model.AuthorizedMusicFolder
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 自动静默备份触发时机（PRD Decision #12）。
 */
enum class AutoBackupTrigger(val label: String) {
    APP_STARTUP("应用启动"),
    DAILY_CHECK_IN("每日签到"),
    POMODORO_FOCUS_COMPLETE("专注完成"),
    MANUAL_SYNC("立即备份")
}

/**
 * 自动静默备份执行结果（绝不抛弹窗打扰，失败状态写入偏好卡片非侵入提示）。
 */
sealed interface AutoBackupOutcome {
    data class Success(
        val fileName: String,
        val deletedFileNames: List<String>,
        val timestampMillis: Long
    ) : AutoBackupOutcome

    data class Skipped(val reason: String) : AutoBackupOutcome

    data class Failure(
        val errorMessage: String,
        val permissionLost: Boolean = false
    ) : AutoBackupOutcome
}

/**
 * 标记 SAF 自动备份目录丢失或权限被回收的受控异常。
 */
class AutoBackupFolderUnavailableException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * 自动静默备份偏好读写纯 Kotlin 端口（便于纯 JVM 单测）。
 */
interface AutoBackupPreferencesPort {
    suspend fun currentPreferences(): UserPreferences
    suspend fun setAutoBackupFolder(uri: String?, name: String?)
    suspend fun recordAutoBackupSuccess(timestampMillis: Long)
    suspend fun recordAutoBackupFailure(errorMessage: String)
}

/**
 * 自动静默备份底层存储纯 Kotlin 端口（隔离 Android SAF `DocumentFile` 实现）。
 */
interface AutoBackupStoragePort {
    suspend fun authorizeFolder(treeUriString: String): Result<String>
    suspend fun writeDailyBackupAndCleanup(
        folderUri: String,
        fileName: String,
        jsonContent: String,
        retentionCount: Int
    ): Result<List<String>>
}

/**
 * 自动静默本地备份协调管理器（纯 Kotlin 核心 + Android SAF 适配器）：
 * - 复用 [BackupRepository.exportBackupJson] 完全一致的脱敏 JSON 格式；
 * - 按 `cozydesk-auto-backup-YYYY-MM-DD.json` 命名，同日覆盖不堆叠；
 * - 滚动清理仅删除超限的旧自动备份文件，绝不触碰手动备份或其他无关文件；
 * - 目录失效或权限被撤销时绝不弹错误弹窗，仅写入非侵入式 `lastAutoBackupError`。
 */
class AutoBackupManager internal constructor(
    private val preferencesPort: AutoBackupPreferencesPort,
    private val storagePort: AutoBackupStoragePort,
    private val exportBackupJson: suspend (appVersionName: String, nowMs: Long) -> String,
    private val calendarClock: LocalCalendarClock,
    private val appVersionNameProvider: () -> String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    constructor(
        context: Context,
        backupRepository: BackupRepository,
        preferencesRepository: UserPreferencesRepository,
        calendarClock: LocalCalendarClock,
        appVersionNameProvider: () -> String
    ) : this(
        preferencesPort = object : AutoBackupPreferencesPort {
            override suspend fun currentPreferences(): UserPreferences =
                preferencesRepository.preferencesFlow.first()

            override suspend fun setAutoBackupFolder(uri: String?, name: String?) =
                preferencesRepository.setAutoBackupFolder(uri = uri, name = name)

            override suspend fun recordAutoBackupSuccess(timestampMillis: Long) =
                preferencesRepository.recordAutoBackupSuccess(timestampMillis)

            override suspend fun recordAutoBackupFailure(errorMessage: String) =
                preferencesRepository.recordAutoBackupFailure(errorMessage)
        },
        storagePort = SafAutoBackupStorage(context.applicationContext),
        exportBackupJson = { versionName, nowMs ->
            backupRepository.exportBackupJson(appVersionName = versionName, nowMs = nowMs)
        },
        calendarClock = calendarClock,
        appVersionNameProvider = appVersionNameProvider
    )

    private val writeMutex = Mutex()
    private val startupTriggered = AtomicBoolean(false)

    /**
     * 应用启动时仅触发一次自动备份（避免 Activity 重建重复写入）。
     */
    suspend fun triggerStartupBackupOnce(): AutoBackupOutcome {
        if (!startupTriggered.compareAndSet(false, true)) {
            return AutoBackupOutcome.Skipped("本次启动已执行自动备份")
        }
        return triggerAutoBackup(AutoBackupTrigger.APP_STARTUP)
    }

    /**
     * 授权并保存自动备份目标目录，同时清除旧错误状态。
     */
    suspend fun selectBackupFolder(treeUriString: String): Result<String> {
        return withContext(ioDispatcher) {
            storagePort.authorizeFolder(treeUriString).onSuccess { displayName ->
                preferencesPort.setAutoBackupFolder(uri = treeUriString, name = displayName)
            }.onFailure { error ->
                val msg = error.message?.takeIf { it.isNotBlank() }
                    ?: "无法访问所选自动备份目录，请重新选择文件夹"
                preferencesPort.recordAutoBackupFailure(msg)
            }
        }
    }

    /**
     * 执行一次静默自动备份（互斥序列化执行，异常绝不外泄为弹窗崩溃）。
     */
    suspend fun triggerAutoBackup(trigger: AutoBackupTrigger): AutoBackupOutcome =
        writeMutex.withLock {
            val prefs = try {
                preferencesPort.currentPreferences()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@withLock AutoBackupOutcome.Failure(
                    errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "读取自动备份配置失败"
                )
            }

            if (!prefs.autoBackupEnabled && trigger != AutoBackupTrigger.MANUAL_SYNC) {
                return@withLock AutoBackupOutcome.Skipped("自动备份未开启")
            }

            val folderUri = prefs.autoBackupFolderUri?.takeIf { it.isNotBlank() }
            if (folderUri == null) {
                val msg = "尚未选择自动备份文件夹，请选择目标目录"
                preferencesPort.recordAutoBackupFailure(msg)
                return@withLock AutoBackupOutcome.Failure(errorMessage = msg, permissionLost = true)
            }

            val nowMs = calendarClock.nowMillis()
            val today = calendarClock.currentDate()
            val fileName = AutoBackupPolicy.buildDailyFileName(today)
            val retentionCount = AutoBackupPolicy.sanitizeRetentionCount(prefs.autoBackupRetentionCount)

            try {
                val rawJson = withContext(ioDispatcher) {
                    exportBackupJson(appVersionNameProvider(), nowMs)
                }
                val writeResult = withContext(ioDispatcher) {
                    storagePort.writeDailyBackupAndCleanup(
                        folderUri = folderUri,
                        fileName = fileName,
                        jsonContent = rawJson,
                        retentionCount = retentionCount
                    )
                }
                writeResult.fold(
                    onSuccess = { deleted ->
                        preferencesPort.recordAutoBackupSuccess(nowMs)
                        AutoBackupOutcome.Success(
                            fileName = fileName,
                            deletedFileNames = deleted,
                            timestampMillis = nowMs
                        )
                    },
                    onFailure = { error ->
                        val permissionLost = error is AutoBackupFolderUnavailableException ||
                            error is SecurityException
                        val msg = error.message?.takeIf { it.isNotBlank() }
                            ?: if (permissionLost) {
                                "备份文件夹权限已失效或目录被删除，请重新选择文件夹"
                            } else {
                                "自动备份写入失败，请检查存储空间或重新选择文件夹"
                            }
                        preferencesPort.recordAutoBackupFailure(msg)
                        AutoBackupOutcome.Failure(
                            errorMessage = msg,
                            permissionLost = permissionLost
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val permissionLost = e is AutoBackupFolderUnavailableException || e is SecurityException
                val msg = e.message?.takeIf { it.isNotBlank() }
                    ?: "自动备份失败，请稍后重试或重新选择文件夹"
                preferencesPort.recordAutoBackupFailure(msg)
                AutoBackupOutcome.Failure(errorMessage = msg, permissionLost = permissionLost)
            }
        }
}

/**
 * 基于 Android SAF (`DocumentFile`) 的自动备份存储实现。
 */
internal class SafAutoBackupStorage(
    private val appContext: Context
) : AutoBackupStoragePort {

    override suspend fun authorizeFolder(treeUriString: String): Result<String> {
        return try {
            val treeUri = Uri.parse(treeUriString)
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val rootDir = DocumentFile.fromTreeUri(appContext, treeUri)
            if (rootDir == null || !rootDir.exists() || !rootDir.isDirectory || !rootDir.canWrite()) {
                return Result.failure(
                    AutoBackupFolderUnavailableException(
                        "所选文件夹不可写或权限被拒绝，请重新选择可写目录"
                    )
                )
            }
            val displayName = rootDir.name?.takeIf { it.isNotBlank() }
                ?: AuthorizedMusicFolder.fallbackDisplayName(treeUriString)
            Result.success(displayName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Result.failure(
                AutoBackupFolderUnavailableException("文件夹授权已失效，请重新选择文件夹", e)
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun writeDailyBackupAndCleanup(
        folderUri: String,
        fileName: String,
        jsonContent: String,
        retentionCount: Int
    ): Result<List<String>> {
        return try {
            val treeUri = Uri.parse(folderUri)
            val rootDir = DocumentFile.fromTreeUri(appContext, treeUri)
            if (rootDir == null || !rootDir.exists() || !rootDir.isDirectory || !rootDir.canWrite()) {
                return Result.failure(
                    AutoBackupFolderUnavailableException(
                        "备份文件夹已删除或授权已失效，请重新选择文件夹"
                    )
                )
            }

            val existingFiles = rootDir.listFiles().filter { it.isFile }
            val existingTarget = existingFiles.firstOrNull { it.name == fileName }
            val targetDoc = existingTarget
                ?: rootDir.createFile("application/json", fileName)
                ?: return Result.failure(
                    AutoBackupFolderUnavailableException(
                        "无法在备份目录创建文件，请重新选择文件夹"
                    )
                )

            val bytes = jsonContent.toByteArray(Charsets.UTF_8)
            writeBytesTruncating(targetDoc.uri, bytes)

            val allAfterWrite = rootDir.listFiles().filter { it.isFile }
            val allNames = allAfterWrite.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
            val toDelete = AutoBackupPolicy.selectFilesToDelete(
                existingFileNames = allNames,
                retentionCount = retentionCount,
                protectedFileName = fileName
            )

            val deletedNames = mutableListOf<String>()
            if (toDelete.isNotEmpty()) {
                val byName = allAfterWrite.associateBy { it.name }
                for (oldName in toDelete) {
                    val doc = byName[oldName] ?: continue
                    if (runCatching { doc.delete() }.getOrDefault(false)) {
                        deletedNames.add(oldName)
                    }
                }
            }

            Result.success(deletedNames)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Result.failure(
                AutoBackupFolderUnavailableException(
                    "备份文件夹权限已失效，请重新选择文件夹",
                    e
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun writeBytesTruncating(uri: Uri, bytes: ByteArray) {
        val stream = runCatching {
            appContext.contentResolver.openOutputStream(uri, "wt")
        }.getOrNull() ?: appContext.contentResolver.openOutputStream(uri, "w")
            ?: throw IOException("无法打开自动备份文件输出流")
        stream.use { out ->
            out.write(bytes)
            out.flush()
        }
    }
}
