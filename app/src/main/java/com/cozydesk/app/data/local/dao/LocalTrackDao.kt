package com.cozydesk.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cozydesk.app.data.local.entity.LocalTrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalTrackDao {

    @Query("SELECT * FROM local_tracks ORDER BY addedAt DESC, title ASC")
    fun observeAllTracks(): Flow<List<LocalTrackEntity>>

    @Query("SELECT * FROM local_tracks WHERE folderUri = :folderUri ORDER BY title ASC")
    suspend fun getTracksByFolder(folderUri: String): List<LocalTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<LocalTrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: LocalTrackEntity)

    @Query("DELETE FROM local_tracks WHERE folderUri = :folderUri")
    suspend fun deleteByFolderUri(folderUri: String): Int

    @Query("DELETE FROM local_tracks WHERE uri = :uri")
    suspend fun deleteByUri(uri: String): Int

    @Query("DELETE FROM local_tracks WHERE folderUri = :folderUri AND uri NOT IN (:validUris)")
    suspend fun deleteStaleTracksInFolder(folderUri: String, validUris: List<String>)

    @Query("SELECT artworkPath FROM local_tracks WHERE artworkPath IS NOT NULL")
    suspend fun getAllArtworkPaths(): List<String>
}
