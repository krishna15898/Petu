package com.mrperfectlyfine.petu.core.integrations.googlehealth

/** Google Play services owns renewal. Petu never embeds a client secret or exports a grant. */
fun interface GoogleHealthTokenProvider {
    suspend fun token(accountName: String): String
    suspend fun invalidate(accessToken: String) = Unit
}
