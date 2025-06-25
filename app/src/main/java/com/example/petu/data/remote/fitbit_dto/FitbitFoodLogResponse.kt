package com.example.petu.data.remote.fitbit_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A robust data class that can handle both success and error responses from the Fitbit API.
 * All top-level fields are nullable to prevent parsing errors if one is not present.
 */
@Serializable
data class FitbitFoodLogResponse(
    // This field is present on success
    @SerialName("foodLog")
    val foodLog: FoodLog? = null,

    // This field is present in the successful response but we don't need its data
    @SerialName("foodDay")
    val foodDay: FoodDaySummary? = null,

    // This field is present on failure
    val errors: List<FitbitError>? = null
)

@Serializable
data class FoodLog(
    @SerialName("logId")
    val logId: Long
)

@Serializable
data class FoodDaySummary(
    val date: String? = null
)

@Serializable
data class FitbitError(
    val errorType: String,
    val fieldName: String,
    val message: String
)
