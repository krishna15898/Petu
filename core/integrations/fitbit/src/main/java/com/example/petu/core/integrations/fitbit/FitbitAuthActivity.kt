package com.example.petu.core.integrations.fitbit

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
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
                lifecycleScope.launch {
                    val result = viewModel.exchangeCodeForToken(code)
                    if (result.isSuccess) {
                        Toast.makeText(applicationContext, "Fitbit connected successfully!", Toast.LENGTH_LONG).show()
                    } else {
                        val errorMessage = result.exceptionOrNull()?.message ?: "An unknown error occurred."
                        Toast.makeText(applicationContext, "Fitbit connection failed: $errorMessage", Toast.LENGTH_LONG).show()
                    }
                    navigateToMainApp()
                }
            } else {
                val error = data.getQueryParameter("error_description") ?: data.getQueryParameter("error")
                Toast.makeText(applicationContext, "Fitbit authorization failed: $error", Toast.LENGTH_LONG).show()
                navigateToMainApp()
            }
        } else {
            finish()
        }
    }

    private fun navigateToMainApp() {
        // This module has no knowledge of :app's MainActivity, so resolve the host app's
        // launcher activity by package name instead of a direct class reference.
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (intent != null) {
            startActivity(intent)
        }
        finish()
    }
}
