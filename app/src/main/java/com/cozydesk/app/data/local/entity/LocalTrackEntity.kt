package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cozydesk.app.domain.model.AudioTrack

/**
 * 本地扫描或单曲导入的音频曲目表（Room `local_tracks`）。
 */
@Entity(
    tableName = "local_tracks",
    indices = [Index(value = ["uri"], unique = true)]
)
data class LocalTrackEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val folderUri: String,
    val folderName: String,
    val artworkPath: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

fun LocalTrackEntity.toDomain(): AudioTrack = AudioTrack(
    id = id,
    uri = uri,
    title = title,
    artist = artist,
    durationMs = durationMs,
    folderUri = folderUri,
    folderName = folderName,
    artworkPath = artworkPath,
    addedAt = addedAt
)

fun AudioTrack.toEntity(): LocalTrackEntity = LocalTrackEntity(
    id = id,
    uri = uri,
    title = title,
    artist = artist,
    durationMs = durationMs.coerceAtLeast(0L),
    folderUri = folderUri,
    folderName = folderName,
    artworkPath = artworkPath,
    addedAt = addedAt
)
