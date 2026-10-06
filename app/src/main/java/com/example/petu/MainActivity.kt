package com.example.petu

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.os.Bundle
import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.petu.core.common.notification.NotificationNavigation
import com.example.petu.ui.navigation.NotificationRequest
import androidx.lifecycle.lifecycleScope
import com.example.petu.core.ai.keys.ApiKeyStore
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.designsystem.theme.PetuTheme
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.miniapp.MiniAppRegistry
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.ui.navigation.AppNavHost
import com.example.petu.ui.settings.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var fitbitAuthRepository: FitbitAuthRepository
    @Inject lateinit var apiKeyStore: ApiKeyStore
    @Inject lateinit var actionFeedback: ActionFeedback
    @Inject lateinit var miniAppRegistry: MiniAppRegistry
    private val themeViewModel: ThemeViewModel by viewModels()
    private var notificationRequest by mutableStateOf<NotificationRequest?>(null)

    private fun receiveNotification(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        val destination = NotificationNavigation.parse(intent.dataString) ?: return
        notificationRequest = NotificationRequest(destination)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveNotification(intent)
    }

    override fun onStart() {
        super.onStart()
        miniAppRegistry.apps.forEach { it.onAppForegroundChanged(true) }
    }

    override fun onStop() {
        miniAppRegistry.apps.forEach { it.onAppForegroundChanged(false) }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receiveNotification(intent)
        enableEdgeToEdge()
        lifecycleScope.launch { fitbitAuthRepository.refreshTokenOnAppStart() }
        lifecycleScope.launch {
            actionFeedback.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
        }
        // Intentionally unchanged in this PR per owner decision.
        apiKeyStore.seedFromBuild(ProviderId.GEMINI, BuildConfig.GEMINI_API_KEY)
        apiKeyStore.seedFromBuild(ProviderId.OPENAI, BuildConfig.OPENAI_API_KEY)
        setContent {
            val theme by themeViewModel.state.collectAsStateWithLifecycle()
            PetuTheme(accentColor = theme.accentColor) {
                AppNavHost(
                    notificationRequest = notificationRequest,
                    onNotificationHandled = {
                        notificationRequest = null
                        setIntent(Intent(intent).setData(null))
                    },
                )
            }
        }
    }
}
