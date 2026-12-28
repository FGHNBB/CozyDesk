package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cozydesk.app.domain.model.CheckInMood
import com.cozydesk.app.domain.model.DailyCheckIn

@Entity(tableName = "daily_check_ins")
data class DailyCheckInEntity(
    @PrimaryKey
    val dateEpochDay: Long,
    val mood: String,
    val note: String,
    val updatedAt: Long = System.currentTimeMillis()
)

fun DailyCheckInEntity.toDomain(): DailyCheckIn = DailyCheckIn(
    dateEpochDay = dateEpochDay,
    mood = CheckInMood.fromNameOrDefault(mood),
    note = note,
    updatedAt = updatedAt
)

fun DailyCheckIn.toEntity(): DailyCheckInEntity = DailyCheckInEntity(
    dateEpochDay = dateEpochDay,
    mood = mood.name,
    note = note.trim(),
    updatedAt = updatedAt
)
