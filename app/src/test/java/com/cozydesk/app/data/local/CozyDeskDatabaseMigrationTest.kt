package com.cozydesk.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.cozydesk.app.data.local.entity.LocalTrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy

class CozyDeskDatabaseMigrationTest {

    @Test
    fun migration1To2_createsLocalTracksTableAndUniqueUriIndexMatchingEntitySchema() {
        val migration = CozyDeskDatabase.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)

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
}
