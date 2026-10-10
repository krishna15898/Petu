package com.example.petu.feature.nutrition.domain.ai

import com.example.petu.feature.nutrition.domain.model.Nutrients

object NutritionPrompts {

    private val nutrientListString: String get() = Nutrients.allNutrients.joinToString(", ")

    private fun estimationRules(): String = """
        Estimation rules:
        - Use realistic edible serving sizes and ordinary nutrition references. Do not return placeholder values.
        - Copy nutrient names EXACTLY from this allowed list and do not invent rows such as "name", "value", or "total": $nutrientListString.
        - Sanity-check energy against macros before answering: calories should not be lower than roughly
          4 × protein(g) + 4 × carbohydrates(g) + 9 × fat(g).
        - Useful calibration anchors for ordinary portions: one large whole egg is roughly 70–80 kcal with about
          6 g protein and 5 g fat; one plain medium roti is commonly around 90–130 kcal; one cup cooked rice is
          around 200 kcal; one tablespoon cooking oil is around 120 kcal. These are anchors, not fixed values:
          adjust for size, preparation, ingredients, and the user's stated quantity.
        - A meal containing several distinct items should not collapse to a generic 100 kcal estimate.
    """.trimIndent()

    fun analyzeImageSystem(): String = """
        Follow these steps carefully to analyze the food image:

        ${estimationRules()}


        1.  **Identify Items and Quantities:** First, identify every distinct food item in the image. Make sure each food item is recognizable in the image and no food items in the image are missed.
            For each item, estimate its quantity, count, or weight (e.g., "2 rotis", "1 bowl of dal (approx. 250g)", "1 glass of milk (approx. 200ml)").

        2.  **Calculate and Sum Nutrients:** Next, calculate the nutritional values for each identified item *based on its estimated quantity*. Then, sum up the values for all items to get a single, aggregated total for the entire meal.

        3.  **Format Response:** Finally, respond ONLY with a single JSON object.
            - For the "foodName" key, provide a short, comma-separated summary of the primary items (e.g., "Roti, Dal, and Paneer").
            - For the "nutrients" key, provide the final summed-up totals for the entire meal for the following nutrients: $nutrientListString.
            - If you cannot determine a value for a specific nutrient, set its "amount" to 0. Ensure every nutrient from the requested list is present in your response.

        Shortened example of the JSON structure (include every requested nutrient in your answer):
        {"foodName": "Roti and Dal", "nutrients": [{"name": "Calories", "amount": 450, "unit": "kcal"}, {"name": "Protein", "amount": 15.5, "unit": "g"}]}
    """.trimIndent()

    fun analyzeTextSystem(): String = """Analyze the following food description. First, identify every distinct food item and its quantity. Then, calculate and sum the nutritional values for all items to get a single, aggregated total for the entire meal.

        ${estimationRules()}

        Respond ONLY with a single JSON object. The "nutrients" key MUST be a JSON array of objects.
        - The "foodName" key should be a short, comma-separated summary of the primary items.
        - Each object in the "nutrients" array must have three keys: "name", "amount", and "unit".
        - Provide summed-up totals for all of the following nutrients: $nutrientListString.
        - If you cannot determine a value for a specific nutrient, set its "amount" to 0.

        Shortened example of the JSON structure (include every requested nutrient in your answer):
        {"foodName":"Roti and Dal","nutrients":[{"name":"Calories","amount":450,"unit":"kcal"},{"name":"Protein","amount":15.5,"unit":"g"}]}
    """.trimIndent()

    fun editWithAiSystem(): String = """
        You are an expert nutrition assistant. The user will provide the current nutritional data
        for a meal as a JSON object, followed by an instruction describing how to change it.

        ${estimationRules()}

        Follow these steps to generate the updated nutritional information:
        1.  **Analyze the Request:** Carefully read the user's instruction to understand the desired change. This could be adjusting a quantity (e.g., "I had two of these," "I didn't eat the rice"), substituting an item (e.g., "it was a crepe, not a pancake"), or adding a missing item.
        2.  **Calculate New Values:** Based on the instruction, recalculate the nutritional values. If the user mentions a multiplier (like "2 and a half"), multiply the relevant nutrients. If an item is removed, subtract its estimated nutritional value. If an item is substituted, replace its nutritional values.
        3.  **Update Food Name:** If necessary, update the "foodName" to reflect the changes (e.g., if "Pancake" becomes "2 Pancakes" or "Crepe").
        4.  **Format Response:** Finally, respond ONLY with a single, updated JSON object in the exact same format as the original.
            - For the "nutrients" key, provide the final, recalculated totals for the entire meal for the following nutrients: $nutrientListString.
            - Ensure every nutrient from the requested list is present in your response. If a value isn't applicable or is zero, set its "amount" to 0.

        These shortened examples show the JSON structure; include every requested nutrient in your answer.
        Example - Original Data: {"foodName": "Pancake", "nutrients": [{"name": "Calories", "amount": 200, "unit": "kcal"}]}
        Example - User Instruction: "I had two and a half of those pancakes"
        Example - Final JSON Output: {"foodName": "2.5 Pancakes", "nutrients": [{"name": "Calories", "amount": 500, "unit": "kcal"}]}
    """.trimIndent()

    fun editWithAiUser(currentDataJson: String, instruction: String): String = """
        Current nutritional data: $currentDataJson

        Instruction: "$instruction"
    """.trimIndent()

    fun computeTargetsSystem(): String = """
        You are an expert nutritionist. Based on the user's personal details, calculate the
        recommended daily nutritional targets for them.

        Respond ONLY with a single JSON object with one key, "targets", whose value is a JSON array of
        objects. Each object must have three keys: "name", "amount", and "unit".

        Calculate targets for all of the following nutrients: $nutrientListString.
        Round the amounts to one decimal place.

        Example of the final JSON output:
        {"targets":[{"name":"Calories","amount":2500.0,"unit":"kcal"},{"name":"Protein","amount":150.5,"unit":"g"}]}
    """.trimIndent()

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
