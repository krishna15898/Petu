package com.mrperfectlyfine.petu.feature.finance.ui.rules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import androidx.compose.foundation.text.selection.SelectionContainer

@Composable
fun AnalysisRuleEditorScreen(
    viewModel: AnalysisRulesViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft = state.draft ?: return
    val accountId = AnalysisRules.resolveNamedAccount(draft, state.accounts).accountId
    val selectedAccount = state.accounts.firstOrNull { it.id == accountId && !it.isArchived }
    val needsAccount = selectedAccount == null && (accountId != null || AnalysisRules.accountName(draft) != null)
    val currentSaving by rememberUpdatedState(state.isSaving)
    var handleDismissRequest by remember(draft.id) { mutableStateOf<(() -> Unit)?>(null) }
    Dialog(
        onDismissRequest = { handleDismissRequest?.invoke() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val view = LocalView.current
            val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { window ->
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = lightBackground
                        isAppearanceLightNavigationBars = lightBackground
                    }
                }
            }
            val focusManager = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            var focusedField by remember(draft.id) { mutableStateOf<String?>(null) }
            var editingFormat by rememberSaveable(draft.id) { mutableStateOf(draft.matchText.isBlank()) }
            val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            var keyboardWasVisible by remember { mutableStateOf(false) }
            // Android can consume Back to close the IME before Compose sees it.
            LaunchedEffect(keyboardVisible) {
                if (keyboardWasVisible && !keyboardVisible) focusManager.clearFocus(force = true)
                keyboardWasVisible = keyboardVisible
            }
            fun stopTyping() {
                focusManager.clearFocus(force = true)
                focusedField = null
                keyboard?.hide()
            }
            fun fieldModifier(name: String) = Modifier.fillMaxWidth().onFocusChanged {
                if (it.hasFocus) focusedField = name
                else if (focusedField == name) focusedField = null
            }
            val currentFocusedField by rememberUpdatedState(focusedField)
            val currentKeyboardVisible by rememberUpdatedState(keyboardVisible)
            val currentOnDismiss by rememberUpdatedState(onDismiss)
            // The full-screen dialog owns platform Back. Route it through the editor's
            // typing handler as well as the activity callback.
            DisposableEffect(focusManager, keyboard, draft.id) {
                handleDismissRequest = {
                    if (currentFocusedField != null || currentKeyboardVisible) stopTyping()
                    else if (!currentSaving) currentOnDismiss()
                }
                onDispose { handleDismissRequest = null }
            }
            BackHandler { handleDismissRequest?.invoke() }
            Column(
                Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PetuTopBar(
                    title = if (draft.revision > 0) "Edit analysis rule" else "Create analysis rule",
                    onNavigateBack = { handleDismissRequest?.invoke() },
                )
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Applies to future matching messages. Existing spends keep their saved values.",
                        style = MaterialTheme.typography.bodySmall)
                    if (draft.exampleMessage.isNotBlank()) {
                        PetuOutlineCard(Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Original message", style = MaterialTheme.typography.labelLarge)
                                SelectionContainer { Text(draft.exampleMessage) }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = draft.name, onValueChange = { value -> viewModel.change { it.copy(name = value.take(120)) } },
                        label = { Text("Rule name") }, modifier = fieldModifier("name"), singleLine = true,
                        enabled = !state.isSaving,
                    )
                    Text("Message format", style = MaterialTheme.typography.labelLarge)
                    if (editingFormat) {
                        OutlinedTextField(
                            value = draft.matchText,
                            onValueChange = { value -> viewModel.change { it.copy(matchText = value.take(8_000)) } },
                            modifier = fieldModifier("format"), minLines = 3, enabled = !state.isSaving,
                            supportingText = { Text("Use {number}, {date}, {reference} or {merchant} for values that change between messages.") },
                        )
                        PetuOutlinedPillButton(text = "Done editing format", enabled = !state.isSaving, onClick = {
                            viewModel.change { it.copy(matchText = AnalysisRules.fingerprint(it.matchText)) }
                            stopTyping()
                            editingFormat = false
                        })
                    } else {
                        PetuOutlineCard(Modifier.fillMaxWidth()) {
                            Text(draft.matchText, style = MaterialTheme.typography.bodyMedium)
                        }
                        PetuOutlinedPillButton(text = "Edit format", enabled = !state.isSaving, onClick = { editingFormat = true })
                    }
                    Text("When a message matches this format, AI uses these instructions with its standard analysis instructions.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = draft.prompt, onValueChange = { value -> viewModel.change { AnalysisRules.editPrompt(it, value.take(16_000)) } },
                        label = { Text("AI prompt") }, minLines = 3, modifier = fieldModifier("prompt"), enabled = !state.isSaving,
                    )
                    com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField(
                        label = "Account", value = selectedAccount?.name ?: if (needsAccount) "Choose an account" else "Read from message",
                        enabled = !state.isSaving, modifier = Modifier.fillMaxWidth(),
                    ) { close ->
                        com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption("Read from message", selected = accountId == null && !needsAccount,
                            onClick = { viewModel.change { AnalysisRules.selectAccount(it, null) }; close() })
                        state.accounts.filter { !it.isArchived }.forEach { account ->
                            com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption(account.name, selected = accountId == account.id,
                                onClick = { viewModel.change { AnalysisRules.selectAccount(it, account.id) }; close() })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Enabled", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = draft.enabled, enabled = !state.isSaving,
                            onCheckedChange = { value -> viewModel.change { it.copy(enabled = value) } })
                    }

                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                PetuPillButton(text = if (state.isSaving) "Saving…" else "Save rule", modifier = Modifier.fillMaxWidth(), enabled = !state.isSaving, onClick = {
                    stopTyping()
                    viewModel.change { it.copy(matchText = AnalysisRules.fingerprint(it.matchText)) }
                    viewModel.save()
                })
            }
        }
    }
}
