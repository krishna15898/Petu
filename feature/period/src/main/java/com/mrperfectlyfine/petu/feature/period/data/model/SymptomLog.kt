package com.mrperfectlyfine.petu.feature.period.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
@Entity(tableName = "symptom_logs")
data class SymptomLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @Serializable(with = LocalDateSerializer::class)
    val date: LocalDate,
    val tag: SymptomTag,
    val note: String? = null,
)
