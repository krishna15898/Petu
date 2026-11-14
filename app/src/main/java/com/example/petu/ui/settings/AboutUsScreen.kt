package com.example.petu.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.petu.BuildConfig
import com.example.petu.core.designsystem.components.*

internal const val FEEDBACK_EMAIL = "feedback.petu@gmail.com"

internal fun feedbackEmailIntent(address: String, version: String): Intent {
    require(address.isNotBlank() && '@' in address && address.none(Char::isWhitespace))
    return Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null))
        .putExtra(Intent.EXTRA_SUBJECT, "Petu feedback")
        .putExtra(Intent.EXTRA_TEXT, "Petu version: $version\n\n")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

internal fun sendPetuFeedback(context: Context) {
    try {
        context.startActivity(feedbackEmailIntent(FEEDBACK_EMAIL, BuildConfig.VERSION_NAME))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No email app found. Send feedback to $FEEDBACK_EMAIL.", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun AboutUsScreen(onNavigateBack: () -> Unit, onOpenLegalInfo: (LegalDocument) -> Unit = {}) {
    val context = LocalContext.current
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0), containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            PetuTopBar("About Petu", onNavigateBack)
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("The story behind Petu", style = MaterialTheme.typography.titleLarge)
                    ABOUT_PETU_STORY.forEach { paragraph -> Text(paragraph) }
                }
            }
            PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                LegalDocument.entries.forEachIndexed { index, document ->
                    PetuListRow(title = document.title, onClick = { onOpenLegalInfo(document) })
                    if (index != LegalDocument.entries.lastIndex) PetuListDivider()
                }
            }
            PetuPillButton(text = "Send feedback", onClick = { sendPetuFeedback(context) }, modifier = Modifier.fillMaxWidth())
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
        }
    }
}


private val ABOUT_PETU_STORY = listOf(
    "Around 2024 I quit my software job, was unemployed, and was having the time of my life! Great health, eating well, regular gym, time for my hobbies, etc. I was tracking the calories I was burning with Fitbit and thought of measuring the calories I was putting in too.",
    "AI was already huge at this point, so using a model to look at a meal image and estimate its calories was feasible. With some time on my hands, I cuck coded this app called Petu—a Hindi word for someone who loves to eat (see the belly in the logo)—to start tracking my calorie intake.",
    "Earlier, I used to track my expenses in another app. I gave it access to all my messages, and later it was bought by a big tech company :// I hate it when an app or service I use sells my data to advertisers and god knows who. Reports about Flo sharing sensitive reproductive-health data were especially upsetting. So I added expense tracking and period tracking too.",
    "I originally used an online AI model in Petu to track calories. Then I thought: why not use smaller local models that can run on phones, rather than sending my data to an AI company? And when tracking spends, categorising restaurants, subscriptions, rent and so on could also be done by AI.",
    "What better privacy guarantee than keeping the data and its processing on your own device? That's the idea behind the current Petu. Your records are stored on your phone, and local AI processes them there. I don't track your actions or collect usage analytics, and Petu has no ads. It's something you can use for free because why not—what do I have to lose, right?",
    "You decide which optional connections to use: internet to download a local model, online AI if you choose it, Google Health (which replaced the Fitbit integration), nearby sharing with approved people, and the backup destination you choose. Those choices can send data outside your phone; keeping local AI and leaving optional integrations off keeps the app's records and AI processing on-device. Petu has no server collecting your records.",
    "Foreign-currency spends also look up exchange rates online through Frankfurter, even with local AI. Only the currency pair and transaction date are sent for conversion, not the amount or notification text. Like other internet services, it receives connection information such as your IP address.",
    "I plan to open-source the code later, once I've cleaned up the Git repository and its history.",
    "I personally use an online model for calorie tracking because I'm comfortable sharing what I eat, and local models don't do a very good job at estimating calories TBH. But I don't want corporations getting my spends or ovulation-cycle data. That's why you can choose a local or online model individually for each mini-app. Period tracking itself doesn't use AI.",
    "Not stretching this too long: please share feedback and bugs with the Send feedback button in Settings, and I'll try my best to fix them right away! This is a passion project with no Petu server connection (also saves cloud costs lol), so code fixes need an app update :/",
    "Thanks for using Petu. I'll look forward to your feedback through email or on the Play Store. Stay safe online!",
)
