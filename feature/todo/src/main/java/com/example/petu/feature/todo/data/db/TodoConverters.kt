package com.example.petu.feature.todo.data.db

import androidx.room.TypeConverter
import com.example.petu.feature.todo.data.model.Priority
import com.example.petu.feature.todo.data.model.Recurrence
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

class TodoConverters {
    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let { Instant.ofEpochMilli(it) }

    @TypeConverter
    fun fromPriority(value: Priority): String = value.name

    @TypeConverter
    fun toPriority(value: String): Priority = Priority.valueOf(value)

    @TypeConverter
    fun fromRecurrence(value: Recurrence?): String? = value?.let { Json.encodeToString(it) }

    @TypeConverter
    fun toRecurrence(value: String?): Recurrence? = value?.let { Json.decodeFromString<Recurrence>(it) }
}
