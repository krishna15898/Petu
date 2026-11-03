package com.example.petu.core.integrations.fitbit

import android.content.SharedPreferences
import com.example.petu.core.common.PetuDiagnostics
import androidx.core.content.edit
import com.example.petu.core.integrations.fitbit.dto.FitbitFoodLogResponse
import com.example.petu.core.integrations.fitbit.dto.FitbitTokenResponse
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import java.net.UnknownHostException
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.ktor.client.plugins.ClientRequestException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

class FitbitAuthRepositoryImpl @Inject constructor(
    @FitbitClient private val httpClient: HttpClient,
    private val encryptedPrefs: SharedPreferences,
) : FitbitAuthRepository {
    private val tokenLock = Mutex()

    override suspend fun exchangeCodeForToken(authCode: String, codeVerifier: String): Result<Unit> {
        return try {
            val response = httpClient.post(FitbitConfig.OAUTH_ACCESS_REFRESH_TOKEN_URI) {
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(FormDataContent(Parameters.build {
                    append("client_id", BuildConfig.FITBIT_CLIENT_ID)
                    append("grant_type", "authorization_code")
                    append("redirect_uri", REDIRECT_URI)
                    append("code", authCode)
                    append("code_verifier", codeVerifier)
                }))
            }
            if (!response.status.isSuccess()) {
                PetuDiagnostics.status("fitbit.auth", "exchange_failed", response.status.value)
                return Result.failure(tokenExchangeFailure(response))
            }

            saveTokens(response.body())
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            if (e is UnknownHostException || e.cause is UnknownHostException) {
                return Result.failure(Exception("Could not connect to Fitbit. Please check your internet connection and try again."))
            }
            // Response/decoder messages can contain authorization codes or token
            // fields. Keep them out of the connection toast, as well as logs.
            Result.failure(Exception("Couldn't complete your Fitbit connection. Please try connecting again."))
        }
    }

    override fun observeLinked(): kotlinx.coroutines.flow.Flow<Boolean> = kotlinx.coroutines.flow.callbackFlow {
        fun linked() = !encryptedPrefs.getString("fitbit_access_token", null).isNullOrBlank()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == "fitbit_access_token") trySend(linked())
        }
        encryptedPrefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(linked())
        awaitClose { encryptedPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override suspend fun getAccessToken(): String? {
        return encryptedPrefs.getString("fitbit_access_token", null)
    }

    override suspend fun refreshTokenOnAppStart() {
        PetuDiagnostics.event("fitbit.auth", "startup_refresh_check")
        val refreshToken = encryptedPrefs.getString("fitbit_refresh_token", null)
        if (refreshToken != null && encryptedPrefs.getLong("fitbit_expires_at", 0) <= System.currentTimeMillis() + 60_000) {
            PetuDiagnostics.event("fitbit.auth", "refresh_requested")
            tokenLock.withLock {
                if (encryptedPrefs.getLong("fitbit_expires_at", 0) <= System.currentTimeMillis() + 60_000) refreshAccessToken()
            }
        } else {
            PetuDiagnostics.event("fitbit.auth", "refresh_not_needed")
        }
    }

    override suspend fun logFood(entry: FitbitFoodLogEntry): Result<Long> {
        return try {
            // Fitbit expects an ISO Gregorian date with ASCII digits, regardless
            // of the phone's language/calendar. Keep the meal's local calendar day.
            val currentDate = Instant.ofEpochMilli(entry.timestampMillis)
                .atZone(ZoneId.systemDefault()).toLocalDate().toString()

            withAccessToken { accessToken ->
                val httpResponse: HttpResponse = httpClient.post("${FitbitConfig.API_URL}/1/user/-/foods/log.json") {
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
                }
                if (!httpResponse.status.isSuccess()) {
                    if (httpResponse.status == HttpStatusCode.Unauthorized) expireAccessToken()
                    PetuDiagnostics.status("fitbit.food", "create_failed", httpResponse.status.value)
                    if (httpResponse.status == HttpStatusCode.Gone) return@withAccessToken Result.failure(FitbitServiceRetiredException())
                    return@withAccessToken Result.failure(Exception("Failed to create Fitbit log: ${httpResponse.status}"))
                }
                val response: FitbitFoodLogResponse = httpResponse.body()

                if (response.foodLog != null) {
                    Result.success(response.foodLog.logId)
                } else if (!response.errors.isNullOrEmpty()) {
                    val error = response.errors.first()
                    Result.failure(Exception("Fitbit API Error: ${error.message} (Field: ${error.fieldName})"))
                } else {
                    Result.failure(Exception("Unknown error from Fitbit API."))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteFoodLog(foodLogId: Long): Result<Unit> {
        return try {
            withAccessToken { accessToken ->
                val response: HttpResponse =
                    httpClient.delete("${FitbitConfig.API_URL}/1/user/-/foods/log/${foodLogId}.json") {
                        header("Authorization", "Bearer $accessToken")
                    }

                if (response.status == HttpStatusCode.NoContent || response.status == HttpStatusCode.NotFound) {
                    Result.success(Unit)
                } else {
                    if (response.status == HttpStatusCode.Unauthorized) expireAccessToken()
                    PetuDiagnostics.status("fitbit.food", "delete_failed", response.status.value)
                    if (response.status == HttpStatusCode.Gone) return@withAccessToken Result.failure(FitbitServiceRetiredException())
                    Result.failure(Exception("Failed to delete Fitbit log: ${response.status}"))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            Result.failure(e)
        }
    }

    private fun saveTokens(tokenResponse: FitbitTokenResponse) {
        require(tokenResponse.expiresIn > 0) { "Fitbit returned an expired access token." }
        require(tokenResponse.accessToken.isNotBlank() && tokenResponse.refreshToken.isNotBlank() &&
            tokenResponse.userId.isNotBlank() && tokenResponse.tokenType.equals("Bearer", ignoreCase = true)) {
            "Fitbit returned incomplete credentials."
        }
        encryptedPrefs.edit {
            putString("fitbit_access_token", tokenResponse.accessToken)
                .putString("fitbit_refresh_token", tokenResponse.refreshToken)
                .putString("fitbit_user_id", tokenResponse.userId)
                .putLong("fitbit_expires_at", System.currentTimeMillis() + tokenResponse.expiresIn.toLong() * 1000)
        }
    }

    private fun clearTokens() {
        encryptedPrefs.edit {
            remove("fitbit_access_token")
            remove("fitbit_refresh_token")
            remove("fitbit_expires_at")
        }
    }

    /** Public client (PKCE) refresh - no client_secret / Basic auth header. */
    private suspend fun refreshAccessToken(): Result<Unit> {
        val refreshToken = encryptedPrefs.getString("fitbit_refresh_token", null)
            ?: return Result.failure(Exception("No refresh token available. Please reconnect Fitbit."))

        return try {
            val response = httpClient.post(FitbitConfig.OAUTH_ACCESS_REFRESH_TOKEN_URI) {
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(FormDataContent(Parameters.build {
                    append("client_id", BuildConfig.FITBIT_CLIENT_ID)
                    append("grant_type", "refresh_token")
                    append("refresh_token", refreshToken)
                }))
            }
            if (!response.status.isSuccess()) {
                PetuDiagnostics.status("fitbit.auth", "refresh_failed", response.status.value)
                if (response.status == HttpStatusCode.Gone) return Result.failure(FitbitServiceRetiredException())
                val rejectedGrant = "invalid_grant" in oauthErrorCodes(response)
                if (response.status == HttpStatusCode.Unauthorized || rejectedGrant) {
                    clearTokens()
                    return Result.failure(Exception("Your Fitbit session has expired. Please reconnect in settings."))
                }
                return Result.failure(Exception("Couldn't renew your Fitbit connection. Please try again."))
            }

            saveTokens(response.body())
            PetuDiagnostics.event("fitbit.auth", "refresh_succeeded")
            Result.success(Unit)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) {
            PetuDiagnostics.failure("fitbit", "operation_failed", e)
            PetuDiagnostics.failure("fitbit.auth", "refresh_failed", e)
            Result.failure(Exception("Couldn't renew your Fitbit connection. Please try again.", e))
        }
    }

    private suspend fun tokenExchangeFailure(response: HttpResponse): Exception {
        if (response.status == HttpStatusCode.Gone) return FitbitServiceRetiredException()
        val errors = oauthErrorCodes(response)
        val message = when {
            "invalid_grant" in errors -> "This Fitbit sign-in has expired or was already used. Please connect again."
            "invalid_client" in errors || "unauthorized_client" in errors -> "Fitbit couldn't verify this Petu build. Please update Petu or contact support."
            "access_denied" in errors -> "Fitbit access wasn't granted. Connect again to allow meal syncing."
            else -> when {
                response.status == HttpStatusCode.TooManyRequests -> "Fitbit is limiting connection requests. Please try again later."
                response.status.value >= 500 -> "Fitbit is temporarily unavailable. Please try again later."
                else -> "Couldn't complete your Fitbit connection. Please try connecting again."
            }
        }
        return Exception(message)
    }

    /** Inspect only the error identifier. Fitbit error messages can echo secrets. */
    private suspend fun oauthErrorCodes(response: HttpResponse): Set<String> = try {
        val body = Json.parseToJsonElement(response.bodyAsText()) as? JsonObject
        buildSet {
            (body?.get("error") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.let(::add)
            (body?.get("errors") as? JsonArray)?.forEach {
                ((it as? JsonObject)?.get("errorType") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.let(::add)
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptySet()
    }

    /** One authenticated attempt. An error is surfaced without replaying the API call. */
    private suspend fun <T> withAccessToken(apiCall: suspend (String) -> T): T {
        val accessToken = tokenLock.withLock {
            checkNotNull(getAccessToken()) { "Not authenticated with Fitbit." }
            if (encryptedPrefs.getLong("fitbit_expires_at", 0) <= System.currentTimeMillis() + 60_000) {
                refreshAccessToken().getOrThrow()
            }
            checkNotNull(getAccessToken()) { "Not authenticated with Fitbit." }
        }
        return try { apiCall(accessToken) }
        catch (error: ClientRequestException) {
            if (error.response.status == HttpStatusCode.Unauthorized) expireAccessToken()
            throw error
        }
    }

    private fun expireAccessToken() = encryptedPrefs.edit { putLong("fitbit_expires_at", 0) }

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
