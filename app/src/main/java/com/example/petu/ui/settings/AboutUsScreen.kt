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
            PetuTopBar("About us", onNavigateBack)
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("A personal project, built for privacy", style = MaterialTheme.typography.titleLarge)
                    Text("Petu is a personal project created to protect privacy and help you keep control of your information. It brings nutrition, spending and period tracking together, with local AI available on your device.")
                    Text("Your records live on your device. Local AI processes your input there. If you choose an online AI model, the text or photos you analyze go to that provider. Automatic spend analysis can include transaction text from your tracked apps.")
                    Text("Captured notification history is kept for 30 days. Saved transactions and their source messages stay until you delete them. Google Health, sharing and backup destinations are optional connections you control.")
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
