package com.example.petu.feature.todo.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val listId: Long,
    val title: String,
    val notes: String? = null,
    val dueAt: Instant? = null,
    val isAllDay: Boolean = false,
    val priority: Priority = Priority.NONE,
    val recurrence: Recurrence? = null,
    val reminderOffsetMin: Int? = null,      // reminder = dueAt - offset
    val completedAt: Instant? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)
