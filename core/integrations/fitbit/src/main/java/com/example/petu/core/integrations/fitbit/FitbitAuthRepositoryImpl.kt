package com.example.petu.core.integrations.fitbit

import android.content.SharedPreferences
import com.example.petu.core.common.PetuDiagnostics
import androidx.core.content.edit
import com.example.petu.core.integrations.fitbit.dto.FitbitFoodLogResponse
import com.example.petu.core.integrations.fitbit.dto.FitbitTokenResponse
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
    private val encryptedPrefs: SharedPreferences,
) : FitbitAuthRepository {

    override suspend fun exchangeCodeForToken(authCode: String, codeVerifier: String): Result<Unit> {
        return try {
            val response: FitbitTokenResponse = httpClient.post(FitbitConfig.OAUTH_ACCESS_REFRESH_TOKEN_URI) {
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(FormDataContent(Parameters.build {
                    append("client_id", BuildConfig.FITBIT_CLIENT_ID)
                    append("grant_type", "authorization_code")
                    append("redirect_uri", REDIRECT_URI)
                    append("code", authCode)
                    append("code_verifier", codeVerifier)
                }))
            }.body()

            saveTokens(response)
            Result.success(Unit)
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            if (e is UnknownHostException || e.cause is UnknownHostException) {
                return Result.failure(Exception("Could not connect to Fitbit. Please check your internet connection and try again."))
            }
            Result.failure(e)
        }
    }

    override suspend fun getAccessToken(): String? {
        return encryptedPrefs.getString("fitbit_access_token", null)
    }

    override suspend fun refreshTokenOnAppStart() {
        PetuDiagnostics.event("fitbit.auth", "startup_refresh_check")
        val refreshToken = encryptedPrefs.getString("fitbit_refresh_token", null)
        if (refreshToken != null) {
            PetuDiagnostics.event("fitbit.auth", "refresh_requested")
            refreshAccessToken()
        } else {
            PetuDiagnostics.event("fitbit.auth", "refresh_not_needed")
        }
    }

    override suspend fun logFood(entry: FitbitFoodLogEntry): Result<Long> {
        return try {
            val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(entry.timestampMillis))

            withTokenRefresh { accessToken ->
                val response: FitbitFoodLogResponse = httpClient.post("${FitbitConfig.API_URL}/1/user/-/foods/log.json") {
                    header("Authorization", "Bearer $accessToken")
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(FormDataContent(Parameters.build {
                        append("foodName", entry.foodName)
                        append("amount", "1")
                        append("unitId", "233") // "serving"
                        append("date", currentDate)
                        append("mealTypeId", "7") // "Anytime"

                        entry.nutrients.forEach { (name, amount) ->
                            val paramName = name.toFitbitParam()
                            if (paramName.isNotBlank()) {
                                append(paramName, amount.roundToInt().toString())
                            }
                        }
                    }))
                }.body()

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
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteFoodLog(foodLogId: Long): Result<Unit> {
        return try {
            withTokenRefresh { accessToken ->
                val response: HttpResponse =
                    httpClient.delete("${FitbitConfig.API_URL}/1/user/-/foods/log/${foodLogId}.json") {
                        header("Authorization", "Bearer $accessToken")
                    }

                if (response.status == HttpStatusCode.NoContent) {
                    Result.success(Unit)
                } else {
                    PetuDiagnostics.status("fitbit.food", "delete_failed", response.status.value)
                    Result.failure(Exception("Failed to delete Fitbit log: ${response.status}"))
                }
            }
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            Result.failure(e)
        }
    }

    override suspend fun updateFoodLog(foodLogId: Long, entry: FitbitFoodLogEntry): Result<Unit> {
        PetuDiagnostics.event("fitbit.food", "update_started")

        return try {
            withTokenRefresh { accessToken ->
                val response: HttpResponse = httpClient.post("${FitbitConfig.API_URL}/1/user/-/foods/log/$foodLogId.json") {
                    header("Authorization", "Bearer $accessToken")
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(FormDataContent(Parameters.build {
                        append("food-log-id", foodLogId.toString())
                        append("mealTypeId", "7") // "Anytime"
                        append("amount", "1")
                        append("unitId", "233") // "serving"

                        entry.nutrients.forEach { (name, amount) ->
                            val paramName = name.toFitbitParam()
                            if (paramName.isNotBlank()) {
                                append(paramName, amount.roundToInt().toString())
                            }
                        }
                    }))
                }

                PetuDiagnostics.status("fitbit.food", "update_response", response.status.value)

                if (response.status.isSuccess()) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Fitbit API Error: ${response.status} - ${response.bodyAsText()}"))
                }
            }
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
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

    private fun clearTokens() {
        encryptedPrefs.edit {
            remove("fitbit_access_token")
            remove("fitbit_refresh_token")
        }
    }

    /** Public client (PKCE) refresh - no client_secret / Basic auth header. */
    private suspend fun refreshAccessToken(): Result<Unit> {
        val refreshToken = encryptedPrefs.getString("fitbit_refresh_token", null)
            ?: return Result.failure(Exception("No refresh token available. Please reconnect Fitbit."))

        return try {
            val response: FitbitTokenResponse = httpClient.post(FitbitConfig.OAUTH_ACCESS_REFRESH_TOKEN_URI) {
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(FormDataContent(Parameters.build {
                    append("client_id", BuildConfig.FITBIT_CLIENT_ID)
                    append("grant_type", "refresh_token")
                    append("refresh_token", refreshToken)
                }))
            }.body()

            saveTokens(response)
            PetuDiagnostics.event("fitbit.auth", "refresh_succeeded")
            Result.success(Unit)
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            PetuDiagnostics.failure("fitbit.auth", "refresh_failed", e)
            clearTokens()
            Result.failure(Exception("Your Fitbit session has expired. Please reconnect in settings.", e))
        }
    }

    /**
     * Wraps an authenticated API call; on a 401 it refreshes the token once and retries.
     */
    private suspend fun <T> withTokenRefresh(apiCall: suspend (String) -> T): T {
        val accessToken = getAccessToken() ?: throw Exception("Not authenticated with Fitbit.")
        try {
            return apiCall(accessToken)
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.Unauthorized) {
                PetuDiagnostics.event("fitbit.auth", "access_token_expired")
                refreshAccessToken().getOrThrow()
                val newAccessToken = getAccessToken() ?: throw Exception("Failed to get new access token after refresh.")
                return apiCall(newAccessToken)
            } else {
                throw e
            }
        }
    }

    // Maps our generic nutrient names to Fitbit's specific query parameter names.
    private fun String.toFitbitParam(): String = when (this.lowercase()) {
        "calories" -> "calories"
        "fat" -> "totalFat"
        "carbohydrates" -> "totalCarbohydrate"
        "fiber" -> "dietaryFiber"
        "sugar" -> "sugars"
        "protein" -> "protein"
        "sodium" -> "sodium"
        else -> "" // Ignore others for now
    }

    companion object {
        internal const val REDIRECT_URI = "petuapp://logincallback"
    }
}
