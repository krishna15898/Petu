package com.mrperfectlyfine.petu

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
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.petuInstallation
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuTheme
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingRuntime
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.ui.navigation.AppNavHost
import com.mrperfectlyfine.petu.ui.walkthrough.WalkthroughViewModel
import com.mrperfectlyfine.petu.ui.settings.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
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
        lifecycleScope.launch {
            actionFeedback.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
        }
        setContent {
            val theme by themeViewModel.state.collectAsStateWithLifecycle()
            PetuTheme(accentColor = theme.accentColor) {
                AppNavHost(
                    deepLinkIntent = pendingDeepLinkIntent,
                    onDeepLinkHandled = { pendingDeepLinkIntent = null },
                    walkthroughViewModel = walkthroughViewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        acceptDeepLink(intent)
    }

    private fun acceptDeepLink(intent: Intent?, consume: Boolean = true) {
        if (consume) {
            intent.asPetuDeepLink(petuInstallation.linkScheme)?.let { pendingDeepLinkIntent = it }
        }
        // AppNavHost owns deep-link dispatch. Keep the original Activity intent out of
        // Navigation's implicit handling, even when the incoming URL is rejected.
        setIntent(Intent(this, MainActivity::class.java))
    }
}

internal fun Intent?.asPetuDeepLink(linkScheme: String): Intent? {
    if (this?.action != Intent.ACTION_VIEW) return null
    val uri = data ?: return null
    val host = uri.host ?: return null
    if (uri.scheme != linkScheme || host.isEmpty() || uri.encodedAuthority != host) return null
    // Both editions share the in-app routes. Forward only the normalized URL.
    return Intent(Intent.ACTION_VIEW, uri.buildUpon().scheme(PetuDeepLinks.SCHEME).build())
}
