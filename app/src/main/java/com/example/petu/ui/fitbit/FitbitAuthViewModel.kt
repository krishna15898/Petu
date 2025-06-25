package com.example.petu.ui.fitbit

import androidx.lifecycle.ViewModel
import com.example.petu.domain.repository.FitbitAuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class FitbitAuthViewModel @Inject constructor(
    private val repository: FitbitAuthRepository
) : ViewModel() {

    // The function now returns the Result wrapper
    suspend fun exchangeCodeForToken(code: String): Result<Unit> {
        return repository.exchangeCodeForToken(code)
    }
}
