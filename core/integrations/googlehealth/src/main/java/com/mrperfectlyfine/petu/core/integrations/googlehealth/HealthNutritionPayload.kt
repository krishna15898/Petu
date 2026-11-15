package com.mrperfectlyfine.petu.core.integrations.googlehealth

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.serialization.json.*

/** API quantities are kcal and grams, including micronutrients supplied by Petu in mg/mcg. */
internal fun GoogleHealthFoodLogEntry.toDataPoint(): JsonObject {
    require(foodName.isNotBlank()) { "A meal name is required." }
    val start = Instant.ofEpochMilli(timestampMillis)
    val end = start.plusSeconds(1)
    val zone = ZoneId.systemDefault()
    val values = nutrients.associateBy { it.name.lowercase(Locale.ROOT) }
    fun quantity(n: HealthNutrient, energy: Boolean = false): Double {
        require(n.amount.isFinite() && n.amount >= 0) { "Invalid nutrient amount." }
        val amount = when (n.unit.lowercase(Locale.ROOT).trim()) {
            "kcal" -> { require(energy); n.amount }
            "kj" -> { require(energy); n.amount / 4.184 }
            "g" -> { require(!energy); n.amount }
            "mg" -> { require(!energy); n.amount / 1_000 }
            "mcg", "µg", "μg", "ug" -> { require(!energy); n.amount / 1_000_000 }
            else -> throw IllegalArgumentException("Unsupported nutrient unit.")
        }
        require(amount <= 100_000) { "Nutrient amount exceeds Google Health's supported range." }
        return amount
    }
    val nutrientNames = mapOf(
        "protein" to "PROTEIN", "sodium" to "SODIUM", "fiber" to "DIETARY_FIBER", "sugar" to "SUGAR",
        "calcium" to "CALCIUM", "iron" to "IRON", "potassium" to "POTASSIUM", "magnesium" to "MAGNESIUM",
        "cholesterol" to "CHOLESTEROL", "vitamin a" to "VITAMIN_A", "vitamin b6" to "VITAMIN_B6",
        "vitamin b12" to "VITAMIN_B12", "vitamin c" to "VITAMIN_C", "vitamin d" to "VITAMIN_D",
        "vitamin b1 (thiamine)" to "THIAMIN", "vitamin b2 (riboflavin)" to "RIBOFLAVIN",
        "vitamin b3 (niacin)" to "NIACIN", "folate (vitamin b9)" to "FOLATE",
        "phosphorus" to "PHOSPHORUS", "iodine" to "IODINE", "selenium" to "SELENIUM",
        "vitamin e" to "VITAMIN_E", "vitamin k" to "VITAMIN_K", "zinc" to "ZINC", "folate" to "FOLATE",
    )
    return buildJsonObject {
        putJsonObject("nutritionLog") {
            putJsonObject("interval") {
                put("startTime", start.toString()); put("endTime", end.toString())
                put("startUtcOffset", "${zone.rules.getOffset(start).totalSeconds}s")
                put("endUtcOffset", "${zone.rules.getOffset(end).totalSeconds}s")
            }
            put("foodDisplayName", foodName)
            put("mealType", "ANYTIME")
            values["calories"]?.let { putJsonObject("energy") { put("kcal", quantity(it, true)) } }
            values["carbohydrates"]?.let { putJsonObject("totalCarbohydrate") { put("grams", quantity(it)) } }
            values["fat"]?.let { putJsonObject("totalFat") { put("grams", quantity(it)) } }
            putJsonArray("nutrients") {
                nutrientNames.forEach { (name, apiName) -> values[name]?.let { n ->
                    add(buildJsonObject {
                        put("nutrient", apiName)
                        putJsonObject("quantity") { put("grams", quantity(n)) }
                    })
                } }
            }
        }
    }
}
