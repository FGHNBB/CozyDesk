package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.dao.QuickNoteDao
import com.cozydesk.app.data.local.entity.QuickNoteEntity
import com.cozydesk.app.data.local.entity.toDomain
import com.cozydesk.app.domain.model.QuickNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 专注空间「杂念速记」便签仓库（Room `quick_notes` 表）。
 */
class QuickNoteRepository(
    private val quickNoteDao: QuickNoteDao,
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() }
) {
    fun observeAllNotes(): Flow<List<QuickNote>> =
        quickNoteDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun getAllNotesOnce(): List<QuickNote> =
        quickNoteDao.getAllOnce().map { it.toDomain() }

    suspend fun addNote(content: String): Long {
        val clean = content.trim()
        if (clean.isEmpty()) return -1L
        val now = clockMillisProvider()
        return quickNoteDao.insert(
            QuickNoteEntity(
                id = 0L,
                content = clean,
                convertedToTask = false,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun markConvertedToTask(noteId: Long) {
        if (noteId <= 0L) return
        quickNoteDao.markConvertedToTask(id = noteId, updatedAt = clockMillisProvider())
    }

    suspend fun deleteNote(noteId: Long) {
        if (noteId <= 0L) return
        quickNoteDao.deleteById(noteId)
    }
}
