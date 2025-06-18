package com.example.petu.data.local.model

import kotlinx.serialization.Serializable

/**
 * Represents the top-level structure of the JSON backup file.
 * @property backupVersion A version number for handling future format changes.
 * @property exportDate The ISO 8601 timestamp of when the export occurred.
 * @property meals A list of all saved meal logs.
 * @property targets A list of all user-defined nutrition targets.
 */
@Serializable
data class AppBackup(
    val backupVersion: Int,
    val exportDate: String,
    val meals: List<LoggedMeal>,
    val targets: List<NutritionTarget>
)