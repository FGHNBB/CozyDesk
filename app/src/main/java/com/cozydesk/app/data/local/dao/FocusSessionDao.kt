package com.cozydesk.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cozydesk.app.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: FocusSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<FocusSessionEntity>): List<Long>

    @Query("SELECT * FROM focus_sessions ORDER BY completedAt DESC")
    fun observeAllSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY completedAt DESC")
    suspend fun getAllSessions(): List<FocusSessionEntity>

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteAll()

    @Query(
        """
        SELECT COUNT(*) FROM focus_sessions
        WHERE mode = 'FOCUS' AND completedAt >= :startOfDayMillis
        """
    )
    fun observeTodayCompletedPomodoroCount(startOfDayMillis: Long): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(durationSeconds), 0) FROM focus_sessions
        WHERE completedAt >= :startOfDayMillis
        """
    )
    fun observeTodayFocusTotalSeconds(startOfDayMillis: Long): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(durationSeconds), 0) FROM focus_sessions
        WHERE completedAt >= :sinceMillis
        """
    )
    fun observeFocusTotalSecondsSince(sinceMillis: Long): Flow<Int>
}
