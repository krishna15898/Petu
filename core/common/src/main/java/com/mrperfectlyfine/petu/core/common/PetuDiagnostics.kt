package com.mrperfectlyfine.petu.core.common

import android.util.Log

/**
 * Privacy-safe local diagnostics. Callers can log only stable identifiers, numeric
 * statuses, and Throwable class names; there is intentionally no arbitrary payload
 * string that could leak notification text, API bodies, tokens, or health data.
 */
object PetuDiagnostics {
    private const val TAG = "Petu"

    fun event(component: String, event: String) {
        Log.d(TAG, format(component, event))
    }

    fun status(component: String, event: String, status: Int) {
        Log.d(TAG, "${format(component, event)}|status=$status")
    }

    fun failure(component: String, event: String, cause: Throwable? = null) {
        val type = cause?.javaClass?.simpleName?.takeIf { it.isNotBlank() } ?: "Unknown"
        Log.w(TAG, "${format(component, event)}|errorType=$type")
    }

    private fun format(component: String, event: String): String {
        require(SAFE_ID.matches(component)) { "Unsafe diagnostics component id." }
        require(SAFE_ID.matches(event)) { "Unsafe diagnostics event id." }
        return "$component|$event"
    }

    private val SAFE_ID = Regex("[A-Za-z0-9_.-]{1,64}")
}
