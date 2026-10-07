package com.example.petu.feature.finance.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.data.model.normalizeCustomCategoryLabel
import com.example.petu.feature.finance.data.model.orderedCategoryLabels
import com.example.petu.feature.finance.domain.split.SplitInfo
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees
import com.example.petu.feature.finance.ui.rules.AnalysisRulesViewModel
import com.example.petu.feature.finance.ui.rules.AnalysisRulesEffect
import com.example.petu.feature.finance.ui.rules.AnalysisRuleReviewSheet
import com.example.petu.feature.finance.domain.rules.AnalysisRules
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val EDITOR_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
private val EDITOR_TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a")

@Composable
fun FinanceTxnEditorScreen(
    txnId: Long?,
    onNavigateBack: () -> Unit,
    onManagePeople: () -> Unit = {},
    onNavigateToAnalysisRule: (String) -> Unit = {},
    viewModel: FinanceTxnEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val rulesViewModel: AnalysisRulesViewModel = hiltViewModel()
    var reviewingRule by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.ruleProposal) {
        state.ruleProposal?.let {
            if (rulesViewModel.state.value.draft?.id != it.id) {
                rulesViewModel.open(it)
                reviewingRule = false
            }
        }
    }
    CollectEffects(rulesViewModel) { effect ->
        if (effect == AnalysisRulesEffect.Saved) viewModel.finishRuleReview()
    }
    state.ruleProposal?.let { proposal ->
        fun keepThisSpendOnly() {
            rulesViewModel.close()
            viewModel.finishRuleReview()
        }
        if (reviewingRule) {
            AnalysisRuleReviewSheet(rulesViewModel, onDismiss = ::keepThisSpendOnly)
        } else {
            AlertDialog(
                onDismissRequest = ::keepThisSpendOnly,
                title = { Text("Use this correction for similar messages?") },
                text = { Text("Your spend is saved. Review ${if (proposal.revision > 0) "an update to" else "a new rule for"} ${proposal.name} before using it for future messages.") },
                confirmButton = { TextButton(onClick = { reviewingRule = true }) { Text("Review rule") } },
                dismissButton = { TextButton(onClick = ::keepThisSpendOnly) { Text("Just this spend") } },
            )
        }
    }

    LaunchedEffect(txnId) { viewModel.load(txnId) }

    CollectEffects(viewModel) { effect ->
        if (effect == FinanceTxnEditorEffect.NavigateBack) onNavigateBack()
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showEditSplitDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var editingNote by remember(state.txnId, state.isLoaded) { mutableStateOf(false) }
    var noteDraft by remember(state.txnId, state.isLoaded) { mutableStateOf(state.note) }

    if (showDatePicker) {
        PetuDatePickerDialog(
            initialDate = state.occurredAt.atZone(ZoneId.systemDefault()).toLocalDate(),
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                viewModel.onDateSelected(date)
            },
        )
    }

    if (showSplitDialog) {
        NearbySplitDialog(
            people = state.people,
            onlineIds = state.onlineIds,
            totalAmountMinor = state.parsedAmountMinor ?: 0L,
            onDismiss = { showSplitDialog = false },
            onManagePeople = {
                showSplitDialog = false
                onManagePeople()
            },
            onConfirm = { ids, percentages, amountsMinor ->
                showSplitDialog = false
                viewModel.onSplitConfirmed(ids, percentages, amountsMinor)
            },
        )
    }

    if (showEditSplitDialog) {
        state.splitInfo?.let { split ->
            EditSplitDialog(
                split = split,
                onDismiss = { showEditSplitDialog = false },
                onConfirm = { percentages, amountsMinor ->
                    showEditSplitDialog = false
                    viewModel.onEditSplitConfirmed(percentages, amountsMinor)
                },
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete transaction?") },
            text = {
                Text(
                    if (state.isShared) {
                        "This removes your local record. It does not recall a share already delivered to another device."
                    } else {
                        "This transaction will be removed from your history."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.onDeleteClicked()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } },
        )
    }

    val fieldsEditable = !state.isIncomingShared && !state.isSaving
    val amountEditable = !state.isShared && !state.isSaving
    val typeEditable = !state.isShared && !state.isSaving
    val dateLabel = EDITOR_DATE_FORMAT.format(state.occurredAt.atZone(ZoneId.systemDefault()))
    val originalTimestamp = Instant.ofEpochMilli(
        state.originalOccurredAtEpochMs ?: state.occurredAt.toEpochMilli(),
    ).atZone(ZoneId.systemDefault())
    val originalTimestampLabel = EDITOR_TIMESTAMP_FORMAT.format(originalTimestamp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PetuTopBar(
            title = if (state.isEditingExisting) "Edit transaction" else "New transaction",
            onNavigateBack = onNavigateBack,
            actions = {
                if (state.isEditingExisting) {
                    IconButton(onClick = { showDeleteDialog = true }, enabled = !state.isSaving) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Delete transaction",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )

        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        state.reviewMessage?.takeIf { !state.isShared }?.let { reviewMessage ->
            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    reviewMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.aiAnalysisStatus?.takeIf { it in setOf("PENDING", "RUNNING", "FAILED") }?.let { status ->
            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (status == "PENDING" || status == "RUNNING") {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            when (status) {
                                "RUNNING" -> "Analyzing transaction…"
                                "FAILED" -> "Couldn't finish AI analysis"
                                else -> "AI analysis queued"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        val detail = if (status == "FAILED")
                            "${state.aiAnalysisError ?: "Try again or edit the transaction yourself."}\nExisting transaction details have been kept."
                        else "You can leave this screen. Petu will update the transaction when analysis finishes."
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (status == "FAILED") PetuOutlinedPillButton(text = "Re-analyse transaction", onClick = viewModel::onRetryLocalAnalysis, leadingIcon = Icons.Filled.Refresh)
            }
        }

        state.splitInfo?.let { split ->
            SharedExpenseSummary(
                split = split,
                localDeviceId = state.profile.deviceId,
                isSender = state.source != TxnSource.NEARBY_SPLIT,
                people = state.people,
                outbox = state.outbox,
                occurredAtLabel = EDITOR_DATE_FORMAT.format(state.occurredAt.atZone(ZoneId.systemDefault())),
                onEditSplit = if (state.canEditSplit) ({ showEditSplitDialog = true }) else null,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.direction == Direction.DEBIT,
                onClick = { viewModel.onDirectionSelected(Direction.DEBIT) },
                enabled = typeEditable,
                label = { Text("Spent") },
            )
            FilterChip(
                selected = state.direction == Direction.CREDIT,
                onClick = { viewModel.onDirectionSelected(Direction.CREDIT) },
                enabled = typeEditable,
                label = { Text("Received") },
            )
        }

        PetuOutlineCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        ) {
            EditorTextRow(
                label = "Amount (₹)",
                value = state.amountText,
                editable = amountEditable,
                isError = !state.isShared && state.needsReview && state.parsedAmountMinor == null,
                keyboardType = KeyboardType.Decimal,
                onValueChange = viewModel::onAmountChanged,
            )
            state.sourceCurrency?.let { sourceCurrency ->
                val sourceAmount = state.sourceAmountMinor?.let {
                    BigDecimal.valueOf(it, 2).stripTrailingZeros().toPlainString()
                }.orEmpty()
                Text(
                    text = if (state.parsedAmountMinor != null) {
                        "Converted from $sourceCurrency $sourceAmount"
                    } else {
                        "Original: $sourceCurrency $sourceAmount · enter the INR amount"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    textAlign = TextAlign.End,
                )
            }
            PetuListDivider()
            EditorTextRow(
                label = "Title",
                value = state.merchant,
                editable = fieldsEditable,
                isError = !state.isShared && state.needsReview && state.merchant.isBlank(),
                onValueChange = viewModel::onMerchantChanged,
            )
            PetuListDivider()
            CategoryDropdownField(
                selectedLabel = state.selectedCategoryLabel,
                recentLabels = state.recentCategoryLabels,
                customLabels = state.customCategoryLabels,
                enabled = fieldsEditable,
                onSelected = viewModel::onCategorySelected,
            )
            if (state.accounts.isNotEmpty() || state.isShared) {
                PetuListDivider()
                AccountDropdownField(
                    accounts = state.accounts,
                    selectedId = state.accountId,
                    enabled = fieldsEditable,
                    onSelected = viewModel::onAccountSelected,
                )
            }
            PetuListDivider()
            EditorPickerRow(
                label = "Date",
                value = dateLabel,
                enabled = fieldsEditable,
                onClick = { showDatePicker = true },
            )
        }
        if (!state.isShared && state.direction == Direction.DEBIT && state.source != TxnSource.NEARBY_SPLIT) {
            PetuOutlinedPillButton(
                text = "Split with people",
                onClick = {
                    if (state.people.none { it.isSaved }) onManagePeople() else showSplitDialog = true
                },
                enabled = state.canSplit,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Saved people remain available even when they are offline. Their share syncs when Petu reconnects on the same Wi-Fi.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.isEditingExisting) {
            TransactionNoteSection(
                note = state.note,
                draft = noteDraft,
                editing = editingNote,
                saving = state.isSaving,
                onStartEditing = {
                    noteDraft = state.note
                    editingNote = true
                },
                onDraftChanged = { noteDraft = it.take(1000) },
                onCancel = {
                    noteDraft = state.note
                    editingNote = false
                },
                onSave = {
                    viewModel.onNoteChanged(noteDraft)
                    viewModel.onSave()
                },
            )
        } else {
            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChanged,
                label = { Text("Note (optional)") },
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!state.isIncomingShared) {
            PetuPillButton(
                text = if (state.isSaving) "Saving…" else if (state.isEditingExisting) "Save transaction" else "Add transaction",
                onClick = viewModel::onSave,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AnalysisRules.decodeAll(state.analysisRuleJson).forEach { rule ->
            TextButton(onClick = { onNavigateToAnalysisRule(rule.id) }) {
                Text("Analysis rule: ${rule.name} · version ${rule.revision}")
            }
        }
        state.sourceMessageBody?.let { sourceMessage ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Original transaction message")
                Text(
                    text = "Received $originalTimestampLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = sourceMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorTextRow(
    label: String,
    value: String,
    editable: Boolean,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.8f),
        )
        if (editable) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                ),
                modifier = Modifier.weight(1.2f),
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.2f),
            )
        }
    }
}

@Composable
private fun EditorPickerRow(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.8f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.1f),
        )
        if (enabled) {
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
@Composable
private fun ReadOnlyDetail(label: String, value: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionLabel(text = label)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun TransactionNoteSection(
    note: String,
    draft: String,
    editing: Boolean,
    saving: Boolean,
    onStartEditing: () -> Unit,
    onDraftChanged: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    if (editing) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChanged,
            label = { Text("Private note (optional)") },
            supportingText = { Text("Only stored on this device.") },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        )
        PetuPillButton(
            text = if (saving) "Saving…" else "Save note",
            onClick = onSave,
            enabled = !saving && draft.trim() != note.trim(),
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = onCancel,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Cancel")
        }
    } else {
        if (note.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Private note")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
        PetuOutlinedPillButton(
            text = if (note.isBlank()) "Add note" else "Edit note",
            onClick = onStartEditing,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SharedExpenseSummary(
    split: SplitInfo,
    localDeviceId: String,
    isSender: Boolean,
    people: List<SavedPerson>,
    outbox: List<com.example.petu.feature.finance.data.model.PendingSplit>,
    occurredAtLabel: String,
    onEditSplit: (() -> Unit)?,
) {
    val selfDeviceId = if (isSender) split.senderDeviceId else localDeviceId
    val counterpartyNames = split.participants
        .filterNot { it.deviceId == selfDeviceId }
        .map { participant ->
            people.firstOrNull { it.deviceId == participant.deviceId }?.displayName ?: participant.name
        }

    fun displayName(deviceId: String, fallback: String): String =
        if (deviceId == selfDeviceId) "You"
        else people.firstOrNull { it.deviceId == deviceId }?.displayName ?: fallback

    fun revisionAllocations(participants: List<com.example.petu.feature.finance.domain.split.SplitPerson>): String =
        participants.joinToString(" · ") { person ->
            "${displayName(person.deviceId, person.name)} ${formatMinorAsRupees(person.amountMinor)}"
        }

    PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isSender) {
                "You split this expense with ${counterpartyNames.joinToString(", ")}"
            } else {
                "${people.firstOrNull { it.deviceId == split.senderDeviceId }?.displayName ?: split.senderName} shared this expense with you"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            "Original total ${formatMinorAsRupees(split.originalAmountMinor)} · $occurredAtLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )

        split.participants.forEachIndexed { index, participant ->
            val person = people.firstOrNull { it.deviceId == participant.deviceId }
            val name = displayName(participant.deviceId, participant.name)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PetuAvatar(name, person?.photoBase64 ?: participant.photoBase64, size = 34.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium)
                    if (isSender && participant.deviceId != selfDeviceId) {
                        val delivery = outbox.firstOrNull {
                            it.transferId == split.transferIdFor(participant.deviceId)
                        } ?: outbox.lastOrNull {
                            it.groupId == split.groupId && it.recipientDeviceId == participant.deviceId
                        }
                        Text(
                            when (delivery?.status) {
                                "DELIVERED" -> "Delivered"
                                "NEEDS_REPAIR" -> "Delivery paused after restore"
                                else -> delivery?.lastError ?: "Queued for delivery"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(formatMinorAsRupees(participant.amountMinor), style = MaterialTheme.typography.bodyMedium)
            }
            if (index != split.participants.lastIndex) PetuListDivider()
        }

        if (onEditSplit != null) {
            PetuOutlinedPillButton(
                text = "Edit split",
                onClick = onEditSplit,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        if (split.editHistory.isNotEmpty() || split.revision > 1) {
            PetuListDivider(modifier = Modifier.padding(vertical = 10.dp))
            Text("Split edit history", style = MaterialTheme.typography.titleSmall)
            split.editHistory.forEach { snapshot ->
                val stamp = snapshot.appliedAtEpochMs.takeIf { it > 0 }?.let {
                    EDITOR_TIMESTAMP_FORMAT.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
                } ?: "Original split"
                Text(
                    "Revision ${snapshot.revision} · $stamp",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    revisionAllocations(snapshot.participants),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (split.revision > 1) {
                val stamp = split.appliedAtEpochMs.takeIf { it > 0 }?.let {
                    EDITOR_TIMESTAMP_FORMAT.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
                } ?: "Latest edit"
                Text(
                    "Revision ${split.revision} · $stamp",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    revisionAllocations(split.participants),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AccountDropdownField(
    accounts: List<Account>,
    selectedId: Long?,
    enabled: Boolean,
    onSelected: (Long?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = accounts.firstOrNull { it.id == selectedId }?.name ?: "No account"

    Box {
        EditorPickerRow(
            label = "Account",
            value = selectedName,
            enabled = enabled,
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("No account") },
                onClick = {
                    onSelected(null)
                    expanded = false
                },
            )
            accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(account.name) },
                    onClick = {
                        onSelected(account.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdownField(
    selectedLabel: String,
    recentLabels: List<String>,
    customLabels: List<String>,
    enabled: Boolean,
    onSelected: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun closePicker() {
        keyboard?.hide()
        focusManager.clearFocus()
        open = false
    }

    EditorPickerRow(
        label = "Category",
        value = selectedLabel,
        enabled = enabled,
        onClick = { open = true },
    )
    if (open && enabled) {
        CategoryPickerSheet(
            selectedLabel = selectedLabel,
            recentLabels = recentLabels,
            customLabels = customLabels,
            onDismiss = { closePicker() },
            onSelected = {
                onSelected(it)
                closePicker()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPickerSheet(
    selectedLabel: String,
    recentLabels: List<String>,
    customLabels: List<String>,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val allLabels = remember(customLabels, selectedLabel) {
        (Category.entries.map { it.label } + customLabels + selectedLabel)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }
    val recent = remember(recentLabels, allLabels) {
        recentLabels
            .filter { recentLabel -> allLabels.any { it.equals(recentLabel, ignoreCase = true) } }
            .distinctBy { it.lowercase() }
            .take(4)
    }
    val ordered = remember(allLabels, recent, query) {
        orderedCategoryLabels(allLabels, recent, query)
    }
    val addLabel = normalizeCustomCategoryLabel(query)
    val canAdd = addLabel.isNotBlank() && allLabels.none { it.equals(addLabel, ignoreCase = true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Choose category", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(48) },
                label = { Text("Search or add category") },
                placeholder = { Text("e.g. Gifts") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                itemsIndexed(ordered, key = { _, label -> label.lowercase() }) { index, label ->
                    if (query.isBlank() && recent.isNotEmpty() && index == 0) {
                        SectionLabel(text = "Recently used", modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                    if (query.isBlank() && recent.isNotEmpty() && index == recent.size) {
                        SectionLabel(text = "All categories", modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = { onSelected(label) },
                    )
                }

                if (canAdd) {
                    item(key = "add:$addLabel") {
                        DropdownMenuItem(
                            text = { Text("Add “$addLabel”") },
                            onClick = { onSelected(addLabel) },
                        )
                    }
                } else if (query.isBlank()) {
                    item(key = "add-category-hint") {
                        DropdownMenuItem(
                            text = { Text("Add new category…") },
                            onClick = {
                                focusRequester.requestFocus()
                                keyboard?.show()
                            },
                        )
                    }
                }
            }
        }
    }
}
