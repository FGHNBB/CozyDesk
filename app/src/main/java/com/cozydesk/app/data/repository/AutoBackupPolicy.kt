package com.cozydesk.app.data.repository

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * 自动静默本地备份的纯 Kotlin 命名与滚动清理策略（零 Android 依赖）。
 *
 * 约定：
 * - 每日备份文件名固定为 `cozydesk-auto-backup-YYYY-MM-DD.json`；
 * - 同一自然日多次触发只覆盖当日文件，不产生重复堆叠；
 * - 滚动清理严格只删除匹配 `^cozydesk-auto-backup-\d{4}-\d{2}-\d{2}\.json$` 且日期合法的旧文件，
 *   绝不触碰手动导出文件（如 `cozydesk-backup-*.json`）或目录中其他任意文件。
 */
object AutoBackupPolicy {

    const val DEFAULT_RETENTION_COUNT: Int = 7
    val ALLOWED_RETENTION_COUNTS: List<Int> = listOf(3, 7, 14)

    val AUTO_BACKUP_FILE_REGEX: Regex =
        Regex("""^cozydesk-auto-backup-(\d{4}-\d{2}-\d{2})\.json$""")

    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun sanitizeRetentionCount(count: Int): Int =
        if (count in ALLOWED_RETENTION_COUNTS) count else DEFAULT_RETENTION_COUNT

    fun buildDailyFileName(date: LocalDate): String =
        "cozydesk-auto-backup-${date.format(DATE_FORMATTER)}.json"

    fun isAutoBackupFileName(fileName: String): Boolean =
        parseAutoBackupDate(fileName) != null

    fun parseAutoBackupDate(fileName: String): LocalDate? {
        val match = AUTO_BACKUP_FILE_REGEX.matchEntire(fileName.trim()) ?: return null
        return try {
            LocalDate.parse(match.groupValues[1], DATE_FORMATTER)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    /**
     * 计算超出保留份数上限的待清理旧自动备份文件名列表（按日期从旧到新排序）。
     *
     * @param existingFileNames 目录中当前全部文件名（可混合手动备份与其他无关文件）。
     * @param retentionCount 允许保留的最近自动备份份数（自动清洗为 3/7/14）。
     * @param protectedFileName 本次刚写入的文件名，保证绝不会被误删。
     */
    fun selectFilesToDelete(
        existingFileNames: Collection<String>,
        retentionCount: Int,
        protectedFileName: String? = null
    ): List<String> {
        val safeRetention = sanitizeRetentionCount(retentionCount)
        val matched = existingFileNames
            .asSequence()
            .distinct()
            .mapNotNull { name ->
                val date = parseAutoBackupDate(name) ?: return@mapNotNull null
                name to date
            }
            .sortedWith(compareByDescending<Pair<String, LocalDate>> { it.second }.thenBy { it.first })
            .toList()

        if (matched.size <= safeRetention) {
            return emptyList()
        }

        val kept = linkedSetOf<String>()
        if (protectedFileName != null && matched.any { it.first == protectedFileName }) {
            kept.add(protectedFileName)
        }
        for ((name, _) in matched) {
            if (kept.size >= safeRetention) break
            kept.add(name)
        }

        return matched
            .asReversed()
            .map { it.first }
            .filter { it !in kept }
    }
}
