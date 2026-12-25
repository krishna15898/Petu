package com.mrperfectlyfine.petu.ui.walkthrough

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalContext
import com.mrperfectlyfine.petu.ui.settings.AboutUsScreen
import com.mrperfectlyfine.petu.ui.settings.LegalDocument
import com.mrperfectlyfine.petu.ui.settings.LegalInfoScreen
import com.mrperfectlyfine.petu.ui.settings.sendPetuFeedback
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
import com.mrperfectlyfine.petu.core.designsystem.components.*
import com.mrperfectlyfine.petu.R
import com.mrperfectlyfine.petu.ui.profile.ProfileScreen

private const val WALKTHROUGH_PAGES = 7

private enum class FirstRunStep { Walkthrough, Profile, SpendTracking }

@Composable
fun WalkthroughScreen(
    onFinish: () -> Unit,
    onClose: () -> Unit,
    firstRun: Boolean = false,
    localModelSetup: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var document by rememberSaveable { mutableStateOf<LegalDocument?>(null) }
    if (showAbout || document != null) {
        fun closeInfo() { if (document != null) document = null else showAbout = false }
        Dialog(onDismissRequest = ::closeInfo, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val view = LocalView.current
            SideEffect { (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            } }
            Surface(Modifier.fillMaxSize()) {
                Box(Modifier.safeDrawingPadding()) {
                    document?.let { LegalInfoScreen(it, ::closeInfo) }
                        ?: AboutUsScreen(onNavigateBack = ::closeInfo, onOpenLegalInfo = { document = it })
                }
            }
        }
    }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    var displayedPage by rememberSaveable { mutableIntStateOf(page) }
    LaunchedEffect(page) {
        if (displayedPage != page) { scroll.scrollTo(0); displayedPage = page }
    }
    fun back() { if (page > 0) page-- else onClose() }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PetuTopBar(if (firstRun) "Welcome to Petu" else "App walkthrough", onNavigateBack = ::back)
        Text("${page + 1} of $WALKTHROUGH_PAGES", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when (page) {
                0 -> {
                    Text("Three spaces, one app", style = MaterialTheme.typography.headlineMedium)
                    Text("Keep track of meals, spends and periods in one place. Pick a mini-app from Home whenever you need it.")
                    WalkthroughScreenshot(R.drawable.walkthrough_home, IntRect(42, 895, 1038, 1240),
                        "Home → choose a mini-app", "Home screenshot showing Nutrition, Period and Spends buttons")
                    WalkthroughCard("Nutrition", "Log meals and review estimated calories and nutrients against your daily targets.")
                    WalkthroughCard("Spends", "Track transactions, organise categories and accounts, and split expenses with people.")
                    WalkthroughCard("Period", "Record periods and symptoms, see cycle estimates and optionally share with a partner.")
                }
                1 -> {
                    Text("Privacy comes first", style = MaterialTheme.typography.headlineMedium)
                    Text("Your records are stored on your device. Petu has no ads, usage analytics or server collecting your personal records.")
                    localModelSetup?.invoke()
                    WalkthroughCard("AI can stay on your phone", "Choose Local in AI Model Settings and download a model once. Local AI processes your input on your phone. Model speed and accuracy vary, so review its results.")
                    WalkthroughScreenshot(R.drawable.walkthrough_local_models, IntRect(42, 515, 1038, 1030),
                        "Settings → AI Model Settings", "AI Models screenshot showing the Local provider and model selector")
                    WalkthroughCard("Choose separately for each mini-app", "You can use an online model for Nutrition and a local model for Spends. Online models use your own API keys and send the input you analyse to that provider.")
                    WalkthroughCard("Optional connections are your choice", "Model downloads use internet. Nearby sharing sends chosen data directly to another approved device. Your backup destination and any speech-recognition service may also use cloud storage or processing. Foreign-currency spends look up exchange rates online using only the currency pair and date, even with local AI; amounts and notification text stay on-device for that lookup.")
                    PetuOutlinedPillButton("Read privacy policy", onClick = { document = LegalDocument.PRIVACY })
                }
                2 -> {
                    Text("Keep a safe backup", style = MaterialTheme.typography.headlineMedium)
                    Text("Petu does not keep a server copy of your records. Set up a password-encrypted backup from Backup & Restore and keep the password safe—you need it to restore the file.")
                    WalkthroughScreenshot(R.drawable.walkthrough_backup, IntRect(42, 1310, 1038, 1700),
                        "Settings → Backup & Restore", "Backup & Restore screenshot showing Export encrypted data and Import data")
                    WalkthroughCard("Keep it updated", "Choose a folder and password, then enable automatic backups. Saved changes request an updated backup. Check the backup status; a failed update keeps the previous file until a successful replacement.")
                    WalkthroughCard("Your file, your responsibility", "Store the file somewhere you can find again. Deleting it removes that recovery copy, but does not erase records still in Petu. If you uninstall, clear app data or lose your phone without a usable backup, those records cannot be recovered by us.")
                    WalkthroughCard("Restore deliberately", "Choose Import data and enter the file's password. Restoring replaces the app's saved dataset. Device-bound credentials and connections may need to be set up again.")
                }
                3 -> {
                    Text("The story behind Petu", style = MaterialTheme.typography.headlineMedium)
                    Text("Petu is a personal passion project. Read how it started, revisit this guide and help make it better.")
                    PetuPillButton("About Petu", onClick = { showAbout = true })
                    PetuOutlinedPillButton("Send feedback", onClick = { sendPetuFeedback(context) })
                    Text("Your email app opens a draft to feedback.petu@gmail.com with the app version. You choose what to include and when to send it; personal records and logs are not attached automatically.")
                    PetuOutlinedPillButton("Privacy policy", onClick = { document = LegalDocument.PRIVACY })
                    PetuOutlinedPillButton("Health information", onClick = { document = LegalDocument.HEALTH })
                    PetuOutlinedPillButton("Third-party notices", onClick = { document = LegalDocument.NOTICES })
                    Text("Find About Petu, App walkthrough and Send feedback at the bottom of Settings.")
                }
                4 -> {
                    Text("Nutrition: know what you eat", style = MaterialTheme.typography.headlineMedium)
                    WalkthroughCard("Add a meal", "Describe what you ate, use a photo with an image-capable model, or dictate a description with your phone's speech service. Speech recognition may use an online service. AI analysis can continue while you navigate elsewhere.")
                    WalkthroughCard("Review and adjust", "Check the estimated calories, carbs, protein and fats. Edit a meal yourself or ask AI to adjust it. Save favourite meals to reuse them quickly.")
                    WalkthroughCard("Follow your daily targets", "Open Daily Nutrition to browse dates and compare totals with your goals. Set targets manually or ask AI for a starting point. Nutrition estimates and AI targets are for reference, not medical advice.")
                    WalkthroughCard("Pick the right AI", "Choose Nutrition's model in AI Model Settings. Meal photos need a text-and-image model; a text-only model can still analyse descriptions. Online AI sends your selected meal input to its provider.")
                }
                5 -> {
                    Text("Spends: see where it goes", style = MaterialTheme.typography.headlineMedium)
                    WalkthroughCard("Start with a transaction", "Add an amount, title, category, account and date yourself. Or enable optional notification access and choose which apps Petu should track. Captured notifications can be reviewed even when they were not tracked.")
                    WalkthroughCard("Choose how messages are analysed", "Use a local Spends model to keep AI processing on your phone. An online Spends model can send tracked transaction text to its provider. Captured notification history keeps the last 30 days, including messages from deleted transactions. Saved transactions keep a separate copy of their source message.")
                    WalkthroughCard("Teach it your preferences", "Edit a captured spend and review a rule for similar messages, or open Analysis Rules and choose a message to build a rule from. You can turn off automatic rule suggestions and create rules whenever you want.")
                    WalkthroughCard("Understand your month", "Browse months, open the total for the category breakdown, search transactions, and keep notes or create accounts to organise your spending.")
                    WalkthroughCard("Split with people", "Save and approve each other in People & sharing, then choose people and their shares on a transaction. You can add or remove people and use a zero share. Pending shared changes sync when approved devices are nearby on the same Wi-Fi or over Bluetooth.")
                }
                else -> {
                    Text("Period: follow your cycle", style = MaterialTheme.typography.headlineMedium)
                    WalkthroughCard("Log from the calendar", "Tap today or an earlier date to log or edit a period, or add symptoms and notes. Browse months and use cycle or symptom history to review saved entries.")
                    WalkthroughCard("Read the colours", "The calendar distinguishes logged periods, estimated future periods, ovulation estimates, fertile windows and symptom days. Cycle and period-length settings can adjust your personal estimates.")
                    WalkthroughCard("A partner's calendar", "Invite one saved, approved person and wait for them to accept. Each of you separately chooses whether to share saved history. Switch between My calendar and Partner's calendar to see their shared dates and estimates. Their records are read-only and stay separate from yours.")
                    WalkthroughCard("Sharing stays in your control", "Sharing works over nearby Wi-Fi or Bluetooth. Turning sharing off removes the other person's received copy at the next connection. Ending a connection removes received partner history here immediately; removal from their offline device remains pending until it reaches them.")
                    WalkthroughCard("Estimates, not medical advice", "These dates are calendar estimates, not ovulation measurements. Do not use them as contraception. Petu is not a medical device; consult a qualified healthcare professional for advice.")
                }
            }
        }
        // Wrapping buttons stay usable with large fonts and narrow screens.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PetuOutlinedPillButton(text = if (page == 0) { if (firstRun) "Skip" else "Close" } else "Back",
                onClick = ::back)
            PetuPillButton(text = when { page < WALKTHROUGH_PAGES - 1 -> "Next"; firstRun -> "Finish walkthrough"; else -> "Done" },
                onClick = { if (page < WALKTHROUGH_PAGES - 1) page++ else onFinish() })
        }
    }
}

/** Real app screenshots with sample data, shown as focused excerpts rather than tiny full screens. */
@Composable
private fun WalkthroughScreenshot(@DrawableRes resource: Int, source: IntRect, caption: String, description: String) {
    val bitmap = ImageBitmap.imageResource(resource)
    Column(Modifier.fillMaxWidth().border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("App screenshot · illustration only", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Image(
            painter = BitmapPainter(bitmap, srcOffset = source.topLeft, srcSize = source.size),
            contentDescription = "$description. Screenshot preview, not interactive.",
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
fun WalkthroughOverlay(
    state: WalkthroughState,
    viewModel: WalkthroughViewModel,
    onOpenSpendsSettings: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(FirstRunStep.Walkthrough) }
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
                when {
                    !state.loaded || state.saving -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> when (step) {
                        FirstRunStep.Walkthrough -> WalkthroughScreen(
                            firstRun = true,
                            onFinish = { step = FirstRunStep.Profile },
                            onClose = viewModel::finish,
                            localModelSetup = { WalkthroughLocalModelSetup(state, viewModel) },
                        )
                        FirstRunStep.Profile -> ProfileScreen(
                            onNavigateBack = { step = FirstRunStep.SpendTracking },
                            firstRun = true,
                        )
                        FirstRunStep.SpendTracking -> SpendTrackingPrompt(
                            onSkip = viewModel::finish,
                            onSetUp = {
                                onOpenSpendsSettings()
                                viewModel.finish()
                            },
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun SpendTrackingPrompt(onSkip: () -> Unit, onSetUp: () -> Unit) {
    BackHandler(onBack = onSkip)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PetuTopBar("Spends setup", onNavigateBack = onSkip)
        Text("Track spends automatically?", style = MaterialTheme.typography.headlineMedium)
        Text("Spends can create entries from payment notifications, such as bank alerts and transaction texts.")
        Text("Turn on Notification access in Spends settings, then choose which apps can create spends under Tracked apps.")
        Text("You can also skip setup and add spends manually.")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PetuPillButton("Open Spends settings", onClick = onSetUp)
            PetuOutlinedPillButton("Not now", onClick = onSkip)
        }
    }
}
