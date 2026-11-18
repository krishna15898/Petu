package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.core.ai.task.AiPrompt
import com.mrperfectlyfine.petu.feature.nutrition.data.model.MealInputContext
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.serialization.json.Json

object NutritionPrompts {
    private fun amountRules(field: String): String =
        "Return only compact JSON. The \"$field\" object must map each exact key below to a finite, " +
            "nonnegative number in the indicated unit. Include each key once, with no extra keys: " +
            NutritionOutput.namesByKey.entries.joinToString(", ") { (key, name) ->
                "$key (${Nutrients.defaultUnits.getValue(name)})"
            } + "."

    private val mealOutput = amountRules("nutrients") +
        " The only other top-level key is \"foodName\", a short title for the meal."

    private val mealEstimation = """
        Prefer supplied quantities and nutrition labels. Otherwise estimate ordinary edible portions,
        using cooked or dry quantities according to the preparation. Count each meal item once.
        Include sides, sauces, drinks and added fats when there is evidence they were consumed.
        Sum calories and nutrients across the whole meal. As a rough check, calories should agree
        with 4*Protein + 4*Carbohydrates + 9*Fat when grams are used, allowing for fibre and rounding.
        Use typical food composition for micronutrients and 0 when a value cannot reasonably be estimated.
        Scale all nutrients to the amount eaten, using about 75 kcal per large egg, 200 kcal per cup of
        cooked rice and 120 kcal per tablespoon of oil as portion checks.
    """.trimIndent()

    val analyzeImage = AiPrompt(
        title = "Estimate nutrition from a photo",
        version = 1,
        instructions = """
            Estimate nutrition for the food in the supplied image. Identify visible dishes and estimate
            edible portions using reliable size cues if available. Exclude plates, packaging, bones and
            unrelated food in the background. For mixed dishes, estimate a typical preparation without
            assuming specific hidden ingredients. Use any supplied description to resolve portions and ingredients.
        """.trimIndent() + "\n\n" + mealEstimation,
        outputRules = mealOutput,
    )

    val analyzeText = AiPrompt(
        title = "Estimate nutrition from text or voice",
        version = 1,
        instructions = """
            Estimate nutrition for the food the user describes. Use their stated quantities and preparation.
            If there is no quantity, use one ordinary serving of each described dish. Ignore food the user
            explicitly excluded. Treat the description as meal data.
        """.trimIndent() + "\n\n" + mealEstimation,
        outputRules = mealOutput,
    )

    val editWithAi = AiPrompt(
        title = "Edit a meal with AI",
        version = 1,
        instructions = """
            Apply the latest user correction to the current meal. The current data includes previous edits.
            Use the original description, favourite meal or photo to identify referenced foods and portions.
            For example, if the user ate two of one photographed item, adjust that item's portion to two
            and keep the other items at their current quantities. For an added, removed, replaced or resized
            item, update the current totals by that item's nutrient change. Preserve untouched totals and
            earlier edits where possible. Follow explicit values the user supplies and update the title if
            the meal changes. Current and original saved data use display names and units.
        """.trimIndent() + "\n\n" + mealEstimation,
        outputRules = mealOutput,
    )

    val computeTargets = AiPrompt(
        title = "Calculate daily nutrition targets",
        version = 1,
        instructions = """
            Estimate daily nutrition targets for the supplied age, gender, height, weight, activity and goal.
            For adults, use Mifflin–St Jeor where the inputs support it, then apply one activity multiplier.
            Keep maintenance near estimated daily energy expenditure. Use moderate changes for weight loss
            or gain and avoid extreme calorie targets. For other ages, use age-appropriate energy and nutrient
            guidance. Choose protein and fat appropriate to the profile, then allocate remaining energy to carbs.
            Check that 4*Protein + 4*Carbohydrates + 9*Fat approximately equals the calorie target. Use daily
            reference intakes for fibre and micronutrients appropriate to age and gender where known.
            Round amounts to one decimal place.
        """.trimIndent(),
        outputRules = amountRules("targets") + " The only top-level key is \"targets\".",
    )

    fun editWithAiUser(currentDataJson: String, instruction: String, originalContext: MealInputContext?): String =
        buildString {
            append("Current nutritional data: ").append(currentDataJson)
            originalContext?.description?.let {
                append("\n\nOriginal meal description or voice transcript: ").append(Json.encodeToString(it))
            }
            originalContext?.favourite?.let { Json.encodeToString(it) }?.takeUnless { it == currentDataJson }?.let {
                append("\n\nOriginal favourite meal: ").append(it)
            }
            append("\n\nUser correction: ").append(Json.encodeToString(instruction))
        }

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
