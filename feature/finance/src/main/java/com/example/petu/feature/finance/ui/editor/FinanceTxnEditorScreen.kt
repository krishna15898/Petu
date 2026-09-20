package com.example.petu.feature.finance.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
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
import com.example.petu.feature.finance.domain.split.SplitInfo
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val EDITOR_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
fun FinanceTxnEditorScreen(
    txnId: Long?,
    onNavigateBack: () -> Unit,
    onManagePeople: () -> Unit = {},
    viewModel: FinanceTxnEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(txnId) { viewModel.load(txnId) }

    CollectEffects(viewModel) { effect ->
        if (effect == FinanceTxnEditorEffect.NavigateBack) onNavigateBack()
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var editingSharedNote by remember(state.txnId, state.isLoaded) { mutableStateOf(false) }
    var sharedNoteDraft by remember(state.txnId, state.isLoaded) { mutableStateOf(state.note) }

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
            onDismiss = { showSplitDialog = false },
            onManagePeople = {
                showSplitDialog = false
                onManagePeople()
            },
            onConfirm = { ids, percentages ->
                showSplitDialog = false
                viewModel.onSplitConfirmed(ids, percentages)
            },
        )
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
                state.isShared -> "Shared expense"
                state.isEditingExisting -> "Edit transaction"
                else -> "New transaction"
            },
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

        if (state.isShared) {
            state.splitInfo?.let { split ->
                SharedExpenseSummary(
                    split = split,
                    localDeviceId = state.profile.deviceId,
                    people = state.people,
                    outbox = state.outbox,
                )
            }

            if (editingSharedNote) {
                OutlinedTextField(
                    value = sharedNoteDraft,
                    onValueChange = { sharedNoteDraft = it.take(1000) },
                    label = { Text("Private note (optional)") },
                    supportingText = { Text("Only stored on this device.") },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )

                PetuPillButton(
                    text = if (state.isSaving) "Saving…" else "Save note",
                    onClick = {
                        viewModel.onNoteChanged(sharedNoteDraft)
                        viewModel.onSave()
                    },
                    enabled = state.canSave &&
                        sharedNoteDraft.trim() != state.note.trim(),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        sharedNoteDraft = state.note
                        editingSharedNote = false
                    },
                    enabled = !state.isSaving,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Cancel")
                }
            } else {
                if (state.note.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(text = "Private note")
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ) {
                            Text(
                                text = state.note,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                        }
                    }
                }

                PetuOutlinedPillButton(
                    text = if (state.note.isBlank()) "Add note" else "Edit note",
                    onClick = {
                        sharedNoteDraft = state.note
                        editingSharedNote = true
                    },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            state.reviewMessage?.let { reviewMessage ->
                PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        reviewMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.direction == Direction.DEBIT,
                    onClick = { viewModel.onDirectionSelected(Direction.DEBIT) },
                    enabled = !state.isSaving,
                    label = { Text("Spent") },
                )
                FilterChip(
                    selected = state.direction == Direction.CREDIT,
                    onClick = { viewModel.onDirectionSelected(Direction.CREDIT) },
                    enabled = !state.isSaving,
                    label = { Text("Received") },
                )
            }

            OutlinedTextField(
                value = state.amountText,
                onValueChange = viewModel::onAmountChanged,
                label = { Text("Amount (₹)") },
                singleLine = true,
                enabled = !state.isSaving,
                isError = state.needsReview && state.parsedAmountMinor == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.merchant,
                onValueChange = viewModel::onMerchantChanged,
                label = { Text("Title") },
                singleLine = true,
                enabled = !state.isSaving,
                isError = state.needsReview && state.merchant.isBlank(),
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Category")
                CategoryDropdownField(
                    selected = state.category,
                    enabled = !state.isSaving,
                    onSelected = viewModel::onCategorySelected,
                )
            }

            if (state.accounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(text = "Account")
                    AccountDropdownField(
                        accounts = state.accounts,
                        selectedId = state.accountId,
                        enabled = !state.isSaving,
                        onSelected = viewModel::onAccountSelected,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Date")
                PetuPillButton(
                    text = EDITOR_DATE_FORMAT.format(state.occurredAt.atZone(ZoneId.systemDefault())),
                    onClick = { showDatePicker = true },
                    enabled = !state.isSaving,
                )
            }

            if (state.direction == Direction.DEBIT && state.source != TxnSource.NEARBY_SPLIT) {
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

            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChanged,
                label = { Text("Note (optional)") },
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )

            PetuPillButton(
                text = if (state.isSaving) "Saving…" else if (state.isEditingExisting) "Save transaction" else "Add transaction",
                onClick = viewModel::onSave,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        state.sourceMessageBody?.let { sourceMessage ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Original transaction message")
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
private fun SharedExpenseSummary(
    split: SplitInfo,
    localDeviceId: String,
    people: List<SavedPerson>,
    outbox: List<com.example.petu.feature.finance.data.model.PendingSplit>,
) {
    val isSender = split.senderDeviceId == localDeviceId
    val counterpartyNames = split.participants
        .filterNot { it.deviceId == localDeviceId }
        .map { participant ->
            people.firstOrNull { it.deviceId == participant.deviceId }?.displayName ?: participant.name
        }
    PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isSender) {
                "Split with ${counterpartyNames.joinToString(", ")}"
            } else {
                "Shared by ${people.firstOrNull { it.deviceId == split.senderDeviceId }?.displayName ?: split.senderName}"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            "Original total ${formatMinorAsRupees(split.originalAmountMinor)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        split.participants.forEachIndexed { index, participant ->
            val person = people.firstOrNull { it.deviceId == participant.deviceId }
            val name = if (participant.deviceId == localDeviceId) "You" else person?.displayName ?: participant.name
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PetuAvatar(name, person?.photoBase64 ?: participant.photoBase64, size = 34.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium)
                    if (isSender && participant.deviceId != localDeviceId) {
                        val delivery = outbox.firstOrNull {
                            it.groupId == split.groupId && it.recipientDeviceId == participant.deviceId
                        }
                        Text(
                            if (delivery?.status == "DELIVERED") "Delivered" else delivery?.lastError ?: "Queued for delivery",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(formatMinorAsRupees(participant.amountMinor), style = MaterialTheme.typography.bodyMedium)
            }
            if (index != split.participants.lastIndex) PetuListDivider()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdownField(
    accounts: List<Account>,
    selectedId: Long?,
    enabled: Boolean,
    onSelected: (Long?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = accounts.firstOrNull { it.id == selectedId }?.name ?: "No account"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text("Account") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.Companion.PrimaryNotEditable, true)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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
    selected: Category,
    enabled: Boolean,
    onSelected: (Category) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) Category.entries else Category.entries.filter { it.label.contains(query, ignoreCase = true) }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = if (expanded) query else selected.label,
            onValueChange = {
                query = it
                expanded = true
            },
            enabled = enabled,
            label = { Text("Category") },
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.Companion.PrimaryEditable, true)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded && filtered.isNotEmpty(),
            onDismissRequest = {
                expanded = false
                query = ""
            },
        ) {
            filtered.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.label) },
                    onClick = {
                        onSelected(category)
                        query = ""
                        expanded = false
                    },
                )
            }
        }
    }
}
