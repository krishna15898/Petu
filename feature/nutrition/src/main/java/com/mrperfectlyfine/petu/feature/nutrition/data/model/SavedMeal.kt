package com.mrperfectlyfine.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail

@Serializable
@Entity(tableName = "saved_meals")
data class SavedMeal(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val imageUrl: String?,
    val nutrients: List<NutrientDetail>,
    val calories: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val originalDescription: String? = null,
)

internal fun SavedMeal.inputContext(): MealInputContext {
    // Older favourites can have a headline total without a matching nutrient row.
    val headlineTotals = listOf(
        NutrientDetail("Calories", calories, "kcal"),
        NutrientDetail("Protein", protein, "g"),
        NutrientDetail("Carbohydrates", carbs, "g"),
        NutrientDetail("Fat", fat, "g"),
    )
    val originalNutrients = nutrients + headlineTotals.filter { total ->
        nutrients.none { it.name.equals(total.name, ignoreCase = true) }
    }
    return MealInputContext(originalDescription, ParsedNutritionResponse(name, originalNutrients))
}
