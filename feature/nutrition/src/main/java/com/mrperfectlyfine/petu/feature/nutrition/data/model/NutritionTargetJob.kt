package com.mrperfectlyfine.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "nutrition_target_jobs")
data class NutritionTargetJob(
    @PrimaryKey val id: Int = 1,
    val jobId: String,
    val modelId: String,
    val profileJson: String,
    val baselineTargetsJson: String,
    val status: String = "PENDING",
    val error: String? = null,
)

@Serializable
data class TargetCalculationProfile(
    val weight: String, val height: String, val age: String,
    val gender: String, val activityLevel: String, val goal: String,
)

/** Validate archived work before any existing user records are replaced. */
internal fun NutritionTargetJob.validate() {
    require(id == 1 && jobId.isNotBlank() && modelId.isNotBlank()) { "Invalid target calculation identity" }
    require(status in setOf("PENDING", "RUNNING", "SUCCEEDED", "FAILED")) { "Invalid target calculation status" }
    val profile = kotlinx.serialization.json.Json.decodeFromString<TargetCalculationProfile>(profileJson)
    require(profile.weight.trim().toDoubleOrNull()?.let { it.isFinite() && it > 0 } == true)
    require(profile.height.trim().toDoubleOrNull()?.let { it.isFinite() && it > 0 } == true)
    require(profile.age.trim().toIntOrNull()?.let { it > 0 } == true)
    require(profile.gender in setOf("Male", "Female"))
    require(profile.activityLevel in setOf("Sedentary", "Lightly active", "Moderately active", "Very active", "Extra active"))
    require(profile.goal in setOf("Lose weight", "Maintain weight", "Gain weight"))
    val baseline = kotlinx.serialization.json.Json.decodeFromString<List<NutritionTarget>>(baselineTargetsJson)
    require(baseline.map { it.name }.distinct().size == baseline.size)
    require(baseline.all { it.name in com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients.defaultUnits && it.targetAmount.isFinite() && it.targetAmount >= 0 })
}
