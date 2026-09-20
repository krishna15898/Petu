package com.example.petu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuHairline
import com.example.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun AiProviderKeysScreen(
    onNavigateBack: () -> Unit,
    viewModel: AiProviderKeysViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messageEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PetuTopBar(title = "AI Provider Keys", onNavigateBack = onNavigateBack)

            Text(
                "Keys are stored encrypted on this device and are only sent to the provider you're calling. " +
                    "A key you enter here overrides the app's built-in key. Leave a field blank to keep its current value.",
                style = MaterialTheme.typography.bodySmall,
                color = PetuInkMuted,
            )

            ApiKeyField(label = "Gemini API key", value = uiState.geminiKey, onValueChange = viewModel::onGeminiKeyChange)
            if (uiState.geminiHasOverride) {
                TextButton(onClick = viewModel::clearGeminiOverride) { Text("Use built-in Gemini key") }
            }
            ApiKeyField(label = "OpenAI API key", value = uiState.openAiKey, onValueChange = viewModel::onOpenAiKeyChange)
            if (uiState.openAiHasOverride) {
                TextButton(onClick = viewModel::clearOpenAiOverride) { Text("Use built-in OpenAI key") }
            }
            ApiKeyField(label = "Anthropic API key", value = uiState.anthropicKey, onValueChange = viewModel::onAnthropicKeyChange)
            if (uiState.anthropicHasOverride) {
                TextButton(onClick = viewModel::clearAnthropicKey) { Text("Remove Anthropic key") }
            }

            HorizontalDivider(color = PetuHairline)
            Text("OpenAI-compatible (DeepSeek, Groq, Together, a local Ollama server, etc.)", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = uiState.openAiCompatBaseUrl,
                onValueChange = viewModel::onOpenAiCompatBaseUrlChange,
                label = { Text("Base URL") },
                placeholder = { Text("https://api.deepseek.com/v1") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            ApiKeyField(
                label = "API key (optional for local servers)",
                value = uiState.openAiCompatKey,
                onValueChange = viewModel::onOpenAiCompatKeyChange,
            )
            if (uiState.openAiCompatHasOverride || uiState.openAiCompatBaseUrl.isNotBlank()) {
                TextButton(onClick = viewModel::clearOpenAiCompatible) {
                    Text("Clear OpenAI-compatible settings")
                }
            }

            PetuPillButton(
                text = "Save",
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
