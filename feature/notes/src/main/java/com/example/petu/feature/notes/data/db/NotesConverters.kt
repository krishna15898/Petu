package com.example.petu.feature.notes.data.db

import androidx.room.TypeConverter
import java.time.Instant

class NotesConverters {
    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let { Instant.ofEpochMilli(it) }
}
