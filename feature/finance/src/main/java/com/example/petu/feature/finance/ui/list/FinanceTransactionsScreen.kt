package com.example.petu.feature.finance.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.split.splitInfoOrNull
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.data.model.categoryLabel
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees

@Composable
fun FinanceTransactionsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditor: (Long) -> Unit,
    initialCategory: String? = null,
    viewModel: FinanceTransactionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(initialCategory) {
        viewModel.onCategoryFilterSelected(initialCategory)
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete transactions") },
            text = { Text("Delete ${uiState.selectedIds.size} selected transaction(s)? This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onDeleteSelectedClicked()
                    showDeleteConfirm = false
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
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
                .padding(top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(
                title = if (uiState.isSelectionMode) "${uiState.selectedIds.size} selected" else "Transactions",
                onNavigateBack = if (uiState.isSelectionMode) { { viewModel.onSelectionCleared() } } else onNavigateBack,
                actions = {
                    if (uiState.isSelectionMode) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )

            if (!uiState.isSelectionMode) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    label = { Text("Search transaction") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                CategoryFilterDropdown(
                    selected = uiState.categoryFilter,
                    categories = uiState.availableCategoryLabels,
                    onSelected = viewModel::onCategoryFilterSelected,
                )
            }

            val visible = uiState.visibleTxns
            if (visible.isEmpty()) {
                Text(
                    text = "No transactions match.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    visible.forEachIndexed { index, txn ->
                        TransactionRow(
                            txn = txn,
                            people = uiState.people,
                            isSelectionMode = uiState.isSelectionMode,
                            selected = txn.id in uiState.selectedIds,
                            onClick = {
                                if (uiState.isSelectionMode) viewModel.onSelectionToggled(txn.id) else onNavigateToEditor(txn.id)
                            },
                            onLongClick = { viewModel.onSelectionStarted(txn.id) },
                        )
                        if (index != visible.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryFilterDropdown(
    selected: String?,
    categories: List<String>,
    onSelected: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected ?: "All categories",
            onValueChange = {},
            readOnly = true,
            label = { Text("Category") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.Companion.PrimaryEditable, true)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("All categories") },
                onClick = {
                    onSelected(null)
                    expanded = false
                },
            )
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category) },
                    onClick = {
                        onSelected(category)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun TransactionRow(
    txn: Txn,
    people: List<SavedPerson>,
    isSelectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val signedAmount = (if (txn.direction == Direction.CREDIT) "+" else "-") + formatMinorAsRupees(txn.amountMinor)
    val split = txn.splitInfoOrNull()
    val splitLabel = when {
        split == null -> null
        txn.source == TxnSource.NEARBY_SPLIT -> {
            val sender = people.firstOrNull { it.deviceId == split.senderDeviceId }?.displayName ?: split.senderName
            "From $sender"
        }
        else -> {
            val names = split.participants
                .filterNot { it.deviceId == split.senderDeviceId }
                .map { participant -> people.firstOrNull { it.deviceId == participant.deviceId }?.displayName ?: participant.name }
            "Split with ${names.joinToString(", ")}"
        }
    }
    val subtitle = buildString {
        append(txn.categoryLabel)
        if (txn.needsReview) append(" · Needs review")
        if (splitLabel != null) append(" · $splitLabel")
        when (txn.aiAnalysisStatus) {
            "PENDING", "RUNNING" -> append(" · Analyzing locally…")
            "FAILED" -> append(" · Local analysis failed")
        }
    }
    val date = txn.occurredAt.atZone(java.time.ZoneId.systemDefault())
    PetuListRow(
        title = txn.merchant.ifBlank { "Unknown transaction" },
        subtitle = subtitle,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = if (isSelectionMode) {
            { Checkbox(checked = selected, onCheckedChange = { onClick() }) }
        } else {
            {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(42.dp),
                ) {
                    Text(
                        date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        date.month.name.take(3).lowercase().replaceFirstChar { it.titlecase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = PetuInkMuted,
                    )
                }
            }
        },
        trailing = {
            Text(
                text = signedAmount,
                style = MaterialTheme.typography.bodyMedium,
                color = if (txn.direction == Direction.CREDIT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

