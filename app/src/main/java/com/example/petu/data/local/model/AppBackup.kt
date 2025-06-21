package com.example.petu.data.model

import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.NutritionTarget
import kotlinx.serialization.Serializable

@Serializable
data class AppBackup(
    val backupVersion: Int,
    val exportDate: String,
    // Add a field for the user's selected model preference
    val userModelSelection: String,
    val meals: List<LoggedMeal>,
    val targets: List<NutritionTarget>
)