package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients

object NutritionPrompts {
    private fun amountInstructions(field: String): String =
        "Return compact JSON. \"$field\" is an object mapping these exact keys to numeric totals " +
            "in the indicated units: " + NutritionOutput.namesByKey.entries.joinToString(", ") { (key, name) ->
                "$key (${Nutrients.defaultUnits.getValue(name)})"
            } + ". Include each key once, with no extra keys. Values must be finite and nonnegative. "

    private fun mealInstructions(): String =
        amountInstructions("nutrients") +
            "Also include \"foodName\": a short title of the actual meal. " +
            "Estimate ordinary edible portions and adjust for preparation and quantity. Add calories and macros " +
            "from EVERY item; do not use only the largest item's calorie count. " +
            "Unknown micronutrients may be 0. Calories should be consistent with " +
            "4*Protein + 4*Carbohydrates + 9*Fat. " +
            "Calibration per ordinary serving: large egg about 75 kcal, 6g protein, 5g fat; " +
            "cup cooked rice about 200 kcal, 4g protein, 45g carbohydrates, 0.5g fat; tablespoon oil about 120 kcal. " +
            "These are calibration anchors, not the meal to analyze. "

    fun analyzeImageSystem(): String =
        "Estimate nutrition for the food in the supplied image. Identify every visible item and its quantity. " +
            mealInstructions()

    fun analyzeTextSystem(): String =
        "Estimate nutrition for the user's food description. Use its actual items and quantities. " + mealInstructions()

    fun editWithAiSystem(): String =
        "Update the supplied meal according to the user's instruction. Recalculate totals for changed quantities, " +
            "removed, replaced or added items; update its foodName. Existing data uses display names and units. " +
            "Return the new totals using the output keys below. " + mealInstructions()

    fun editWithAiUser(currentDataJson: String, instruction: String): String = """
        Current nutritional data: $currentDataJson

        Instruction: "$instruction"
    """.trimIndent()

    fun computeTargetsSystem(): String =
        "Calculate daily nutrition targets from the supplied age, gender, height, weight, activity and goal. " +
            "Estimate basal metabolic rate, adjust for activity and weight goal, and assign realistic macros. " +
            "Calories should be consistent with 4*Protein + 4*Carbohydrates + 9*Fat. " +
            "Use ordinary adult micronutrient recommendations. Round amounts to one decimal place. " +
            amountInstructions("targets")

    fun computeTargetsUser(
        weight: String,
        height: String,
        age: String,
        gender: String,
        activityLevel: String,
        goal: String,
    ): String = """
        - Age: $age years
        - Gender: $gender
        - Height: $height cm
        - Weight: $weight kg
        - Activity Level: $activityLevel
        - Goal: $goal
    """.trimIndent()
}
