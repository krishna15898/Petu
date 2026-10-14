package com.example.petu.ui.walkthrough

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.*

@Composable
fun WalkthroughScreen(
    onFinish: () -> Unit,
    onClose: () -> Unit,
    firstRun: Boolean = false,
    saving: Boolean = false,
    error: String? = null,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    var displayedPage by rememberSaveable { mutableIntStateOf(page) }
    LaunchedEffect(page) {
        if (displayedPage != page) { scroll.scrollTo(0); displayedPage = page }
    }
    fun back() { if (page > 0) page-- else onClose() }
    BackHandler(enabled = !saving) { back() }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PetuTopBar(if (firstRun) "Welcome to Petu" else "App walkthrough", onNavigateBack = { if (!saving) back() })
        Text("${page + 1} of 3", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when (page) {
                0 -> {
                    Text("Your life, kept private", style = MaterialTheme.typography.headlineMedium)
                    Text("Petu is a personal project built to protect privacy. Your nutrition, spending and period records are stored on your phone.")
                    WalkthroughCard("Your backups, your choice", "Create password-encrypted backups in Backup & Restore. Choose where to keep them and keep the password safe—you need it to restore your data.")
                    WalkthroughCard("You control what is shared", "Online AI, Fitbit and sharing are optional. Notification access is optional too; you choose which apps can create spends automatically.")
                }
                1 -> {
                    Text("AI can stay on your phone", style = MaterialTheme.typography.headlineMedium)
                    Text("You can use Petu’s core tracking features without internet. In AI Model Settings, download a local model once, then select it to process supported AI requests on your phone, offline.")
                    WalkthroughCard("Choose the right model", "Local models vary in speed and accuracy. Most support text; choose a text-and-image model for meal photos. Check the results before relying on them.")
                    WalkthroughCard("When internet is needed", "Model downloads, online AI and Fitbit need internet. If you choose online AI, the text or photos you analyze are sent to that provider. Local AI keeps that processing on your device.")
                }
                else -> {
                    Text("Three spaces, one app", style = MaterialTheme.typography.headlineMedium)
                    WalkthroughCard("Nutrition", "Log meals, review nutrients and set daily targets. Describe a meal or use a photo with a compatible AI model.")
                    WalkthroughCard("Spends", "Record transactions and review your spending. With notification access, Petu can track transactions from the apps you select.")
                    WalkthroughCard("Period", "Log periods and symptoms, and view cycle estimates based on your logs.")
                    Text("Open any mini-app from Home. You can revisit this walkthrough in Settings → About us.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        // Wrapping buttons stay usable with large fonts and narrow screens.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PetuOutlinedPillButton(text = if (page == 0) { if (firstRun) "Skip" else "Close" } else "Back",
                onClick = ::back, enabled = !saving)
            PetuPillButton(text = when { saving -> "Saving…"; page < 2 -> "Next"; firstRun -> "Get started"; else -> "Done" },
                onClick = { if (page < 2) page++ else onFinish() }, enabled = !saving)
        }
    }
}

@Composable
private fun WalkthroughCard(title: String, body: String) {
    PetuOutlineCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The shell stays composed underneath so notification navigation/restoration is retained. */
@Composable
fun WalkthroughOverlay(state: WalkthroughState, onFinish: () -> Unit) {
    if (state.loaded && !state.showIntroduction) return
    Dialog(onDismissRequest = {}, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        dismissOnBackPress = false, dismissOnClickOutside = false,
    )) {
        val view = LocalView.current
        SideEffect {
            // Petu uses a light surface even when Android itself uses dark mode.
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(Modifier.safeDrawingPadding()) {
                if (state.loaded) WalkthroughScreen(firstRun = true,
                    onFinish = onFinish, onClose = onFinish, saving = state.saving, error = state.error)
                else CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}
