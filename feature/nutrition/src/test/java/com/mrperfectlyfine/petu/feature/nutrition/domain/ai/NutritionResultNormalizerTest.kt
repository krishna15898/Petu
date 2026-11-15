package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NutritionResultNormalizerTest {

    @Test
    fun dropsSchemaLabelsCanonicalizesAliasesAndFillsStandardNutrients() {
        val result = NutritionResultNormalizer.normalize(
            ParsedNutritionResponse(
                foodName = "  two eggs  ",
                nutrients = listOf(
                    NutrientDetail("name", 0.0, "none"),
                    NutrientDetail("calorie", 150.0, "g"),
                    NutrientDetail("carbs", 2.0, "grams"),
                    NutrientDetail("Protein", 12.0, "grams"),
                    NutrientDetail("Fat", 10.0, "grams"),
                ),
            ),
        )

        assertEquals("two eggs", result.foodName)
        assertEquals(Nutrients.allNutrients, result.nutrients.map { it.name })
        assertFalse(result.nutrients.any { it.name.equals("name", ignoreCase = true) })
        assertEquals("kcal", result.nutrients.first { it.name == "Calories" }.unit)
        assertEquals("g", result.nutrients.first { it.name == "Carbohydrates" }.unit)
    }

    @Test
    fun raisesImpossibleLowCaloriesToReturnedMacroEnergy() {
        val result = NutritionResultNormalizer.normalize(
            ParsedNutritionResponse(
                "Meal",
                listOf(
                    NutrientDetail("Calories", 100.0, "kcal"),
                    NutrientDetail("Protein", 5.0, "g"),
                    NutrientDetail("Carbohydrates", 30.0, "g"),
                    NutrientDetail("Fat", 10.0, "g"),
                ),
            ),
        )

        assertEquals(230.0, result.nutrients.first { it.name == "Calories" }.amount, 0.0)
    }

    @Test
    fun doesNotLowerCaloriesWhenMacrosAreIncomplete() {
        val result = NutritionResultNormalizer.normalize(
            ParsedNutritionResponse(
                "Meal",
                listOf(
                    NutrientDetail("Calories", 100.0, "kcal"),
                    NutrientDetail("Protein", 10.0, "g"),
                    NutrientDetail("Fat", 0.0, "g"),
                ),
            ),
        )

        assertEquals(100.0, result.nutrients.first { it.name == "Calories" }.amount, 0.0)
    }
}
