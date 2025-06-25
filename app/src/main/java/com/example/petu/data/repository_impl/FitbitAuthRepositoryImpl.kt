package com.example.petu.data.repository_impl

import android.content.SharedPreferences
import android.util.Base64
import com.example.petu.BuildConfig
import com.example.petu.core.di.FitbitClient
import com.example.petu.data.remote.fitbit_dto.FitbitTokenResponse
import com.example.petu.domain.repository.FitbitAuthRepository
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.http.*
import java.net.UnknownHostException
import javax.inject.Inject
import androidx.core.content.edit

class FitbitAuthRepositoryImpl @Inject constructor(
    @FitbitClient private val httpClient: HttpClient,
    private val encryptedPrefs: SharedPreferences
) : FitbitAuthRepository {

    private val tokenUrl = "https://api.fitbit.com/oauth2/token"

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

    override suspend fun logFood(calories: Int, foodName: String): Result<Unit> {
        return Result.failure(NotImplementedError("Food logging not yet implemented."))
    }

    private fun saveTokens(tokenResponse: FitbitTokenResponse) {
        encryptedPrefs.edit {
            putString("fitbit_access_token", tokenResponse.accessToken)
                .putString("fitbit_refresh_token", tokenResponse.refreshToken)
                .putString("fitbit_user_id", tokenResponse.userId)
        }
    }
}
