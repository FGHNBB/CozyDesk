package com.cozydesk.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.cozydesk.app.data.local.entity.CountdownEventEntity
import com.cozydesk.app.data.local.entity.DailyCheckInEntity
import com.cozydesk.app.data.local.entity.LocalTrackEntity
import com.cozydesk.app.data.local.entity.QuickNoteEntity
import com.cozydesk.app.data.local.entity.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy

class CozyDeskDatabaseMigrationTest {

    private fun captureMigrationSql(migration: androidx.room.migration.Migration): List<String> {
        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0].toString())
            }
            null
        } as SupportSQLiteDatabase
        migration.migrate(fakeDb)
        return executedSql
    }

    @Test
    fun migration1To2_createsLocalTracksTableAndUniqueUriIndexMatchingEntitySchema() {
        val migration = CozyDeskDatabase.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)

        val executedSql = captureMigrationSql(migration)

        assertEquals(2, executedSql.size)
        val createTableSql = executedSql[0]
        val createIndexSql = executedSql[1]

        // 核对表名与 CREATE TABLE 语句
        assertTrue(createTableSql.contains("CREATE TABLE IF NOT EXISTS `local_tracks`"))

        // 核对 LocalTrackEntity 的全部声明字段 1:1 存在于迁移 DDL 中（防止字段漂移）
        val entityFieldNames = LocalTrackEntity::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()

        val expectedColumnDefs = mapOf(
            "id" to "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL",
            "uri" to "`uri` TEXT NOT NULL",
            "title" to "`title` TEXT NOT NULL",
            "artist" to "`artist` TEXT NOT NULL",
            "durationMs" to "`durationMs` INTEGER NOT NULL",
            "folderUri" to "`folderUri` TEXT NOT NULL",
            "folderName" to "`folderName` TEXT NOT NULL",
            "artworkPath" to "`artworkPath` TEXT",
            "addedAt" to "`addedAt` INTEGER NOT NULL"
        )
        assertEquals(expectedColumnDefs.keys, entityFieldNames)

        expectedColumnDefs.values.forEach { columnDef ->
            assertTrue("Missing column DDL: $columnDef", createTableSql.contains(columnDef))
        }

        // 核对唯一索引与 Room LocalTrackEntity uri 唯一索引一致
        assertTrue(
            createIndexSql.contains(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_tracks_uri` ON `local_tracks` (`uri`)"
            )
        )
    }

    @Test
    fun migration2To3_createsDailyCheckInsTableMatchingEntitySchemaWithoutTouchingExistingTables() {
        val migration = CozyDeskDatabase.MIGRATION_2_3
        assertEquals(2, migration.startVersion)
        assertEquals(3, migration.endVersion)

        val executedSql = captureMigrationSql(migration)

        assertEquals(1, executedSql.size)
        val createTableSql = executedSql[0]

        // 核对表名、主键与 CREATE TABLE 语句
        assertTrue(createTableSql.contains("CREATE TABLE IF NOT EXISTS `daily_check_ins`"))
        assertTrue(createTableSql.contains("PRIMARY KEY(`dateEpochDay`)"))

        // 反射核对 DailyCheckInEntity 全部声明字段与迁移 DDL 1:1 一致
        val entityFieldNames = DailyCheckInEntity::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()

        val expectedColumnDefs = mapOf(
            "dateEpochDay" to "`dateEpochDay` INTEGER NOT NULL",
            "mood" to "`mood` TEXT NOT NULL",
            "note" to "`note` TEXT NOT NULL",
            "updatedAt" to "`updatedAt` INTEGER NOT NULL"
        )
        assertEquals(expectedColumnDefs.keys, entityFieldNames)

        expectedColumnDefs.values.forEach { columnDef ->
            assertTrue("Missing column DDL: $columnDef", createTableSql.contains(columnDef))
        }

        // 核对不触碰任何既有业务表，不含破坏性语句
        val upperSql = createTableSql.uppercase()
        assertFalse(upperSql.contains("DROP "))
        assertFalse(upperSql.contains("DELETE "))
        assertFalse(upperSql.contains("ALTER "))
        assertFalse(createTableSql.contains("`tasks`"))
        assertFalse(createTableSql.contains("`focus_sessions`"))
        assertFalse(createTableSql.contains("`local_tracks`"))
    }

    @Test
    fun migration3To4_updatesTasksAndCreatesQuickNotesAndCountdownEventsMatchingEntitySchemas() {
        val migration = CozyDeskDatabase.MIGRATION_3_4
        assertEquals(3, migration.startVersion)
        assertEquals(4, migration.endVersion)

        val executedSql = captureMigrationSql(migration)
        assertEquals(7, executedSql.size)

        val expectedAlterStatements = listOf(
            "ALTER TABLE `tasks` ADD COLUMN `repeatRule` TEXT NOT NULL DEFAULT 'NONE'",
            "ALTER TABLE `tasks` ADD COLUMN `repeatDaysMask` INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE `tasks` ADD COLUMN `lastResetEpochDay` INTEGER",
            "ALTER TABLE `tasks` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE `tasks` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0"
        )
        assertEquals(expectedAlterStatements, executedSql.take(5))

        // 反射核对 TaskEntity 全部声明字段均存在于既有 8 列 + 新增 5 列中（避免字段漂移）
        val taskEntityFieldNames = TaskEntity::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()

        val expectedTaskColumns = setOf(
            "id",
            "title",
            "subjectTag",
            "estimatedPomodoros",
            "completedPomodoros",
            "isCompleted",
            "createdAt",
            "completedAt",
            "repeatRule",
            "repeatDaysMask",
            "lastResetEpochDay",
            "isPinned",
            "sortOrder"
        )
        assertEquals(expectedTaskColumns, taskEntityFieldNames)

        val quickNotesSql = executedSql[5]
        val countdownSql = executedSql[6]

        assertTrue(quickNotesSql.contains("CREATE TABLE IF NOT EXISTS `quick_notes`"))
        val quickNoteFields = QuickNoteEntity::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()
        val expectedQuickNoteCols = mapOf(
            "id" to "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL",
            "content" to "`content` TEXT NOT NULL",
            "convertedToTask" to "`convertedToTask` INTEGER NOT NULL",
            "createdAt" to "`createdAt` INTEGER NOT NULL",
            "updatedAt" to "`updatedAt` INTEGER NOT NULL"
        )
        assertEquals(expectedQuickNoteCols.keys, quickNoteFields)
        expectedQuickNoteCols.values.forEach { col ->
            assertTrue("Missing quick_notes column DDL: $col", quickNotesSql.contains(col))
        }

        assertTrue(countdownSql.contains("CREATE TABLE IF NOT EXISTS `countdown_events`"))
        val countdownFields = CountdownEventEntity::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()
        val expectedCountdownCols = mapOf(
            "id" to "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL",
            "title" to "`title` TEXT NOT NULL",
            "targetEpochDay" to "`targetEpochDay` INTEGER NOT NULL",
            "tag" to "`tag` TEXT",
            "isFocus" to "`isFocus` INTEGER NOT NULL",
            "createdAt" to "`createdAt` INTEGER NOT NULL",
            "updatedAt" to "`updatedAt` INTEGER NOT NULL"
        )
        assertEquals(expectedCountdownCols.keys, countdownFields)
        expectedCountdownCols.values.forEach { col ->
            assertTrue("Missing countdown_events column DDL: $col", countdownSql.contains(col))
        }

        // 核对全部迁移语句不含破坏性语句，新建表语句不触碰既有业务表
        for (sql in executedSql) {
            val upper = sql.uppercase()
            assertFalse(upper.contains("DROP "))
            assertFalse(upper.contains("DELETE "))
        }
        for (sql in listOf(quickNotesSql, countdownSql)) {
            assertFalse(sql.uppercase().contains("ALTER "))
            assertFalse(sql.contains("`tasks`"))
            assertFalse(sql.contains("`focus_sessions`"))
            assertFalse(sql.contains("`local_tracks`"))
            assertFalse(sql.contains("`daily_check_ins`"))
        }
    }
}
