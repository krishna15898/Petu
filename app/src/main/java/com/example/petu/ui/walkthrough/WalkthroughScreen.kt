package com.example.petu.ui.walkthrough

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.*
import com.example.petu.R

private const val WALKTHROUGH_PAGES = 4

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
        Text("${page + 1} of $WALKTHROUGH_PAGES", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when (page) {
                0 -> {
                    Text("Your life, kept private", style = MaterialTheme.typography.headlineMedium)
                    Text("Petu is a personal project built for privacy. Your nutrition, spending and period records stay on your phone.")
                    WalkthroughScreenshot(R.drawable.walkthrough_backup, IntRect(42, 1310, 1038, 1700),
                        "Settings → Backup & Restore", "Backup & Restore screenshot showing Export encrypted data and Import data")
                    WalkthroughCard("Your backups, your choice", "Save password-encrypted backups wherever you choose. Keep the password safe—you need it to restore your data.")
                    WalkthroughCard("You control what is shared", "Online AI, Fitbit, sharing and notification access are optional.")
                }
                1 -> {
                    Text("AI can stay on your phone", style = MaterialTheme.typography.headlineMedium)
                    Text("Core tracking works offline. Choose Local in AI Model Settings, download a model once, then select it for on-device AI.")
                    WalkthroughScreenshot(R.drawable.walkthrough_local_models, IntRect(42, 1290, 1038, 1845),
                        "Settings → AI Model Settings → Local", "AI Models screenshot showing a local model and its download button on the right")
                    WalkthroughCard("Choose the right model", "Most local models support text. Choose a text-and-image model for meal photos. Speed and accuracy vary; check the results.")
                    WalkthroughCard("When internet is needed", "Downloads, online AI and Fitbit need internet. Online AI sends the text or photos you analyze to your selected provider.")
                }
                2 -> {
                    Text("Three spaces, one app", style = MaterialTheme.typography.headlineMedium)
                    WalkthroughScreenshot(R.drawable.walkthrough_home, IntRect(42, 895, 1038, 1240),
                        "Home → choose a mini-app", "Home screenshot showing Nutrition, Period and Spends buttons")
                    WalkthroughCard("Nutrition", "Log meals, review nutrients and set daily targets.")
                    WalkthroughCard("Spends", "Track spending manually or from notifications of apps you choose.")
                    WalkthroughCard("Period", "Log periods and symptoms, and see cycle estimates.")
                }
                else -> {
                    Text("Help make Petu better", style = MaterialTheme.typography.headlineMedium)
                    Text("Found a bug or have an idea? Send feedback from the bottom of Settings.")
                    WalkthroughScreenshot(R.drawable.walkthrough_feedback, IntRect(42, 370, 1038, 1100),
                        "Settings → About us → Send feedback", "About us screenshot showing About Petu, App walkthrough and Send feedback")
                    Text("Your email app opens a draft to feedback.petu@gmail.com. You choose what to include and when to send it.")
                    Text("Revisit this guide anytime from App walkthrough in the same section.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        // Wrapping buttons stay usable with large fonts and narrow screens.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PetuOutlinedPillButton(text = if (page == 0) { if (firstRun) "Skip" else "Close" } else "Back",
                onClick = ::back, enabled = !saving)
            PetuPillButton(text = when { saving -> "Saving…"; page < WALKTHROUGH_PAGES - 1 -> "Next"; firstRun -> "Get started"; else -> "Done" },
                onClick = { if (page < WALKTHROUGH_PAGES - 1) page++ else onFinish() }, enabled = !saving)
        }
    }
}

/** Real app screenshots with sample data, shown as focused excerpts rather than tiny full screens. */
@Composable
private fun WalkthroughScreenshot(@DrawableRes resource: Int, source: IntRect, caption: String, description: String) {
    val bitmap = ImageBitmap.imageResource(resource)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(
            painter = BitmapPainter(bitmap, srcOffset = source.topLeft, srcSize = source.size),
            contentDescription = description,
            modifier = Modifier.fillMaxWidth().aspectRatio(source.width.toFloat() / source.height)
                .clip(MaterialTheme.shapes.medium),
        )
        Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
