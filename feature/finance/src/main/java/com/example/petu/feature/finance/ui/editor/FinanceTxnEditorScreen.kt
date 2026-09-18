package com.example.petu.feature.finance.ui.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.TxnSplitPlan
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.domain.nearby.NearbyPetuPeer
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val EDITOR_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceTxnEditorScreen(
    txnId: Long?,
    onNavigateBack: () -> Unit,
    viewModel: FinanceTxnEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()

    LaunchedEffect(txnId) { viewModel.load(txnId) }

    CollectEffects(viewModel) { effect ->
        when (effect) {
            FinanceTxnEditorEffect.NavigateBack -> onNavigateBack()
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        PetuDatePickerDialog(
            initialDate = uiState.occurredAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                viewModel.onDateSelected(date)
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PetuTopBar(
                title = if (uiState.isEditingExisting) "Edit transaction" else "New transaction",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.isEditingExisting) {
                        IconButton(onClick = viewModel::onDeleteClicked) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete transaction", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )

            uiState.reviewMessage?.let { reviewMessage ->
                PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = reviewMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = uiState.direction == Direction.DEBIT,
                    onClick = { viewModel.onDirectionSelected(Direction.DEBIT) },
                    label = { Text("Spent") },
                )
                FilterChip(
                    selected = uiState.direction == Direction.CREDIT,
                    onClick = { viewModel.onDirectionSelected(Direction.CREDIT) },
                    label = { Text("Received") },
                )
            }

            OutlinedTextField(
                value = uiState.amountText,
                onValueChange = viewModel::onAmountChanged,
                label = { Text("Amount (₹)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = uiState.merchant,
                onValueChange = viewModel::onMerchantChanged,
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Category")
                CategoryDropdownField(selected = uiState.category, onSelected = viewModel::onCategorySelected)
            }

            if (uiState.accounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(text = "Account")
                    AccountDropdownField(
                        accounts = uiState.accounts,
                        selectedId = uiState.accountId,
                        onSelected = viewModel::onAccountSelected,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Date")
                PetuPillButton(
                    text = EDITOR_DATE_FORMAT.format(uiState.occurredAt.atZone(java.time.ZoneId.systemDefault())),
                    onClick = { showDatePicker = true },
                )
            }

            OutlinedTextField(
                value = uiState.note,
                onValueChange = viewModel::onNoteChanged,
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            NearbySplitSection(
                nearbyPeers = uiState.nearbyPeers,
                plan = uiState.splitPlan,
                amountText = uiState.amountText,
                onPeerToggled = viewModel::onSplitPeerToggled,
                onPercentChanged = viewModel::onSplitPercentChanged,
                onSplitEqually = viewModel::onSplitEqually,
            )

            Button(
                onClick = viewModel::onSave,
                enabled = uiState.canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (uiState.isEditingExisting) "Save" else "Add transaction")
            }

            val sourceMessageBody = uiState.sourceMessageBody
            if (sourceMessageBody != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(text = "Original message")
                    PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = sourceMessageBody, style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
                    }
                }
            }
        }
    }
}


@Composable
private fun NearbySplitSection(
    nearbyPeers: List<NearbyPetuPeer>,
    plan: TxnSplitPlan,
    amountText: String,
    onPeerToggled: (NearbyPetuPeer) -> Unit,
    onPercentChanged: (String, String) -> Unit,
    onSplitEqually: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(text = "Split nearby")
        PetuOutlineCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Group,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Petu users on this network", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "No account needed. Keep Petu open on both devices to discover each other.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                    )
                }
            }

            val selectedById = plan.peers.associateBy { it.peerId }
            val nearbyIds = nearbyPeers.mapTo(mutableSetOf()) { it.id }
            val displayedPeers = buildList {
                plan.peers.forEach { add(NearbyPetuPeer(it.peerId, it.displayName)) }
                nearbyPeers.filterNot { it.id in selectedById }.forEach { add(it) }
            }

            if (displayedPeers.isEmpty()) {
                Text(
                    "No other Petu users found on the local network.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            } else {
                displayedPeers.forEach { peer ->
                    val selectedShare = selectedById[peer.id]
                    PetuListDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = selectedShare != null,
                            onCheckedChange = { onPeerToggled(peer) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(peer.displayName, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (peer.id in nearbyIds) "Nearby now" else "Saved split · not currently nearby",
                                style = MaterialTheme.typography.bodySmall,
                                color = PetuInkMuted,
                            )
                        }
                        if (selectedShare != null) {
                            OutlinedTextField(
                                value = selectedShare.percent.toString(),
                                onValueChange = { onPercentChanged(peer.id, it) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                suffix = { Text("%") },
                                modifier = Modifier.width(96.dp),
                            )
                        }
                    }
                }
            }

            if (plan.peers.isNotEmpty()) {
                PetuListDivider()
                val amountMinor = ((amountText.toDoubleOrNull() ?: 0.0) * 100).toLong()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Column {
                        Text("You", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${plan.selfPercent}% · ${formatMinorAsRupees(amountMinor * plan.selfPercent / 100)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PetuInkMuted,
                        )
                    }
                    TextButton(onClick = onSplitEqually) { Text("Split equally") }
                }
            }
        }
    }
}

/** A dropdown over the user's accounts - replaces an earlier horizontally-scrolling chip row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdownField(
    accounts: List<Account>,
    selectedId: Long?,
    onSelected: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = accounts.firstOrNull { it.id == selectedId }?.name.orEmpty()

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.Companion.PrimaryEditable, true)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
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

/**
 * A type-to-filter dropdown over all 18 [Category] values - replaces an earlier
 * horizontally-scrolling chip row that only showed a few categories at a time with no
 * way to see the rest without scrolling blind.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdownField(
    selected: Category,
    onSelected: (Category) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) {
            Category.entries
        } else {
            Category.entries.filter { it.label.contains(query, ignoreCase = true) }
        }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = if (expanded) query else selected.label,
            onValueChange = {
                query = it
                expanded = true
            },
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
