package com.mrperfectlyfine.petu.core.sharing.domain

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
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

    val bluetoothSessionFailed: Boolean get() = prefs.getBoolean("bluetooth_session_failed", false)
    private val failedProbes get() = prefs.getStringSet("bluetooth_probes", emptySet()).orEmpty()
    val bluetoothProbeFailed: Boolean get() = failedProbes.isNotEmpty()

    // This token only suppresses repeated probes. Never use it as a People identity.
    private fun probeToken(salt: String, address: String, port: Int): String =
        Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest("$salt|$address|$port".toByteArray()),
        )

    @Synchronized
    fun canProbeBluetooth(address: String, port: Int): Boolean {
        val salt = prefs.getString("bluetooth_salt", null) ?: return true
        return probeToken(salt, address, port) !in failedProbes
    }

    @Synchronized
    fun markBluetoothProbeFailed(address: String, port: Int) {
        val salt = prefs.getString("bluetooth_salt", null) ?: UUID.randomUUID().toString()
        val probes = failedProbes + probeToken(salt, address, port)
        // Bound storage under a flood. Do not evict a failure and silently retry it.
        if (probes.size > 64) {
            markBluetoothSessionFailed()
            return
        }
        check(prefs.edit().putString("bluetooth_salt", salt).putStringSet("bluetooth_probes", probes).commit()) {
            "Couldn't save Bluetooth search state."
        }
    }

    @Synchronized
    fun markBluetoothSessionFailed() {
        check(prefs.edit().putBoolean("bluetooth_session_failed", true).commit()) {
            "Couldn't save Bluetooth session state."
        }
    }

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
