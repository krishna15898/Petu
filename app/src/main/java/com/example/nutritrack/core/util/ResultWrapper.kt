package com.example.nutritrack.core.util

sealed class ResultWrapper<out T, out E> {
    data class Success<out T>(val value: T) : ResultWrapper<T, Nothing>()
    data class Error<out E>(val error: E) : ResultWrapper<Nothing, E>()
}

// Example Usage:
// fun doSomething(): ResultWrapper<String, Exception> {
//     return try {
//         ResultWrapper.Success("Data fetched")
//     } catch (e: Exception) {
//         ResultWrapper.Error(e)
//     }
// }
