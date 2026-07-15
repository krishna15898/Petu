package com.example.petu.core.integrations.fitbit.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A robust data class that can handle both success and error responses from the Fitbit API.
 * The success-related fields are nullable to handle cases where an error is returned.
 */
@Serializable
data class FitbitFoodLogResponse(
    @SerialName("foodLog")
    val foodLog: FoodLog? = null,

    @SerialName("foodDay")
    val foodDay: FoodDaySummary? = null,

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

/**
 * A highly resilient data class for Fitbit API errors.
 * All fields are nullable and have default null values, allowing the parser to
 * handle any combination of error fields returned by the API without crashing.
 */
@Serializable
data class FitbitError(
    val errorType: String? = null,
    val fieldName: String? = null,
    val message: String? = null
)
