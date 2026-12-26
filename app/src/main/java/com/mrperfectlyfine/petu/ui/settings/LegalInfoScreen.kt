package com.mrperfectlyfine.petu.ui.settings

import android.widget.Toast
import androidx.annotation.Keep
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException

@Serializable
@Keep // Navigation resolves enum route arguments using their fully qualified class name.
enum class LegalDocument(val title: String, val asset: String) {
    PRIVACY("Privacy policy", "privacy.txt"),
    HEALTH("Health information", "health.txt"),
    NOTICES("Third-party notices", "third_party_notices.txt"),
    PETU_LICENSE("Petu source license", "petu_license.txt"),
}

@Composable
fun LegalInfoScreen(document: LegalDocument, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val paragraphs by produceState<List<String>?>(null, document) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open("legal/${document.asset}").bufferedReader().use { it.readText() }
                    .split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
            } catch (_: IOException) {
                listOf("Couldn't open this document. Please contact $FEEDBACK_EMAIL.")
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PetuTopBar(document.title, onNavigateBack)
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 14.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (paragraphs == null) item { Text("Loading…") }
                items(paragraphs.orEmpty()) { LegalParagraph(it) }
            }
        }
    }
}

@Composable
private fun LegalParagraph(text: String) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.primary
    val content = remember(text, color, uriHandler, context) {
        buildAnnotatedString {
            var offset = 0
            Regex("https://[^\\s)<>]+").findAll(text).forEach { match ->
                append(text.substring(offset, match.range.first))
                withLink(LinkAnnotation.Url(match.value, TextLinkStyles(SpanStyle(color = color))) {
                    runCatching { uriHandler.openUri(match.value) }.onFailure {
                        Toast.makeText(context, "Couldn't open the link. Please try a browser.", Toast.LENGTH_SHORT).show()
                    }
                }) { append(match.value) }
                offset = match.range.last + 1
            }
            append(text.substring(offset))
        }
    }
    Text(content, style = MaterialTheme.typography.bodyMedium)
}
