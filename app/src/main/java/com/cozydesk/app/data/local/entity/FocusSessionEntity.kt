package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val taskId: Long? = null,
    val mode: String, // "FOCUS" or "STOPWATCH"
    val durationSeconds: Int,
    val completedAt: Long = System.currentTimeMillis()
)
