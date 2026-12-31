package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.content.ActivityNotFoundException
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes

/** Safe diagnostics: Google's exception message can contain account or grant details. */
internal data class GoogleHealthAuthorizationFailure(val code: String, val message: String) {
    companion object {
        fun from(error: Exception?): GoogleHealthAuthorizationFailure {
            val status = (error as? ApiException)?.statusCode
            val message = when {
                status == CommonStatusCodes.DEVELOPER_ERROR ->
                    "Google Health sign-in isn't configured for this version of Petu. Contact support."
                status == CommonStatusCodes.NETWORK_ERROR ->
                    "Couldn't reach Google. Check your internet connection, then try connecting Google Health again."
                status == CommonStatusCodes.SIGN_IN_REQUIRED ->
                    "Sign in to your Google account on this phone, then connect Google Health again."
                status == CommonStatusCodes.TIMEOUT ->
                    "Google Health sign-in timed out. Try connecting again."
                error is ActivityNotFoundException ->
                    "Google Play services isn't available for sign-in on this phone. Install or update it, then try again."
                else -> "Couldn't authorize Google Health. Try connecting again; if it keeps failing, contact support."
            }
            val code = when {
                status != null -> "GH_AUTH_$status"
                error is ActivityNotFoundException -> "GH_AUTH_SERVICES_MISSING"
                else -> "GH_AUTH_UNKNOWN"
            }
            return GoogleHealthAuthorizationFailure(code, "$message ($code)")
        }
    }
}
