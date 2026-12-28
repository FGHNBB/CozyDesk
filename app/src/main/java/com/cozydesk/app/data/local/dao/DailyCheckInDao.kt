package com.cozydesk.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cozydesk.app.data.local.entity.DailyCheckInEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyCheckInDao {

    @Query("SELECT * FROM daily_check_ins ORDER BY dateEpochDay DESC")
    fun observeAllDesc(): Flow<List<DailyCheckInEntity>>

    @Query("SELECT * FROM daily_check_ins ORDER BY dateEpochDay DESC")
    suspend fun getAllDesc(): List<DailyCheckInEntity>

    @Query("SELECT * FROM daily_check_ins WHERE dateEpochDay = :dateEpochDay LIMIT 1")
    fun observeByDate(dateEpochDay: Long): Flow<DailyCheckInEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyCheckInEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DailyCheckInEntity>)

    @Query("DELETE FROM daily_check_ins")
    suspend fun deleteAll()
}
