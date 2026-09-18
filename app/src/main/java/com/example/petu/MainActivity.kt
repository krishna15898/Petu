package com.example.petu

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.example.petu.core.ai.keys.ApiKeyStore
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.designsystem.theme.PetuTheme
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.feature.finance.domain.nearby.NearbySplitDiscovery
import com.example.petu.ui.navigation.AppNavHost
import com.example.petu.core.ui.feedback.ActionFeedback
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
    @Inject
    lateinit var actionFeedback: ActionFeedback
    @Inject
    lateinit var nearbySplitDiscovery: NearbySplitDiscovery
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        nearbySplitDiscovery.start()
    }

    override fun onStop() {
        nearbySplitDiscovery.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Refresh the Fitbit token when the app starts
        lifecycleScope.launch {
            fitbitAuthRepository.refreshTokenOnAppStart()
        }

        lifecycleScope.launch {
            actionFeedback.messages.collect { message ->
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
        }

        // AI provider keys are baked into the build, not entered by the user - see
        // ApiKeyStore.seedFromBuild.
        apiKeyStore.seedFromBuild(ProviderId.GEMINI, BuildConfig.GEMINI_API_KEY)
        apiKeyStore.seedFromBuild(ProviderId.OPENAI, BuildConfig.OPENAI_API_KEY)

        setContent {
            val themeUiState by themeViewModel.state.collectAsState()
            PetuTheme(accentColor = themeUiState.accentColor) {
                AppNavHost()
            }
        }
    }
}