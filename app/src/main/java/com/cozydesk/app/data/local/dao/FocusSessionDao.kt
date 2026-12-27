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
}
