package com.mrperfectlyfine.petu.core.integrations.googlehealth

import kotlinx.coroutines.flow.flowOf

/** No credential reads, token renewal or network access; existing bindings remain intact. */
class DisabledGoogleHealthAuthRepository : GoogleHealthAuthRepository {
    override val isSyncDisabled = true
    override fun observeLinked() = flowOf(false)
    override fun observeUserId() = flowOf<String?>(null)
    override suspend fun getAccessToken(): String? = null
    override suspend fun connect(accountName: String, accessToken: String, grantedScopes: Set<String>) = unavailable<Unit>()
    override suspend fun logFood(entry: GoogleHealthFoodLogEntry) = unavailable<String>()
    override suspend fun deleteFoodLog(foodLogName: String) = unavailable<Unit>()
    override suspend fun disconnect() = Unit

    private fun <T> unavailable(): Result<T> =
        Result.failure(GoogleHealthException("Google Health sync is unavailable in this version of Petu."))
}
