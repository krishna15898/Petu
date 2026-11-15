package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import kotlin.math.round

/**
 * Small local models occasionally emit schema labels as nutrients, aliases such as
 * "carbs", or calories that are lower than the energy implied by the returned
 * macros. Normalize AI output before it reaches editable UI or durable storage.
 */
object NutritionResultNormalizer {

    fun normalize(response: ParsedNutritionResponse): ParsedNutritionResponse {
        val values = linkedMapOf<String, Double>()
        response.nutrients.forEach { nutrient ->
            val canonical = canonicalName(nutrient.name) ?: return@forEach
            val amount = nutrient.amount.takeIf { it.isFinite() && it >= 0.0 } ?: return@forEach
            values.putIfAbsent(canonical, amount)
        }

        val protein = values["Protein"] ?: 0.0
        val carbs = values["Carbohydrates"] ?: 0.0
        val fat = values["Fat"] ?: 0.0
        val macroCalories = protein * 4.0 + carbs * 4.0 + fat * 9.0
        val reportedCalories = values["Calories"] ?: 0.0

        // Calories cannot realistically be below the energy already represented by
        // protein/carbohydrates/fat. Correct only obvious under-reporting; do not
        // reduce a model's calorie estimate because alcohol/fiber/rounding can make
        // total calories higher than the 4/4/9 macro estimate.
        if (macroCalories > 0.0 && reportedCalories < macroCalories * 0.85) {
            values["Calories"] = macroCalories
        }

        return ParsedNutritionResponse(
            foodName = response.foodName.trim().ifBlank { "Meal" },
            nutrients = Nutrients.allNutrients.map { name ->
                NutrientDetail(
                    name = name,
                    amount = roundOneDecimal(values[name] ?: 0.0),
                    unit = Nutrients.defaultUnits.getValue(name),
                )
            },
        )
    }

    private fun canonicalName(raw: String): String? {
        val key = normalizeKey(raw)
        canonicalByKey[key]?.let { return it }
        return aliases[key]
    }

    private fun normalizeKey(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0

    private val canonicalByKey: Map<String, String> =
        Nutrients.allNutrients.associateBy(::normalizeKey)

    private val aliases = mapOf(
        "calorie" to "Calories",
        "energy" to "Calories",
        "kcal" to "Calories",
        "carb" to "Carbohydrates",
        "carbs" to "Carbohydrates",
        "carbohydrate" to "Carbohydrates",
        "totalcarbohydrate" to "Carbohydrates",
        "fats" to "Fat",
        "totalfat" to "Fat",
        "fibre" to "Fiber",
        "dietaryfiber" to "Fiber",
        "dietaryfibre" to "Fiber",
    )
}
