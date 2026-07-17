package com.example.petu.core.integrations.fitbit

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.edit
import androidx.core.net.toUri
import javax.inject.Inject

/**
 * Starts the Fitbit OAuth Authorization Code + PKCE flow in a Custom Tab.
 * The generated code_verifier is stashed so [FitbitAuthActivity] can retrieve it
 * once Fitbit redirects back with an authorization code.
 */
class FitbitConnectLauncher @Inject constructor(
    private val encryptedPrefs: SharedPreferences,
) {
    fun launch(context: Context) {
        if (BuildConfig.FITBIT_CLIENT_ID.isBlank() || BuildConfig.FITBIT_OAUTH_2_0_AUTH_URI.isBlank()) {
            Toast.makeText(
                context,
                "Fitbit isn't configured for this build. Ask the developer to set FITBIT_CLIENT_ID.",
                Toast.LENGTH_LONG,
            ).show()
            return
        }

        val codeVerifier = PkceGenerator.generateCodeVerifier()
        val codeChallenge = PkceGenerator.deriveCodeChallenge(codeVerifier)
        encryptedPrefs.edit { putString(CODE_VERIFIER_KEY, codeVerifier) }

        val scope = "nutrition profile"
        val authUrl = BuildConfig.FITBIT_OAUTH_2_0_AUTH_URI +
            "?response_type=code" +
            "&client_id=${BuildConfig.FITBIT_CLIENT_ID}" +
            "&scope=${scope.replace(" ", "%20")}" +
            "&redirect_uri=${FitbitAuthRepositoryImpl.REDIRECT_URI}" +
            "&code_challenge=$codeChallenge" +
            "&code_challenge_method=S256" +
            "&expires_in=604800"
        val uri = authUrl.toUri()

        try {
            CustomTabsIntent.Builder().build().launchUrl(context, uri)
        } catch (e: ActivityNotFoundException) {
            try {
                val viewIntent = Intent(Intent.ACTION_VIEW, uri)
                if (context !is android.app.Activity) {
                    viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(
                    context,
                    "No browser found to connect Fitbit. Please install a browser and try again.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    companion object {
        internal const val CODE_VERIFIER_KEY = "fitbit_pkce_code_verifier"
    }
}
