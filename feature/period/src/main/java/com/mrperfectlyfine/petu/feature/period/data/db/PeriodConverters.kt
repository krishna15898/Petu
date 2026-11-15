package com.mrperfectlyfine.petu.feature.period.data.db

import androidx.room.TypeConverter
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import java.time.LocalDate

class PeriodConverters {
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun toLocalDate(value: Long?): LocalDate? = value?.let { LocalDate.ofEpochDay(it) }

    @TypeConverter
    fun fromSymptomTag(value: SymptomTag): String = value.name

    @TypeConverter
    fun toSymptomTag(value: String): SymptomTag = SymptomTag.valueOf(value)
}
