package com.example.nutritrack.ui.common

/**
 * A generic sealed class/interface to represent UI states (e.g., Loading, Success, Error).
 * You can customize this based on your app's needs.
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String? = null, val throwable: Throwable? = null) : UiState<Nothing>
}
