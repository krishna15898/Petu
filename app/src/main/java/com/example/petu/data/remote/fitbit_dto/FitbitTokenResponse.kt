package com.example.petu.data.remote.fitbit_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FitbitTokenResponse(
    @SerialName("access_token")
    val accessToken: String,

    @SerialName("expires_in")
    val expiresIn: Int,

    @SerialName("refresh_token")
    val refreshToken: String,

    val scope: String,

    @SerialName("token_type")
    val tokenType: String,

    @SerialName("user_id")
    val userId: String
)
