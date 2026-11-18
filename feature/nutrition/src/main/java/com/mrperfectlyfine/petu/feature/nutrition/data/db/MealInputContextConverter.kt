package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.TypeConverter
import com.mrperfectlyfine.petu.feature.nutrition.data.model.MealInputContext
import kotlinx.serialization.json.Json

class MealInputContextConverter {
    @TypeConverter
    fun encode(value: MealInputContext?): String? = value?.let { Json.encodeToString(it) }

    @TypeConverter
    fun decode(value: String?): MealInputContext? = value?.let { Json.decodeFromString<MealInputContext>(it) }
}
