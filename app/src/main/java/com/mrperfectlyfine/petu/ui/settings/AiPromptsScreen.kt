package com.mrperfectlyfine.petu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptOverride
import com.mrperfectlyfine.petu.core.ai.task.AiPrompt
import com.mrperfectlyfine.petu.core.ai.task.LlmTask
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun AiPromptsScreen(
    onNavigateBack: () -> Unit,
    viewModel: AiPromptsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val task = viewModel.groups.asSequence().flatMap { it.tasks.asSequence() }.firstOrNull { it.id == selectedId }
    val back: () -> Unit = {
        if (!saving) {
            if (selectedId != null) selectedId = null else onNavigateBack()
        }
    }
    BackHandler(enabled = selectedId != null || saving, onBack = back)
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().imePadding().padding(padding).padding(horizontal = 18.dp)) {
            PetuTopBar(title = "AI Prompts", onNavigateBack = back)
            when (val current = state) {
                AiPromptsState.Loading -> Text("Loading prompts…", modifier = Modifier.padding(vertical = 12.dp))
                AiPromptsState.LoadFailed -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Couldn't load your prompts.")
                    PetuActionButton(onClick = viewModel::retry) { Text("Retry") }
                }
                is AiPromptsState.Ready -> if (task != null) {
                    key(task.id) {
                        AiPromptEditor(
                            task = task,
                            customPrompt = current.overrides[task.id],
                            saving = saving,
                            onSave = { draft, version -> viewModel.save(task, draft, version) },
                        )
                    }
                } else {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "Petu uses the built-in prompts by default. Changes apply the next time AI runs that task.",
                            color = PetuInkMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        for (group in viewModel.groups) {
                            SectionLabel(group.miniApp.displayName)
                            PetuOutlineCard(
                                Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            ) {
                                group.tasks.forEachIndexed { index, item ->
                                    if (index > 0) PetuListDivider()
                                    val prompt = checkNotNull(item.prompt)
                                    PetuListRow(
                                        title = prompt.title,
                                        subtitle = promptVersion(prompt, current.overrides[item.id]),
                                        onClick = { selectedId = item.id },
                                        trailing = { Text("›", color = PetuInkMuted) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiPromptEditor(
    task: LlmTask<*>,
    customPrompt: AiPromptOverride?,
    saving: Boolean,
    onSave: (String, Int) -> Unit,
) {
    val prompt = checkNotNull(task.prompt)
    val current = customPrompt?.instructions ?: prompt.instructions
    var draft by rememberSaveable(current) { mutableStateOf(current) }
    var baseVersion by rememberSaveable(customPrompt?.baseVersion) {
        mutableIntStateOf(customPrompt?.baseVersion ?: prompt.version)
    }
    var showRules by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val canSave = draft.isNotBlank() &&
        (draft.trim() != current || (customPrompt != null && draft.trim() == prompt.instructions))

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(prompt.title, style = MaterialTheme.typography.titleLarge)
            Text(promptVersion(prompt, customPrompt), color = PetuInkMuted, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= AiPromptOverride.MAX_LENGTH) draft = it },
                label = { Text("Instructions") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                maxLines = 9,
                enabled = !saving,
            )
            Text(
                "Your selected AI provider receives these instructions. Keep passwords and keys out of prompts.",
                color = PetuInkMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            PetuActionButton(
                onClick = {
                    draft = prompt.instructions
                    baseVersion = prompt.version
                },
                enabled = !saving && draft != prompt.instructions,
            ) { Text("Load built-in prompt") }
            PetuActionButton(onClick = { showRules = !showRules }) {
                Text(if (showRules) "Hide required response format" else "View required response format")
            }
            if (showRules) {
                Text(prompt.outputRules, style = MaterialTheme.typography.bodyMedium)
            }
        }
        PetuPillButton(
            text = if (saving) "Saving…" else "Save prompt",
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            enabled = canSave && !saving,
            onClick = {
                focus.clearFocus()
                onSave(draft, baseVersion)
            },
        )
    }
}

private fun promptVersion(prompt: AiPrompt, customPrompt: AiPromptOverride?): String =
    if (customPrompt == null) "Built-in v${prompt.version}" else "Custom · Based on v${customPrompt.baseVersion}"
