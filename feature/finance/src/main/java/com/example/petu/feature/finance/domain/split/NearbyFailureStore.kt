package com.example.petu.feature.finance.domain.split

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local failure gates, deliberately excluded from portable backups. */
@Singleton
class NearbyFailureStore @Inject constructor(
    @param:ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("finance_nearby_failures", Context.MODE_PRIVATE)
    val sessionFailed: Boolean get() = prefs.getBoolean("session_failed", false)
    val failedServiceCount: Int get() = prefs.getStringSet("failed_services", emptySet()).orEmpty().size
    fun canProbe(serviceName: String): Boolean = serviceName !in prefs.getStringSet("failed_services", emptySet()).orEmpty()

    @Synchronized
    fun markSessionFailed() {
        check(prefs.edit().putBoolean("session_failed", true).commit()) { "Couldn't save nearby failure state." }
    }

    @Synchronized
    fun markServiceFailed(serviceName: String) {
        val failed = prefs.getStringSet("failed_services", emptySet()).orEmpty() + serviceName
        check(prefs.edit().putStringSet("failed_services", failed).commit()) { "Couldn't save nearby failure state." }
    }

    /** No startup, Wi-Fi change, new work or periodic worker may call this. */
    @Synchronized
    fun clearForExplicitRetry() {
        check(prefs.edit().clear().commit()) { "Couldn't reset nearby failure state." }
    }
}
