package com.example.petu.core.integrations.fitbit

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class FitbitAuthViewModel @Inject constructor(
    private val repository: FitbitAuthRepository,
    private val encryptedPrefs: SharedPreferences,
) : ViewModel() {

    suspend fun exchangeCodeForToken(code: String): Result<Unit> {
        val codeVerifier = encryptedPrefs.getString(FitbitConnectLauncher.CODE_VERIFIER_KEY, null)
            ?: return Result.failure(Exception("Missing PKCE code verifier. Please reconnect Fitbit."))
        encryptedPrefs.edit { remove(FitbitConnectLauncher.CODE_VERIFIER_KEY) }
        return repository.exchangeCodeForToken(code, codeVerifier)
    }
}
