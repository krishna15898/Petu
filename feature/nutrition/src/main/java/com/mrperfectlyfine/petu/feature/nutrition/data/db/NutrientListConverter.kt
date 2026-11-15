package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.TypeConverter
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class NutrientListConverter {
    @TypeConverter
    fun fromNutrientDetailList(value: List<NutrientDetail>?): String? {
        return value?.let { Json.encodeToString(it) }
    }

    @TypeConverter
    fun toNutrientDetailList(value: String?): List<NutrientDetail>? {
        return value?.let { Json.decodeFromString<List<NutrientDetail>>(it) }
    }
}
