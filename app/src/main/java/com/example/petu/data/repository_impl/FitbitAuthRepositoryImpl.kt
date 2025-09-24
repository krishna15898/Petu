package com.example.petu.data.repository_impl

import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import com.example.petu.BuildConfig
import com.example.petu.core.di.FitbitClient
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.remote.fitbit_dto.FitbitFoodLogResponse
import com.example.petu.data.remote.fitbit_dto.FitbitTokenResponse
import com.example.petu.domain.repository.FitbitAuthRepository
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

class FitbitAuthRepositoryImpl @Inject constructor(
    @FitbitClient private val httpClient: HttpClient,
    private val encryptedPrefs: SharedPreferences
) : FitbitAuthRepository {

    private val tokenUrl = BuildConfig.FITBIT_OAUTH_2_0_ACCESS_REFRESH_TOKEN_URI
    private val fitbitApiUrl = BuildConfig.FITBIT_API_URL

    override suspend fun exchangeCodeForToken(authCode: String): Result<Unit> {
        return try {
            val credentials = "${BuildConfig.FITBIT_CLIENT_ID}:${BuildConfig.FITBIT_CLIENT_SECRET}"
            val encodedCredentials = Base64.encodeToString(credentials.toByteArray(), Base64.NO_WRAP)

            val response: FitbitTokenResponse = httpClient.post(tokenUrl) {
                header("Authorization", "Basic $encodedCredentials")
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(FormDataContent(Parameters.build {
                    append("clientId", BuildConfig.FITBIT_CLIENT_ID)
                    append("grant_type", "authorization_code")
                    append("redirect_uri", "petuapp://logincallback")
                    append("code", authCode)
                }))
            }.body()

            saveTokens(response)
            Result.success(Unit)

        } catch (e: Exception) {
            e.printStackTrace()
            // Catch the specific DNS lookup error and return a user-friendly message.
            if (e is UnknownHostException || e.cause is UnknownHostException) {
                return Result.failure(Exception("Could not connect to Fitbit. Please check your internet connection and try again."))
            }
            // Return a generic failure for other exceptions.
            return Result.failure(e)
        }
    }

    override suspend fun getAccessToken(): String? {
        return encryptedPrefs.getString("fitbit_access_token", null)
    }

    override suspend fun refreshTokenOnAppStart() {
        Log.d(TAG, "Checking for Fitbit token refresh on app start.")
        val refreshToken = encryptedPrefs.getString("fitbit_refresh_token", null)
        if (refreshToken != null) {
            Log.d(TAG, "Refresh token found, attempting to refresh access token.")
            refreshAccessToken()
        } else {
            Log.d(TAG, "No refresh token found, skipping refresh.")
        }
    }

    override suspend fun logFood(meal: LoggedMeal): Result<Long> {
        return try {
            val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(meal.timestamp))

            withTokenRefresh { accessToken ->
                val response: FitbitFoodLogResponse = httpClient.post("$fitbitApiUrl/1/user/-/foods/log.json") {
                    header("Authorization", "Bearer $accessToken")
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(FormDataContent(Parameters.build {
                        append("foodName", meal.foodName)
                        append("amount", "1")
                        append("unitId", "233") // "serving"
                        append("date", currentDate)
                        append("mealTypeId", "7") // "Anytime"

                        meal.nutrients.forEach { nutrient ->
                            val paramName = nutrient.name.toFitbitParam()
                            if (paramName.isNotBlank()) {
                                // Correctly format the number: round to an integer and convert to a string.
                                val amountString = nutrient.amount.roundToInt().toString()
                                append(paramName, amountString)
                            }
                        }
                    }))
                }.body()

                // Check if the response was a success (foodLog is present) or a failure (errors is present)
                if (response.foodLog != null) {
                    Result.success(response.foodLog.logId)
                } else if (!response.errors.isNullOrEmpty()) {
                    val error = response.errors.first()
                    Result.failure(Exception("Fitbit API Error: ${error.message} (Field: ${error.fieldName})"))
                } else {
                    Result.failure(Exception("Unknown error from Fitbit API."))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }

    private fun saveTokens(tokenResponse: FitbitTokenResponse) {
        encryptedPrefs.edit {
            putString("fitbit_access_token", tokenResponse.accessToken)
                .putString("fitbit_refresh_token", tokenResponse.refreshToken)
                .putString("fitbit_user_id", tokenResponse.userId)
        }
    }

    override suspend fun deleteFoodLog(foodLogId: Long): Result<Unit> {
        return try {
            // Make the DELETE request
            withTokenRefresh { accessToken ->
                val response: HttpResponse =
                    httpClient.delete("$fitbitApiUrl/1/user/-/foods/log/${foodLogId}.json") {
                        header("Authorization", "Bearer $accessToken")
                    }

                // Check if the request was successful (HTTP 204 No Content)
                if (response.status == HttpStatusCode.NoContent) {
                    Result.success(Unit)
                } else {
                    // If not successful, log the response body and return a failure
                    val errorBody = response.bodyAsText()
                    println("Fitbit Delete Error Response: $errorBody")
                    Result.failure(Exception("Failed to delete Fitbit log: ${response.status} - $errorBody"))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }


    override suspend fun updateFoodLog(meal: LoggedMeal): Result<Unit> {
        val foodLogId = meal.fitbitLogId ?: return Result.failure(Exception("Cannot update meal without a Fitbit Log ID."))
        Log.d(TAG, "Updating Fitbit log for meal with fitbit ID: $foodLogId")

        return try {
            withTokenRefresh { accessToken ->
                val response: HttpResponse = httpClient.post("$fitbitApiUrl/1/user/-/foods/log/$foodLogId.json") {
                    header("Authorization", "Bearer $accessToken")
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(FormDataContent(Parameters.build {
                        append("food-log-id", foodLogId.toString())
                        append("mealTypeId", "7") // "Anytime"
                        append("amount", "1")
                        append("unitId", "233") // "serving"

                        // Add updated nutritional info as parameters
                        meal.nutrients.forEach { nutrient ->
                            val paramName = nutrient.name.toFitbitParam()
                            if (paramName.isNotBlank()) {
                                val amountString = nutrient.amount.roundToInt().toString()
                                append(paramName, amountString)
                            }
                        }
                    }))
                }

                Log.d(TAG, "Fitbit update response status: ${response.status}")
                Log.d(TAG, "Fitbit update response content: ${response.bodyAsText()}")

                if (response.status.isSuccess()) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Fitbit API Error: ${response.status} - ${response.bodyAsText()}"))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }

    // Helper to map our nutrient names to Fitbit's specific query parameter names
    private fun String.toFitbitParam(): String = when(this.lowercase()) {
        "calories" -> "calories"
        "fat" -> "totalFat"
        "carbohydrates" -> "totalCarbohydrate"
        "fiber" -> "dietaryFiber"
        "sugar" -> "sugars"
        "protein" -> "protein"
        "sodium" -> "sodium"
        else -> "" // Ignore others for now
    }

    /**
     * A private function to handle refreshing the access token using the refresh_token.
     */
    suspend fun refreshAccessToken(): Result<Unit> {
        val refreshToken = encryptedPrefs.getString("fitbit_refresh_token", null)
            ?: return Result.failure(Exception("No refresh token available. Please reconnect Fitbit."))

        return try {
            val credentials = "${BuildConfig.FITBIT_CLIENT_ID}:${BuildConfig.FITBIT_CLIENT_SECRET}"
            val encodedCredentials = Base64.encodeToString(credentials.toByteArray(), Base64.NO_WRAP)

            val response: FitbitTokenResponse = httpClient.post(tokenUrl) {
                header("Authorization", "Basic $encodedCredentials")
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(FormDataContent(Parameters.build {
                    append("grant_type", "refresh_token")
                    append("refresh_token", refreshToken)
                }))
            }.body()

            saveTokens(response) // Save the new set of tokens
            Log.d(TAG, "Fitbit token refresh successful.")
            Result.success(Unit)

        } catch (e: Exception) {
            e.printStackTrace()
            Log.e(TAG, "Fitbit token refresh failed.", e)
            // If the refresh itself fails, the refresh token is likely invalid.
            // We should clear the tokens to force a full re-authentication.
            clearTokens()
            Result.failure(Exception("Your Fitbit session has expired. Please reconnect in settings.", e))
        }
    }

    /**
     * A higher-order function to wrap API calls with token refresh logic.
     * It executes a block of code, and if it fails with a 401 Unauthorized error,
     * it attempts to refresh the token and retries the block once.
     */
    private suspend fun <T> withTokenRefresh(apiCall: suspend (String) -> T): T {
        val accessToken = getAccessToken() ?: throw Exception("Not authenticated with Fitbit.")
        try {
            // First attempt with the current token
            return apiCall(accessToken)
        } catch (e: ClientRequestException) {
            // Check if the error is due to an expired token
            if (e.response.status == HttpStatusCode.Unauthorized) {
                println("Fitbit token expired, attempting to refresh...")
                // Attempt to refresh the token. If it fails, getOrThrow will re-throw the exception.
                refreshAccessToken().getOrThrow()
                // If refresh succeeds, get the new token and retry the original API call.
                val newAccessToken = getAccessToken() ?: throw Exception("Failed to get new access token after refresh.")
                return apiCall(newAccessToken)
            } else {
                // If it's a different client error (e.g., 400 Bad Request), re-throw it.
                throw e
            }
        }
    }

    private fun clearTokens() {
        encryptedPrefs.edit {
            remove("fitbit_access_token")
            remove("fitbit_refresh_token")
        }
    }

    companion object {
        private const val TAG = "FitbitAuthRepo"
    }
}