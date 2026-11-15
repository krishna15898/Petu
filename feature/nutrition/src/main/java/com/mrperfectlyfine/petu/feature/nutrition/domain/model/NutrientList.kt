package com.mrperfectlyfine.petu.feature.nutrition.domain.model

/**
 * A centralized object to define the standard list of nutrients and their default units.
 * This ensures consistency in API prompts and data storage.
 */
object Nutrients {

    val defaultDailyTargets = mapOf(
        "Calories" to 2000.0,
        "Carbohydrates" to 300.0,
        "Protein" to 50.0,
        "Fat" to 70.0,
    )

    /**
     * A map of nutrient names to their default units.
     * This is used as a fallback if the API does not provide a nutrient.
     */
    val defaultUnits = mapOf(
        "Calories" to "kcal",
        "Protein" to "g",
        "Carbohydrates" to "g",
        "Fat" to "g",
        "Fiber" to "g",
        "Sugar" to "g",
        "Vitamin A" to "mcg",
        "Vitamin C" to "mg",
        "Vitamin D" to "mcg",
        "Vitamin E" to "mg",
        "Vitamin K" to "mcg",
        "Vitamin B1 (Thiamine)" to "mg",
        "Vitamin B2 (Riboflavin)" to "mg",
        "Vitamin B3 (Niacin)" to "mg",
        "Vitamin B6" to "mg",
        "Vitamin B12" to "mcg",
        "Folate (Vitamin B9)" to "mcg",
        "Calcium" to "mg",
        "Iron" to "mg",
        "Magnesium" to "mg",
        "Potassium" to "mg",
        "Sodium" to "mg",
        "Zinc" to "mg",
        "Phosphorus" to "mg",
        "Iodine" to "mcg",
        "Selenium" to "mcg"
    )

    /**
     * A complete list of all nutrient names derived from the keys of the defaultUnits map.
     */
    val allNutrients: List<String> = defaultUnits.keys.toList()
}
