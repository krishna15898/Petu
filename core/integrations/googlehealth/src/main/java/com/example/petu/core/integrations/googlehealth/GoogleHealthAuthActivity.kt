package com.example.petu.core.integrations.googlehealth

import android.accounts.AccountManager
import android.accounts.Account
import android.os.Bundle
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
        if (result.resultCode != RESULT_OK || name.isNullOrBlank() || type != "com.google") finish()
        else { accountName = name; authorize() }
    }
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        waitingForResult = false
        if (result.resultCode != RESULT_OK || result.data == null) finish()
        else {
            try { complete(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data)) }
            catch (_: Exception) { fail() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                } catch (_: Exception) { fail() }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("account", accountName)
        outState.putBoolean("waiting", waitingForResult)
        super.onSaveInstanceState(outState)
    }

    private fun authorize() {
        val account = accountName ?: return fail()
        lifecycleScope.launch {
            try {
                val result = withTimeoutOrNull(30_000) { Identity.getAuthorizationClient(this@GoogleHealthAuthActivity).authorize(
                    AuthorizationRequest.builder()
                        .setAccount(Account(account, "com.google"))
                        .setRequestedScopes(GoogleHealthConfig.SCOPES.map(::Scope)).build(),
                ).await() } ?: return@launch fail()
                if (result.hasResolution()) {
                    val intent = result.pendingIntent ?: return@launch fail()
                    waitingForResult = true
                    consent.launch(IntentSenderRequest.Builder(intent).build())
                } else complete(result)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { fail() }
        }
    }

    private fun complete(result: AuthorizationResult) {
        val account = accountName ?: return fail()
        val token = result.accessToken ?: return fail()
        lifecycleScope.launch {
            val linked = repository.connect(account, token, result.grantedScopes.toSet())
            Toast.makeText(this@GoogleHealthAuthActivity,
                if (linked.isSuccess) "Google Health connected" else linked.exceptionOrNull()?.message ?: FAILURE,
                Toast.LENGTH_LONG,
            ).show()
            finish()
        }
    }

    private fun fail() {
        Toast.makeText(this, FAILURE, Toast.LENGTH_LONG).show()
        finish()
    }
    private companion object {
        const val FAILURE = "Couldn't connect Google Health. Check Google Play services and try again."
    }
}
