package com.example.petu.feature.finance.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.finance.data.model.AnalysisRule

@Composable
fun FinanceAnalysisRulesScreen(
    onNavigateBack: () -> Unit,
    initialRuleId: String? = null,
    previewId: String? = null,
    appliedTxnId: Long? = null,
    viewModel: AnalysisRulesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
                    Text("${rule.name} · version ${rule.revision}", style = MaterialTheme.typography.titleMedium)
                    Text("Changes: ${rule.fields}")
                    Text("Matching: ${rule.matchText}")
                    Text("AI prompt", style = MaterialTheme.typography.labelLarge)
                    Text(rule.prompt)
                    Text("Example message", style = MaterialTheme.typography.labelLarge)
                    Text(rule.exampleMessage)
                }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::closeApplied) { Text("Close") } },
    )
    LaunchedEffect(initialRuleId, state.rules) {
        if (appliedTxnId == null && previewId == null && !openedInitial && initialRuleId != null) state.rules.firstOrNull { it.id == initialRuleId }?.let {
            openedInitial = true
            viewModel.open(it)
        }
    }
    CollectEffects(viewModel) { }
    if (state.draft != null) AnalysisRuleReviewSheet(viewModel, onDismiss = viewModel::close)
    deleting?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this rule?") },
            text = { Text("Future messages will stop using ${rule.name}. Existing spends keep their saved values.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(rule); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PetuTopBar(title = "Analysis Rules", onNavigateBack = onNavigateBack)
        Text("Control how matching messages become spends. Rules, editable prompts and version history are included in your backups.",
            style = MaterialTheme.typography.bodyMedium)
        state.error?.takeIf { state.draft == null }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        PetuPillButton(text = "Add rule", onClick = viewModel::create)
        if (state.rules.isEmpty()) Text("No rules yet. Edit a captured spend and choose to remember a correction, or add a rule here.")
        state.rules.forEach { rule ->
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(rule.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = rule.enabled, onCheckedChange = { viewModel.toggle(rule) })
                }
                Text(if (rule.scope == AnalysisRule.FORMAT) "Similar message format" else "Merchant: ${rule.matchText}")
                Text("Sender: ${rule.sender ?: "Any"} · Changes: ${rule.fields.replace("direction", "type")}",
                    style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PetuOutlinedPillButton(text = "Review & edit", onClick = { viewModel.open(rule) })
                    TextButton(onClick = { deleting = rule }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}
