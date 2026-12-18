package com.mrperfectlyfine.petu.feature.finance.ui.rules

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceAnalysisRulesScreen(
    onNavigateBack: () -> Unit,
    initialRuleId: String? = null,
    previewId: String? = null,
    appliedTxnId: Long? = null,
    viewModel: AnalysisRulesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<AnalysisRule?>(null) }
    var openedInitial by rememberSaveable(initialRuleId) { mutableStateOf(false) }
    LaunchedEffect(previewId) { previewId?.let(viewModel::openPreview) }
    LaunchedEffect(appliedTxnId, initialRuleId) { appliedTxnId?.let { viewModel.openApplied(it, initialRuleId) } }
    if (state.appliedRules.isNotEmpty()) AlertDialog(
        onDismissRequest = viewModel::closeApplied,
        title = { Text("Rule used for this spend") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Saved at capture time. Changes to current rules do not change this spend's analysis.")
                state.appliedRules.forEach { rule ->
                    Text(rule.name, style = MaterialTheme.typography.titleMedium)
                    Text("Message format", style = MaterialTheme.typography.labelLarge)
                    Text(AnalysisRules.forEditor(rule).matchText)
                    Text("AI prompt", style = MaterialTheme.typography.labelLarge)
                    Text(rule.prompt)
                }
            }
        },
        confirmButton = { PetuActionButton(onClick = viewModel::closeApplied) { Text("Close") } },
    )
    LaunchedEffect(initialRuleId, state.rules) {
        if (appliedTxnId == null && previewId == null && !openedInitial && initialRuleId != null) state.rules.firstOrNull { it.id == initialRuleId }?.let {
            openedInitial = true
            viewModel.open(it)
        }
    }
    CollectEffects(viewModel) { }
    if (state.messagePicker.isOpen) {
        RuleMessagePickerScreen(state.messagePicker, viewModel::closeMessagePicker,
            viewModel::changeMessageQuery, viewModel::loadMoreMessages, viewModel::retryMessages,
            viewModel::useMessage, viewModel::create)
        return
    }
    if (state.draft != null) AnalysisRuleEditorScreen(viewModel, onDismiss = viewModel::close)
    deleting?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this rule?") },
            text = { Text("Future messages will stop using ${rule.name}. Existing spends keep their saved values.") },
            confirmButton = { PetuActionButton(onClick = { viewModel.delete(rule); deleting = null }, style = PetuActionStyle.Destructive) { Text("Delete") } },
            dismissButton = { PetuActionButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PetuTopBar(title = "Analysis Rules", onNavigateBack = onNavigateBack)
        Text("Control how matching messages become spends. Rules and editable prompts are included in your backups.",
            style = MaterialTheme.typography.bodyMedium)
        state.error?.takeIf { state.draft == null }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        PetuPillButton(text = "Add rule", onClick = viewModel::chooseMessage)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search rules") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val query = searchQuery.trim()
        val visibleRules = state.rules.filter { rule ->
            rule.name.contains(query, ignoreCase = true) ||
                AnalysisRules.forEditor(rule).matchText.contains(query, ignoreCase = true)
        }
        if (state.rules.isEmpty()) {
            Text("No rules yet. Create one from a transaction or add a rule here.")
        } else if (visibleRules.isEmpty()) {
            Text("No rules match your search.")
        }
        visibleRules.forEach { rule ->
            PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(rule.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Switch(checked = rule.enabled, onCheckedChange = { viewModel.toggle(rule) })
                    }
                    PetuListDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Message format", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(AnalysisRules.forEditor(rule).matchText, style = MaterialTheme.typography.bodyMedium)
                    }
                    PetuListDivider()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PetuOutlinedPillButton(text = "Review & edit", onClick = { viewModel.open(rule) })
                        PetuActionButton(onClick = { deleting = rule }, style = PetuActionStyle.Destructive) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}
