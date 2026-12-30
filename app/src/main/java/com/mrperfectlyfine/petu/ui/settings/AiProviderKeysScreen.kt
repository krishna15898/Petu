package com.mrperfectlyfine.petu.ui.settings

import androidx.compose.foundation.layout.imePadding

import androidx.compose.foundation.layout.WindowInsets

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun AiProviderKeysScreen(
    onNavigateBack: () -> Unit,
    viewModel: AiProviderKeysViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showHelp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (showHelp) ApiKeyHelpDialog { showHelp = false }

    LaunchedEffect(Unit) {
        viewModel.messageEvent.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize().imePadding()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 10.dp),
        ) {
            PetuTopBar(title = "AI Provider Keys", onNavigateBack = onNavigateBack, actions = {
                IconButton(onClick = { showHelp = true }) {
                    Icon(Icons.Filled.Info, contentDescription = "API key help")
                }
            })

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "Keys are stored encrypted on this device and are only sent to the provider you're calling. " +
                        "Petu ships without API keys. Add your own key to use an online provider.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                )

                ApiKeyField(
                    label = "Gemini API key",
                    state = viewModel.geminiKey,
                )
                if (uiState.geminiHasOverride) {
                    PetuActionButton(onClick = viewModel::clearGeminiOverride) { Text("Remove Gemini key") }
                }

                ApiKeyField(
                    label = "OpenAI API key",
                    state = viewModel.openAiKey,
                )
                if (uiState.openAiHasOverride) {
                    PetuActionButton(onClick = viewModel::clearOpenAiOverride) { Text("Remove OpenAI key") }
                }

                ApiKeyField(
                    label = "Anthropic API key",
                    state = viewModel.anthropicKey,
                )
                if (uiState.anthropicHasOverride) {
                    PetuActionButton(onClick = viewModel::clearAnthropicOverride) { Text("Remove Anthropic key") }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "See where to create an API key and how to add it to Petu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                    )
                    PetuActionButton(onClick = { showHelp = true }) { Text("Need help?") }
                }

                Spacer(Modifier.height(8.dp))
            }

            PetuPillButton(
                text = "Save keys",
                onClick = viewModel::save,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ApiKeyField(label: String, state: TextFieldState) {
    var showKey by remember { mutableStateOf(false) }
    if (showKey) {
        AlertDialog(
            onDismissRequest = { showKey = false },
            title = { Text(label) },
            text = { Text(state.text.toString()) },
            confirmButton = {
                PetuActionButton(onClick = { showKey = false }) { Text("Hide") }
            },
        )
    }
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        shape = RoundedCornerShape(16.dp),
        // Keep revealed text outside the editable field's selection and text-processing actions.
        textObfuscationMode = TextObfuscationMode.Hidden,
        trailingIcon = {
            IconButton(onClick = { showKey = true }, enabled = state.text.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Filled.Visibility,
                    contentDescription = "Show $label",
                    tint = PetuInkMuted,
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
