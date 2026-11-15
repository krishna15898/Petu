package com.mrperfectlyfine.petu.core.integrations.googlehealth

object GoogleHealthConfig {
    // Deferred for the first public release. Re-enable only after production review.
    const val ENABLED = false
    const val API_URL = "https://health.googleapis.com/v4"
    const val NUTRITION_READ = "https://www.googleapis.com/auth/googlehealth.nutrition.readonly"
    const val NUTRITION_WRITE = "https://www.googleapis.com/auth/googlehealth.nutrition.writeonly"
    val SCOPES = setOf(NUTRITION_READ, NUTRITION_WRITE)
    const val PERMISSIONS_URL = "https://myaccount.google.com/connections"
}

/** Only server-returned nutrition resources are accepted. Legacy numeric IDs are never converted. */
object HealthFoodResource {
    private val pattern = Regex("users/([A-Za-z0-9-]{1,63})/dataTypes/nutrition-log/dataPoints/([A-Za-z0-9._~-]{1,512})")
    fun owner(name: String): String = requireNotNull(pattern.matchEntire(name)) {
        "Invalid Google Health meal reference."
    }.groupValues[1].also { require(it != "me") { "Google Health returned an unbound meal reference." } }
}

open class GoogleHealthException(message: String) : Exception(message)
class HealthReconnectRequired : GoogleHealthException("Reconnect Google Health in Settings to allow meal syncing.")
/** An accepted/ambiguous write must never be replayed as another create. */
class HealthWriteUnconfirmed(val operationName: String? = null) : GoogleHealthException(
    "Google Health hasn't confirmed the change. Check your food log before trying again.",
)
