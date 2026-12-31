package com.cozydesk.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.cozydesk.app.data.local.entity.CountdownEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CountdownEventDao {

    @Query("SELECT * FROM countdown_events ORDER BY targetEpochDay ASC, createdAt ASC, id ASC")
    fun observeAll(): Flow<List<CountdownEventEntity>>

    @Query("SELECT * FROM countdown_events ORDER BY targetEpochDay ASC, createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<CountdownEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CountdownEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<CountdownEventEntity>)

    @Update
    suspend fun update(entity: CountdownEventEntity)

    @Query("UPDATE countdown_events SET isFocus = 0, updatedAt = :updatedAt WHERE isFocus = 1")
    suspend fun clearAllFocus(updatedAt: Long)

    @Query("UPDATE countdown_events SET isFocus = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFocusById(id: Long, updatedAt: Long)

    @Transaction
    suspend fun setSingleFocus(id: Long, updatedAt: Long) {
        clearAllFocus(updatedAt)
        setFocusById(id, updatedAt)
    }

    @Transaction
    suspend fun upsertWithSingleFocus(entity: CountdownEventEntity): Long {
        if (entity.isFocus) {
            clearAllFocus(entity.updatedAt)
        }
        return if (entity.id == 0L) {
            insert(entity)
        } else {
            update(entity)
            entity.id
        }
    }

    @Query("DELETE FROM countdown_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM countdown_events")
    suspend fun deleteAll()
}
