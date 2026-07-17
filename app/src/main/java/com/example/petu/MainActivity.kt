package com.example.petu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.example.petu.core.ai.keys.ApiKeyStore
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.designsystem.theme.PetuTheme
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.data.preferences.Theme
import com.example.petu.ui.navigation.AppNavHost
import com.example.petu.ui.settings.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var fitbitAuthRepository: FitbitAuthRepository
    @Inject
    lateinit var apiKeyStore: ApiKeyStore
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Refresh the Fitbit token when the app starts
        lifecycleScope.launch {
            fitbitAuthRepository.refreshTokenOnAppStart()
        }

        // AI provider keys are baked into the build, not entered by the user - see
        // ApiKeyStore.seedFromBuild.
        apiKeyStore.seedFromBuild(ProviderId.GEMINI, BuildConfig.GEMINI_API_KEY)
        apiKeyStore.seedFromBuild(ProviderId.OPENAI, BuildConfig.OPENAI_API_KEY)

        setContent {
            val themeUiState by themeViewModel.state.collectAsState()
            val darkTheme = when (themeUiState.theme) {
                Theme.LIGHT -> false
                Theme.DARK -> true
                Theme.SYSTEM -> isSystemInDarkTheme()
            }
            PetuTheme(darkTheme = darkTheme) {
                AppNavHost()
            }
        }
    }
}