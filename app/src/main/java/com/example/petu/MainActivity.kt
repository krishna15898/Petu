package com.example.petu

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.petu.core.ai.keys.ApiKeyStore
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.common.LocalDateSource
import com.example.petu.core.designsystem.theme.PetuTheme
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.miniapp.MiniAppRegistry
import com.example.petu.core.miniapp.PetuDeepLinks
import com.example.petu.core.sharing.domain.NearbySharingRuntime
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.ui.navigation.AppNavHost
import com.example.petu.ui.walkthrough.WalkthroughOverlay
import com.example.petu.ui.walkthrough.WalkthroughViewModel
import com.example.petu.ui.settings.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var fitbitAuthRepository: Provider<FitbitAuthRepository>
    @Inject lateinit var apiKeyStore: ApiKeyStore
    @Inject lateinit var actionFeedback: ActionFeedback
    @Inject lateinit var miniAppRegistry: MiniAppRegistry
    @Inject lateinit var nearbySharingRuntime: NearbySharingRuntime
    @Inject lateinit var localDateSource: LocalDateSource
    private val walkthroughViewModel: WalkthroughViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()
    private var pendingDeepLinkIntent by mutableStateOf<Intent?>(null)

    override fun onStart() {
        super.onStart()
        localDateSource.refresh()
        miniAppRegistry.apps.forEach { it.onAppForegroundChanged(true) }
        nearbySharingRuntime.onAppForegroundChanged(true)
    }

    override fun onStop() {
        nearbySharingRuntime.onAppForegroundChanged(false)
        miniAppRegistry.apps.forEach { it.onAppForegroundChanged(false) }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android may restore the original notification Intent after process death.
        // The restored navigation state already owns that entry and its drafts.
        acceptDeepLink(intent, consume = savedInstanceState == null)
        enableEdgeToEdge()
        lifecycleScope.launch(Dispatchers.IO) { fitbitAuthRepository.get().refreshTokenOnAppStart() }
        lifecycleScope.launch {
            actionFeedback.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
        }
        // Owner-produced builds seed all three API providers; per-device overrides win.
        apiKeyStore.seedFromBuild(ProviderId.GEMINI, BuildConfig.GEMINI_API_KEY)
        apiKeyStore.seedFromBuild(ProviderId.OPENAI, BuildConfig.OPENAI_API_KEY)
        apiKeyStore.seedFromBuild(ProviderId.ANTHROPIC, BuildConfig.CLAUDE_API_KEY)
        setContent {
            val theme by themeViewModel.state.collectAsStateWithLifecycle()
            PetuTheme(accentColor = theme.accentColor) {
                AppNavHost(
                    deepLinkIntent = pendingDeepLinkIntent,
                    onDeepLinkHandled = { pendingDeepLinkIntent = null },
                )
                val walkthrough by walkthroughViewModel.state.collectAsStateWithLifecycle()
                WalkthroughOverlay(walkthrough, onFinish = walkthroughViewModel::finish)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        acceptDeepLink(intent)
    }

    private fun acceptDeepLink(intent: Intent?, consume: Boolean = true) {
        if (intent?.action != Intent.ACTION_VIEW || intent.data?.scheme != PetuDeepLinks.SCHEME) return
        if (consume) pendingDeepLinkIntent = Intent(intent)
        // Prevent Navigation from also auto-consuming Activity.intent; AppNavHost owns
        // both cold-start and singleTop notification navigation in one place.
        setIntent(Intent(this, MainActivity::class.java))
    }
}
