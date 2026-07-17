package com.example.petu.feature.notes.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String = "",        // may be blank; list falls back to first body line
    val body: String = "",         // markdown source of truth
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    @Serializable(with = InstantSerializer::class)
    val createdAt: Instant,
    @Serializable(with = InstantSerializer::class)
    val updatedAt: Instant,
)

/** First non-blank body line - used wherever a blank title needs a fallback (list rows, dashboard card). */
fun Note.firstBodyLine(): String? = body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()

/** [title], or [firstBodyLine] if title is blank. */
fun Note.displayTitle(): String = title.ifBlank { firstBodyLine() ?: "Untitled" }
