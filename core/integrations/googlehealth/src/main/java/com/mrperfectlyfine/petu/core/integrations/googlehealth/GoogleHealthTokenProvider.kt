package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Google Play services owns renewal. Petu never embeds a client secret or exports a grant. */
fun interface GoogleHealthTokenProvider {
    suspend fun token(accountName: String): String
    suspend fun invalidate(accessToken: String) = Unit
}

class NativeGoogleHealthTokenProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : GoogleHealthTokenProvider {
    override suspend fun invalidate(accessToken: String) {
        withTimeoutOrNull(10_000) {
            Identity.getAuthorizationClient(context).clearToken(
                ClearTokenRequest.builder().setToken(accessToken).build(),
            ).await()
        }
    }

    override suspend fun token(accountName: String): String {
        val result = withTimeoutOrNull(30_000) { Identity.getAuthorizationClient(context).authorize(
            AuthorizationRequest.builder()
                .setAccount(Account(accountName, "com.google"))
                .setRequestedScopes(GoogleHealthConfig.SCOPES.map(::Scope))
                .build(),
        ).await() } ?: throw HealthReconnectRequired()
        // Workers may renew an existing grant, but must never launch consent UI or switch accounts.
        if (result.hasResolution() || !result.grantedScopes.containsAll(GoogleHealthConfig.SCOPES))
            throw HealthReconnectRequired()
        return result.accessToken?.takeIf { it.isNotBlank() } ?: throw HealthReconnectRequired()
    }
}
