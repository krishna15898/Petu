package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.app.Activity
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes

internal fun googleHealthConsentResult(
    resultCode: Int,
    data: Intent?,
    client: AuthorizationClient,
): AuthorizationResult? {
    if (data == null) {
        if (resultCode == Activity.RESULT_CANCELED) return null
        error("Google returned no authorization result.")
    }
    // Google may return an error Intent alongside RESULT_CANCELED. Read its SDK
    // status before deciding this was an ordinary user cancellation.
    return try {
        client.getAuthorizationResultFromIntent(data).takeIf { resultCode == Activity.RESULT_OK }
    } catch (error: ApiException) {
        if (resultCode == Activity.RESULT_CANCELED && error.statusCode == CommonStatusCodes.CANCELED) null
        else throw error
    }
}
