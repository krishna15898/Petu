package com.example.petu.feature.finance.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.feature.finance.data.model.AnalysisRule
import com.example.petu.feature.finance.domain.parsing.TemplateParser
import com.example.petu.feature.finance.domain.rules.AnalysisRules
import com.example.petu.feature.finance.domain.rules.RuleAnalysisResult
import com.example.petu.feature.finance.domain.rules.exampleRawMessage
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisRuleReviewSheet(
    viewModel: AnalysisRulesViewModel,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft = state.draft ?: return
    val context = LocalContext.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.test() }
    val testPrompt = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        else viewModel.test()
    }
    ModalBottomSheet(
        onDismissRequest = { if (!state.isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (draft.revision > 0) "Review analysis rule" else "Remember this correction",
                style = MaterialTheme.typography.titleLarge)
            Text("Applies to future matching messages. Existing spends keep their saved values.",
                style = MaterialTheme.typography.bodySmall)
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedTextField(
                value = draft.name, onValueChange = { value -> viewModel.change { it.copy(name = value.take(120)) } },
                label = { Text("Rule name") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(AnalysisRule.FORMAT to "Same format", AnalysisRule.MERCHANT to "This merchant").forEach { (scope, label) ->
                    FilterChip(
                        selected = draft.scope == scope,
                        onClick = { viewModel.change { it.copy(scope = scope, matchText = if (scope == AnalysisRule.FORMAT)
                            AnalysisRules.fingerprint(it.exampleMessage)
                        else TemplateParser.parse(it.exampleRawMessage())?.merchantRaw.orEmpty()) } },
                        label = { Text(label) },
                    )
                }
            }
            OutlinedTextField(
                value = draft.sourceId.orEmpty(), onValueChange = { value -> viewModel.change { it.copy(sourceId = value.trim().ifEmpty { null }) } },
                label = { Text("Source app") }, supportingText = { Text("Leave empty to apply across source apps.") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = draft.sender.orEmpty(), onValueChange = { value -> viewModel.change { it.copy(sender = value.trim().ifEmpty { null }) } },
                label = { Text("Sender") }, supportingText = { Text("Leave empty to match any sender.") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = draft.matchText, onValueChange = { value -> viewModel.change { it.copy(matchText = value.take(8_000)) } },
                label = { Text(if (draft.scope == AnalysisRule.FORMAT) "Message format" else "Merchant") },
                supportingText = { Text(if (draft.scope == AnalysisRule.FORMAT)
                    "{number}, {date}, {reference} and {merchant} represent changing values. Keep a merchant name literal to limit a preference to that merchant."
                else "Matches this merchant and the Direction in the prompt.") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Fields this rule may change", style = MaterialTheme.typography.labelLarge)
            Column {
                AnalysisRules.availableFields.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { field ->
                            FilterChip(
                                selected = field in AnalysisRules.fields(draft),
                                onClick = { viewModel.change { rule ->
                                    val fields = AnalysisRules.fields(rule).toMutableSet()
                                    if (!fields.add(field)) fields.remove(field)
                                    rule.copy(fields = fields.joinToString(","))
                                } },
                                label = { Text(if (field == "direction") "Transaction type" else field.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                }
            }
            state.previousPrompt?.let { previous ->
                PetuOutlineCard(Modifier.fillMaxWidth()) {
                    Text("Previously saved prompt", style = MaterialTheme.typography.labelLarge)
                    Text(previous, style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedTextField(
                value = draft.prompt, onValueChange = { value -> viewModel.change { it.copy(prompt = value.take(16_000)) } },
                label = { Text("AI prompt") }, minLines = 7, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("Edit the full prompt. Title:, Category:, Amount field: and Direction: lines apply consistently; other instructions use your selected AI model.") },
            )
            OutlinedTextField(
                value = draft.exampleMessage,
                onValueChange = { value -> viewModel.change { it.copy(exampleMessage = value.take(8_000)) } },
                label = { Text("Example message") }, minLines = 3, modifier = Modifier.fillMaxWidth(),
            )
            if ("amount" in AnalysisRules.fields(draft)) {
                Text("Amount to extract from each message", style = MaterialTheme.typography.labelLarge)
                AnalysisRules.amounts(draft.exampleMessage).forEachIndexed { index, amount ->
                    FilterChip(
                        selected = AnalysisRules.directive(draft.prompt, "Amount field") == (index + 1).toString(),
                        onClick = { viewModel.change { rule ->
                            val line = "Amount field: ${index + 1}"
                            val previous = rule.prompt.lineSequence().firstOrNull { it.trim().startsWith("Amount field:", true) }
                            rule.copy(prompt = if (previous != null) rule.prompt.replace(previous, line) else rule.prompt.trimEnd() + "\n" + line)
                        } },
                        label = { Text("${amount.currency} ${BigDecimal.valueOf(amount.amountMinor, 2).toPlainString()} · amount ${index + 1}") },
                    )
                }
            }
            if (draft.scope == AnalysisRule.FORMAT) TextButton(
                onClick = { viewModel.change { it.copy(matchText = AnalysisRules.fingerprint(it.exampleMessage)) } },
            ) { Text("Use this example's format") }

            val message = draft.exampleRawMessage()
            val baseline = TemplateParser.parse(message)
            val effectiveParsed = AnalysisRules.applyParsing(draft, message, baseline)
            val fixed = AnalysisRules.fixedResult(draft, draft.exampleMessage, baseline?.merchantRaw)
            val aiResult = state.preview?.resultJson?.let {
                runCatching { AnalysisRules.json.decodeFromString(RuleAnalysisResult.serializer(), it) }.getOrNull()
            }
            val result = aiResult ?: fixed
            val matches = AnalysisRules.matches(draft.copy(enabled = true), message, baseline)
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Text(if (aiResult != null) "AI preview result" else "Saved field preview", style = MaterialTheme.typography.labelLarge)
                Text(if (matches) "This example matches the rule." else "This example does not match the rule.",
                    color = if (matches) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                val amount = result.amountMinor ?: baseline?.amountMinor
                Text("Title: ${result.title ?: baseline?.merchantRaw ?: "Needs analysis"}")
                Text("Category: ${result.category ?: "Unchanged"}")
                Text("Message amount: ${effectiveParsed?.currency ?: baseline?.currency ?: "INR"} ${amount?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "Needs review"}")
                Text("Type: ${result.direction ?: baseline?.direction?.name ?: "Needs review"}")
                if (aiResult == null) Text("Test the prompt to preview additional AI instructions.", style = MaterialTheme.typography.bodySmall)
                AnalysisRules.amounts(draft.exampleMessage).forEachIndexed { index, value ->
                    Text("Amount field ${index + 1}: ${value.currency} ${BigDecimal.valueOf(value.amountMinor, 2).toPlainString()}",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            state.preview?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.isTesting) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Testing in the background…")
                }
            } else PetuOutlinedPillButton(text = "Test prompt", onClick = testPrompt, enabled = !state.isSaving)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Enabled", style = MaterialTheme.typography.labelLarge)
                Switch(checked = draft.enabled, onCheckedChange = { value -> viewModel.change { it.copy(enabled = value) } })
            }
            OutlinedTextField(
                value = draft.priority.toString(),
                onValueChange = { value -> value.toIntOrNull()?.let { priority -> viewModel.change { it.copy(priority = priority) } } },
                label = { Text("Priority") }, supportingText = { Text("Higher priority wins when rules overlap. More specific matching rules win ties for each field.") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            state.versions.filter { it.revision != draft.revision }.forEach { version ->
                TextButton(onClick = { viewModel.restore(version) }) { Text("Review version ${version.revision}") }
            }
            PetuPillButton(text = if (state.isSaving) "Saving…" else "Save rule", onClick = viewModel::save, enabled = !state.isSaving)
            TextButton(onClick = onDismiss, enabled = !state.isSaving) { Text(dismissLabel) }
        }
    }
}
