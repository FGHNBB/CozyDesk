package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cozydesk.app.domain.model.QuickNote

@Entity(tableName = "quick_notes")
data class QuickNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val content: String,
    val convertedToTask: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

fun QuickNoteEntity.toDomain(): QuickNote = QuickNote(
    id = id,
    content = content,
    convertedToTask = convertedToTask,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun QuickNote.toEntity(): QuickNoteEntity = QuickNoteEntity(
    id = id,
    content = content.trim(),
    convertedToTask = convertedToTask,
    createdAt = createdAt,
    updatedAt = updatedAt
)
