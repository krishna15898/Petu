package com.mrperfectlyfine.petu.core.integrations.googlehealth

import kotlinx.coroutines.flow.Flow

interface GoogleHealthAuthRepository {
    /** A disabled release must not admit sync work even for previously linked meals. */
    val isSyncDisabled: Boolean get() = false
    /** Connection becomes visible only after scopes and the Health identity are verified. */
    suspend fun connect(accountName: String, accessToken: String, grantedScopes: Set<String>): Result<Unit>
    fun observeLinked(): Flow<Boolean>
    fun observeUserId(): Flow<String?>
    suspend fun getAccessToken(): String?
    suspend fun logFood(entry: GoogleHealthFoodLogEntry): Result<String>
    suspend fun deleteFoodLog(foodLogName: String): Result<Unit>
    suspend fun disconnect()
}
