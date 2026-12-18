package com.mrperfectlyfine.petu.feature.finance.ui.editor

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuRetryButton

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.feature.finance.ui.settlements.FinanceSettlementsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuEditableRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectMenu
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption
import com.mrperfectlyfine.petu.core.designsystem.components.PetuAvatar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuDatePickerDialog
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import com.mrperfectlyfine.petu.feature.finance.data.model.normalizeCustomCategoryLabel
import com.mrperfectlyfine.petu.feature.finance.data.model.orderedCategoryLabels
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitInfo
import com.mrperfectlyfine.petu.feature.finance.ui.home.formatMinorAsRupees
import com.mrperfectlyfine.petu.feature.finance.ui.rules.AnalysisRulesViewModel
import com.mrperfectlyfine.petu.feature.finance.ui.rules.AnalysisRulesEffect
import com.mrperfectlyfine.petu.feature.finance.ui.rules.AnalysisRuleEditorScreen
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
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
    val rulesState by rulesViewModel.state.collectAsStateWithLifecycle()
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
        if (effect == AnalysisRulesEffect.Saved && state.ruleProposal != null) viewModel.finishRuleReview()
    }
    if (state.ruleProposal == null && rulesState.draft != null) {
        AnalysisRuleEditorScreen(rulesViewModel, onDismiss = rulesViewModel::close)
    }
    state.ruleProposal?.let { proposal ->
        var dontShowAgain by rememberSaveable(proposal.id) { mutableStateOf(false) }
        fun keepThisSpendOnly() {
            rulesViewModel.close()
            viewModel.finishRuleReview()
        }
        if (reviewingRule) {
            AnalysisRuleEditorScreen(rulesViewModel, onDismiss = ::keepThisSpendOnly)
        } else {
            AlertDialog(
                onDismissRequest = { viewModel.onRulePromptChoice(dontShowAgain, reviewRule = false) },
                title = { Text("Use this correction for similar messages?") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Your spend is saved. Review ${if (proposal.revision > 0) "an update to" else "a new rule for"} ${proposal.name} before using it for future messages.")
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                                value = dontShowAgain,
                                enabled = !state.isSavingRulePrompt,
                                role = Role.Checkbox,
                                onValueChange = { dontShowAgain = it },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = dontShowAgain, onCheckedChange = null, enabled = !state.isSavingRulePrompt)
                            Text("Don't show this again", Modifier.weight(1f))
                        }
                        Text("Create rules anytime in Spends settings → Analysis Rules.", style = MaterialTheme.typography.bodySmall)
                        state.rulePromptError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                confirmButton = {
                    PetuActionButton(onClick = { viewModel.onRulePromptChoice(dontShowAgain, reviewRule = true) },
                        enabled = !state.isSavingRulePrompt, style = PetuActionStyle.Primary) {
                        Text(if (state.isSavingRulePrompt) "Saving…" else "Review rule")
                    }
                },
                dismissButton = {
                    PetuActionButton(onClick = { viewModel.onRulePromptChoice(dontShowAgain, reviewRule = false) },
                        enabled = !state.isSavingRulePrompt) { Text("Just this spend") }
                },
            )
        }
    }

    LaunchedEffect(txnId) { viewModel.load(txnId) }

    CollectEffects(viewModel) { effect ->
        when (effect) {
            FinanceTxnEditorEffect.NavigateBack -> onNavigateBack()
            FinanceTxnEditorEffect.ReviewRule -> reviewingRule = true
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showEditSplitDialog by remember { mutableStateOf(false) }
    var showCreateAccount by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var editingNote by remember(state.txnId, state.isLoaded) { mutableStateOf(false) }
    var noteDraft by remember(state.txnId, state.isLoaded) { mutableStateOf(state.note) }

    if (showCreateAccount) {
        com.mrperfectlyfine.petu.feature.finance.ui.components.FinanceAccountDialog(
            saving = state.isCreatingAccount,
            error = state.error,
            onDismiss = { if (!state.isCreatingAccount) showCreateAccount = false },
            onSave = { name, type -> viewModel.createAccount(name, type) { showCreateAccount = false } },
        )
    }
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
                people = state.people,
                onManagePeople = { showEditSplitDialog = false; onManagePeople() },
                onDismiss = { showEditSplitDialog = false },
                onConfirm = { percentages, amountsMinor, includedIds, participantIds ->
                    showEditSplitDialog = false
                    viewModel.onEditSplitConfirmed(percentages, amountsMinor, includedIds, participantIds)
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
                PetuActionButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.onDeleteClicked()
                    }, style = PetuActionStyle.Destructive) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { PetuActionButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } },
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
            title = when {
                state.isDeleted -> "Deleted transaction"
                state.isEditingExisting -> "Edit transaction"
                else -> "New transaction"
            },
            onNavigateBack = onNavigateBack,
            actions = {
                if (state.isEditingExisting && !state.isDeleted) {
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
        if (state.isDeleted) return@Column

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
                                "FAILED" -> state.aiAnalysisError?.takeIf { it.isNotBlank() } ?: "Couldn't finish AI analysis"
                                else -> "AI analysis queued"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        val detail = if (status == "FAILED")
                            "Existing transaction details have been kept. You can retry or edit them yourself."
                        else "You can leave this screen. Petu will update the transaction when analysis finishes."
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (status == "FAILED") PetuRetryButton(onClick = viewModel::onRetryLocalAnalysis)
                }
            }
        }

        state.splitInfo?.takeIf { it.participants.any { person -> person.included && person.amountMinor > 0 && person.deviceId != it.senderDeviceId } }?.let { split ->
            SharedExpenseSummary(
                split = split,
                localDeviceId = state.profile.deviceId,
                isSender = state.source != TxnSource.NEARBY_SPLIT,
                people = state.people,
                outbox = state.outbox,
                occurredAtLabel = EDITOR_DATE_FORMAT.format(state.occurredAt.atZone(ZoneId.systemDefault())),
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
            PetuEditableRow(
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
                        "Original: $sourceCurrency $sourceAmount"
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
            PetuEditableRow(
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
                allLabels = state.availableCategoryLabels.orEmpty(),
                enabled = fieldsEditable && state.availableCategoryLabels != null && !state.isAddingCategory,
                onSelected = viewModel::onCategorySelected,
                onAdd = viewModel::addCategory,
            )
            run {
                PetuListDivider()
                AccountDropdownField(
                    accounts = state.accounts,
                    selectedId = state.accountId,
                    enabled = fieldsEditable,
                    onSelected = viewModel::onAccountSelected,
                    onCreate = { showCreateAccount = true },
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
        if (!state.isIncomingShared) {
            PetuPillButton(
                text = if (state.isSaving) "Saving…" else if (state.isEditingExisting) "Save transaction" else "Add transaction",
                onClick = viewModel::onSave,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (state.direction == Direction.DEBIT && !state.isIncomingShared) {
            PetuOutlinedPillButton(
                text = if (state.splitInfo?.let { split -> split.participants.any { it.included && it.amountMinor > 0 && it.deviceId != split.senderDeviceId } } == true) "Edit split" else "Split with people",
                onClick = {
                    if (state.canEditSplit) showEditSplitDialog = true
                    else if (state.people.none { it.isSaved }) onManagePeople() else showSplitDialog = true
                },
                enabled = state.canEditSplit || state.canSplit,
                modifier = Modifier.fillMaxWidth(),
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



        state.txnId?.takeIf { state.isLoaded && !state.isIncomingShared }?.let { transactionId ->
            PetuActionButton(
                onClick = { rulesViewModel.createFromTransaction(transactionId) },
                enabled = !state.isSaving && !rulesState.isPreparingTransactionDraft,
            ) {
                Text(if (rulesState.isPreparingTransactionDraft) "Preparing rule..." else "Create analysis rule")
            }
            rulesState.error?.takeIf { rulesState.draft == null }?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error)
            }
        }
        AnalysisRules.decodeAll(state.analysisRuleJson).forEach { rule ->
            PetuActionButton(onClick = { onNavigateToAnalysisRule(rule.id) }) {
                Text("Analysis rule: ${rule.name}")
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
private fun EditorPickerRow(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier),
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
        PetuActionButton(
            onClick = onCancel,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),) {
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
    outbox: List<com.mrperfectlyfine.petu.feature.finance.data.model.PendingSplit>,
    occurredAtLabel: String,
) {
    val settlements: FinanceSettlementsViewModel = hiltViewModel()
    val history by settlements.history.collectAsStateWithLifecycle(initialValue = emptyList())
    val reviewed = history.mapNotNull { record ->
        record.shares.firstOrNull { it.groupId == split.groupId }?.let { record.peerId to it.currentMinor }
    }.asReversed().toMap()
    val selfDeviceId = if (isSender) split.senderDeviceId else localDeviceId
    val counterpartyNames = split.participants
        .filter { it.included && it.amountMinor > 0 && it.deviceId != selfDeviceId }
        .map { participant ->
            people.firstOrNull { it.deviceId == participant.deviceId }?.displayName ?: participant.name
        }

    fun displayName(deviceId: String, fallback: String): String =
        if (deviceId == selfDeviceId) "You"
        else people.firstOrNull { it.deviceId == deviceId }?.displayName ?: fallback

    PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isSender) {
                if (counterpartyNames.isEmpty()) "Only your share remains" else "You split this expense with ${counterpartyNames.joinToString(", ")}"
            } else if (split.participants.any { it.deviceId == localDeviceId && !it.included }) {
                "You were removed from this split"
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

        if (!isSender) {
            val ownShare = split.participants.firstOrNull { it.deviceId == localDeviceId }?.amountMinor
            val recorded = reviewed[split.senderDeviceId]
            if (ownShare != null && recorded != null) {
                Text(if (-ownShare == recorded) "Your share is settled" else "Settlement adjustment pending",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        val includedPeople = split.participants.filter { it.included && it.amountMinor > 0 }
        includedPeople.forEachIndexed { index, participant ->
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
                            when {
                                reviewed[participant.deviceId] == participant.amountMinor -> "Settled"
                                participant.deviceId in reviewed -> "Settlement adjustment pending"
                                else -> when (delivery?.status) {
                                    "DELIVERED" -> "Delivered"
                                    "NEEDS_REPAIR" -> "Delivery paused after restore"
                                    else -> delivery?.lastError ?: "Queued for delivery"
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(formatMinorAsRupees(participant.amountMinor), style = MaterialTheme.typography.bodyMedium)
            }
            if (index != includedPeople.lastIndex) PetuListDivider()
        }


    }
}

@Composable
private fun AccountDropdownField(
    accounts: List<Account>, selectedId: Long?, enabled: Boolean, onSelected: (Long?) -> Unit, onCreate: () -> Unit,
) {
    PetuSelectMenu(enabled = enabled, anchor = { modifier, _ ->
        EditorPickerRow("Account", accounts.firstOrNull { it.id == selectedId }?.editorLabel() ?: "No account",
            enabled = enabled, modifier = modifier, onClick = null)
    }) { close ->
        PetuSelectOption("No account", selected = selectedId == null, onClick = { onSelected(null); close() })
        PetuSelectOption("Create account", onClick = { close(); onCreate() })
        accounts.forEach { account ->
            PetuSelectOption(account.editorLabel(), selected = account.id == selectedId, onClick = { onSelected(account.id); close() })
        }
    }
}
private fun Account.editorLabel(): String = name + if (isArchived) " (archived)" else ""
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdownField(
    selectedLabel: String,
    recentLabels: List<String>,
    allLabels: List<String>,
    enabled: Boolean,
    onSelected: (String) -> Unit,
    onAdd: (String) -> Unit,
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
            onAdd = { onAdd(it); closePicker() },
            recentLabels = recentLabels,
            allLabels = allLabels,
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
    recentLabels: List<String>,
    allLabels: List<String>,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit,
    onAdd: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                            onClick = { onAdd(addLabel) },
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
