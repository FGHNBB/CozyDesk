package com.cozydesk.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cozydesk.app.domain.model.CountdownEvent

@Entity(tableName = "countdown_events")
data class CountdownEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val targetEpochDay: Long,
    val tag: String? = null,
    val isFocus: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

fun CountdownEventEntity.toDomain(): CountdownEvent = CountdownEvent(
    id = id,
    title = title,
    targetEpochDay = targetEpochDay,
    tag = tag,
    isFocus = isFocus,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun CountdownEvent.toEntity(): CountdownEventEntity = CountdownEventEntity(
    id = id,
    title = title.trim(),
    targetEpochDay = targetEpochDay,
    tag = tag?.trim()?.takeIf { it.isNotEmpty() },
    isFocus = isFocus,
    createdAt = createdAt,
    updatedAt = updatedAt
)
