package com.mrperfectlyfine.petu.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

@Composable
internal fun ApiKeyHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("API key help") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Create a key in your provider's dashboard, paste it into the matching field and tap Save keys. Then choose that provider and model for your mini app in AI Models.")
                HelpLink("Create Gemini key", "https://aistudio.google.com/apikey")
                HelpLink("Create OpenAI key", "https://platform.openai.com/api-keys")
                HelpLink("Create Claude key", "https://platform.claude.com/settings/keys")
                Text("API billing is separate from chat subscriptions. Restricted OpenAI keys need Responses read and write permissions.")
                Text("Optional OpenAI data sharing", style = MaterialTheme.typography.titleSmall)
                Text("Eligible accounts may receive up to 250,000 daily tokens on selected models. Check your offer: limits and models can change. A positive API balance is required; requests beyond the allowance can be billed.")
                Text("As organization owner, open Data controls → Sharing. Enable Share inputs and outputs for your Petu project, then use a key from that project. Confirm enrollment and usage on OpenAI.")
                Text("Opting in lets OpenAI use those requests and responses, including meal photos or transaction text, to improve models. You can opt out there. Local AI is unaffected. Petu never enables sharing for you.")
                HelpLink("OpenAI data controls", "https://platform.openai.com/settings/organization/data-controls/sharing")
                HelpLink("Eligibility, models and privacy", "https://help.openai.com/en/articles/10306912-sharing-feedback-evaluation-and-fine-tuning-data-and-api-inputs-and-outputs-with-openai")
                HelpLink("OpenAI usage", "https://platform.openai.com/usage")
            }
        },
        confirmButton = { PetuActionButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun HelpLink(label: String, url: String) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    PetuActionButton(onClick = {
        runCatching { uriHandler.openUri(url) }.onFailure {
            Toast.makeText(context, "Couldn't open the link. Please try a browser.", Toast.LENGTH_SHORT).show()
        }
    }) { Text(label) }
}
