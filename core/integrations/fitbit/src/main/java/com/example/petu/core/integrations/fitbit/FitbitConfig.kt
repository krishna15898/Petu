package com.example.petu.core.integrations.fitbit

/** Fitbit's OAuth2/API endpoints - public, stable URLs, not secrets, so they're checked
 * into source rather than sourced from local.properties/BuildConfig like FITBIT_CLIENT_ID. */
internal object FitbitConfig {
    const val OAUTH_AUTH_URI = "https://www.fitbit.com/oauth2/authorize"
    const val OAUTH_ACCESS_REFRESH_TOKEN_URI = "https://api.fitbit.com/oauth2/token"
    const val API_URL = "https://api.fitbit.com"
}
