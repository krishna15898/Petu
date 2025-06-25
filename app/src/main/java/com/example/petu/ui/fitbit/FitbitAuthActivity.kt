package com.example.petu.ui.fitbit

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.petu.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class FitbitAuthActivity : ComponentActivity() {

    private val viewModel: FitbitAuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent?.data
        if (data != null && data.scheme == "petuapp") {
            val code = data.getQueryParameter("code")
            if (code != null) {
                // Use a coroutine to handle the result of the token exchange
                lifecycleScope.launch {
                    val result = viewModel.exchangeCodeForToken(code)
                    if (result.isSuccess) {
                        Toast.makeText(applicationContext, "Fitbit connected successfully!", Toast.LENGTH_LONG).show()
                    } else {
                        val errorMessage = result.exceptionOrNull()?.message ?: "An unknown error occurred."
                        Toast.makeText(applicationContext, "Fitbit connection failed: $errorMessage", Toast.LENGTH_LONG).show()
                    }
                    // Navigate back to the main app screen regardless of success or failure
                    navigateToMainApp()
                }
            } else {
                val error = data.getQueryParameter("error_description") ?: data.getQueryParameter("error")
                Toast.makeText(applicationContext, "Fitbit authorization failed: $error", Toast.LENGTH_LONG).show()
                navigateToMainApp()
            }
        } else {
            // If the activity is started without the correct data, just finish.
            finish()
        }
    }

    private fun navigateToMainApp() {
        // Create an intent to bring MainActivity to the front
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
        // Finish this activity so it's removed from the back stack
        finish()
    }
}
