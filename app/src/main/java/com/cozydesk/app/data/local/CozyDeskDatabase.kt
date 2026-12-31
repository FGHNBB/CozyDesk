package com.cozydesk.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.cozydesk.app.data.local.dao.CountdownEventDao
import com.cozydesk.app.data.local.dao.DailyCheckInDao
import com.cozydesk.app.data.local.dao.FocusSessionDao
import com.cozydesk.app.data.local.dao.LocalTrackDao
import com.cozydesk.app.data.local.dao.QuickNoteDao
import com.cozydesk.app.data.local.dao.TaskDao
import com.cozydesk.app.data.local.entity.CountdownEventEntity
import com.cozydesk.app.data.local.entity.DailyCheckInEntity
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import com.cozydesk.app.data.local.entity.LocalTrackEntity
import com.cozydesk.app.data.local.entity.QuickNoteEntity
import com.cozydesk.app.data.local.entity.TaskEntity

/**
 * CozyDesk 本地离线数据库（Room + KSP）。
 * 包含学习任务表 (`tasks`)、专注历史记录表 (`focus_sessions`)、本地曲库表 (`local_tracks`)、
 * 每日签到表 (`daily_check_ins`)、灵感便签表 (`quick_notes`) 与倒数日表 (`countdown_events`)。
 */
@Database(
    entities = [
        TaskEntity::class,
        FocusSessionEntity::class,
        LocalTrackEntity::class,
        DailyCheckInEntity::class,
        QuickNoteEntity::class,
        CountdownEventEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class CozyDeskDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun localTrackDao(): LocalTrackDao
    abstract fun dailyCheckInDao(): DailyCheckInDao
    abstract fun quickNoteDao(): QuickNoteDao
    abstract fun countdownEventDao(): CountdownEventDao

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

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_check_ins` (
                        `dateEpochDay` INTEGER NOT NULL,
                        `mood` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`dateEpochDay`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `repeatRule` TEXT NOT NULL DEFAULT 'NONE'"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `repeatDaysMask` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `lastResetEpochDay` INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `tasks` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quick_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `content` TEXT NOT NULL,
                        `convertedToTask` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `countdown_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetEpochDay` INTEGER NOT NULL,
                        `tag` TEXT,
                        `isFocus` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): CozyDeskDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CozyDeskDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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
                INSERT INTO tasks (title, subjectTag, estimatedPomodoros, completedPomodoros, isCompleted, createdAt, completedAt, repeatRule, repeatDaysMask, lastResetEpochDay, isPinned, sortOrder)
                VALUES
                    ('整理算法笔记：动态规划状态转移', '专业课', 3, 0, 0, $now, NULL, 'NONE', 0, NULL, 0, 0),
                    ('精读英语阅读真题 Passage 2 并复盘生词', '英语', 2, 0, 0, ${now - 1000L}, NULL, 'NONE', 0, NULL, 0, 1)
                """.trimIndent()
            )
        }
    }
}
