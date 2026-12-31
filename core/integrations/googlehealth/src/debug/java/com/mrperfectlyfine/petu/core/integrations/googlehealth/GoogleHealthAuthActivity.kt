package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.accounts.AccountManager
import android.accounts.Account
import android.os.Bundle
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Native account selection and incremental Google authorization. No exported OAuth callback. */
@AndroidEntryPoint
class GoogleHealthAuthActivity : ComponentActivity() {
    @Inject lateinit var repository: GoogleHealthAuthRepository
    private var accountName: String? = null
    private var waitingForResult = false

    private val chooseAccount = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        waitingForResult = false
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        val type = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE)
        if (result.resultCode == RESULT_CANCELED) {
            PetuDiagnostics.event("google_health.auth", "account_picker_cancelled")
            finish()
        }
        else if (result.resultCode != RESULT_OK) fail("account_result")
        else if (name.isNullOrBlank() || type != "com.google") fail("account_result")
        else { accountName = name; authorize() }
    }
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        waitingForResult = false
        try {
            val authorization = googleHealthConsentResult(result.resultCode, result.data, Identity.getAuthorizationClient(this))
            if (authorization == null) {
                PetuDiagnostics.event("google_health.auth", "consent_cancelled")
                finish()
            } else complete(authorization)
        } catch (error: Exception) { fail("consent_result", error) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!GoogleHealthConfig.ENABLED) { finish(); return }
        accountName = savedInstanceState?.getString("account")
        waitingForResult = savedInstanceState?.getBoolean("waiting") == true
        if (!waitingForResult) {
            if (accountName != null) authorize()
            else {
                waitingForResult = true
                try {
                    chooseAccount.launch(AccountPicker.newChooseAccountIntent(
                        AccountPicker.AccountChooserOptions.Builder()
                            .setAllowableAccountsTypes(listOf("com.google"))
                            .setAlwaysShowAccountPicker(true)
                            .build(),
                    ))
                } catch (error: Exception) { fail("account_picker", error) }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("account", accountName)
        outState.putBoolean("waiting", waitingForResult)
        super.onSaveInstanceState(outState)
    }

    private fun authorize() {
        val account = accountName ?: return fail("missing_account")
        lifecycleScope.launch {
            try {
                val result = withTimeoutOrNull(30_000) { Identity.getAuthorizationClient(this@GoogleHealthAuthActivity).authorize(
                    AuthorizationRequest.builder()
                        .setAccount(Account(account, "com.google"))
                        .setRequestedScopes(GoogleHealthConfig.SCOPES.map(::Scope)).build(),
                ).await() } ?: return@launch fail("authorization", ApiException(Status(CommonStatusCodes.TIMEOUT)))
                if (result.hasResolution()) {
                    val intent = result.pendingIntent ?: return@launch fail("missing_consent")
                    waitingForResult = true
                    consent.launch(IntentSenderRequest.Builder(intent).build())
                } else complete(result)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { fail("authorization", error) }
        }
    }

    private fun complete(result: AuthorizationResult) {
        val account = accountName ?: return fail("missing_account")
        val token = result.accessToken?.takeIf { it.isNotBlank() } ?: return fail("missing_token")
        lifecycleScope.launch {
            val linked = repository.connect(account, token, result.grantedScopes.toSet())
            if (linked.isFailure) PetuDiagnostics.failure("google_health.auth", "identity_failed", linked.exceptionOrNull())
            Toast.makeText(this@GoogleHealthAuthActivity,
                if (linked.isSuccess) "Google Health connected"
                else (linked.exceptionOrNull() as? GoogleHealthException)?.message
                    ?: GoogleHealthAuthorizationFailure.from(null).message,
                Toast.LENGTH_LONG,
            ).show()
            finish()
        }
    }

    private fun fail(stage: String, error: Exception? = null) {
        val failure = GoogleHealthAuthorizationFailure.from(error)
        PetuDiagnostics.failure("google_health.auth", "$stage.${failure.code}", error)
        Toast.makeText(this, failure.message, Toast.LENGTH_LONG).show()
        finish()
    }
}
