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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
                    value = uiState.geminiKey,
                    onValueChange = viewModel::onGeminiKeyChange,
                )
                if (uiState.geminiHasOverride) {
                    PetuActionButton(onClick = viewModel::clearGeminiOverride) { Text("Remove Gemini key") }
                }

                ApiKeyField(
                    label = "OpenAI API key",
                    value = uiState.openAiKey,
                    onValueChange = viewModel::onOpenAiKeyChange,
                )
                if (uiState.openAiHasOverride) {
                    PetuActionButton(onClick = viewModel::clearOpenAiOverride) { Text("Remove OpenAI key") }
                }

                ApiKeyField(
                    label = "Anthropic API key",
                    value = uiState.anthropicKey,
                    onValueChange = viewModel::onAnthropicKeyChange,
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
private fun ApiKeyField(label: String, value: String, onValueChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide" else "Show",
                    tint = PetuInkMuted,
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
