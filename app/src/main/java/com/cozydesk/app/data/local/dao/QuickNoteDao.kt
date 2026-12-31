package com.cozydesk.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.cozydesk.app.data.local.entity.QuickNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuickNoteDao {

    @Query("SELECT * FROM quick_notes ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<QuickNoteEntity>>

    @Query("SELECT * FROM quick_notes ORDER BY createdAt DESC, id DESC")
    suspend fun getAllOnce(): List<QuickNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuickNoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QuickNoteEntity>)

    @Update
    suspend fun updateAll(entities: List<QuickNoteEntity>)

    @Query("UPDATE quick_notes SET convertedToTask = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markConvertedToTask(id: Long, updatedAt: Long)

    @Query("DELETE FROM quick_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM quick_notes")
    suspend fun deleteAll()
}
