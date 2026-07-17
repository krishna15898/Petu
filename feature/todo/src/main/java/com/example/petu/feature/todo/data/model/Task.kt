package com.example.petu.feature.todo.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val listId: Long,
    val title: String,
    val notes: String? = null,
    @Serializable(with = InstantSerializer::class)
    val dueAt: Instant? = null,
    val isAllDay: Boolean = false,
    val priority: Priority = Priority.NONE,
    val recurrence: Recurrence? = null,
    val reminderOffsetMin: Int? = null,      // reminder = dueAt - offset
    @Serializable(with = InstantSerializer::class)
    val completedAt: Instant? = null,
    @Serializable(with = InstantSerializer::class)
    val createdAt: Instant,
    @Serializable(with = InstantSerializer::class)
    val updatedAt: Instant,
)
