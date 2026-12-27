package com.cozydesk.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.cozydesk.app.data.local.dao.FocusSessionDao
import com.cozydesk.app.data.local.dao.LocalTrackDao
import com.cozydesk.app.data.local.dao.TaskDao
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.data.local.entity.LocalTrackEntity
import com.cozydesk.app.data.local.entity.TaskEntity

/**
 * CozyDesk 本地离线数据库（Room + KSP）。
 * 包含学习任务表 (`tasks`)、专注历史记录表 (`focus_sessions`) 与本地曲库表 (`local_tracks`)。
 */
@Database(
    entities = [
        TaskEntity::class,
        FocusSessionEntity::class,
        LocalTrackEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CozyDeskDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun localTrackDao(): LocalTrackDao

    companion object {
        private const val DATABASE_NAME = "cozydesk.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_tracks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `folderUri` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `artworkPath` TEXT,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_tracks_uri` ON `local_tracks` (`uri`)"
                )
            }
        }

        fun create(context: Context): CozyDeskDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CozyDeskDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(FirstInstallSeedCallback())
                .build()
        }
    }

    /**
     * 仅在数据库首次创建时写入两条轻量示例任务，方便用户初次进入即体验任务与番茄钟联动；
     * 用户编辑或删除后完全持久化生效。
     */
    private class FirstInstallSeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT INTO tasks (title, subjectTag, estimatedPomodoros, completedPomodoros, isCompleted, createdAt, completedAt)
                VALUES
                    ('整理算法笔记：动态规划状态转移', '专业课', 3, 0, 0, $now, NULL),
                    ('精读英语阅读真题 Passage 2 并复盘生词', '英语', 2, 0, 0, ${now - 1000L}, NULL)
                """.trimIndent()
            )
        }
    }
}
