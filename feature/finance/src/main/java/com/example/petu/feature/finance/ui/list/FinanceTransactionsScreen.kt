package com.example.petu.feature.finance.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.ui.components.FinanceTransactionRow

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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TransactionFilterDropdown(
                        label = "Category",
                        selectedLabel = uiState.categoryFilter ?: "All categories",
                        options = listOf<Pair<String?, String>>(null to "All categories") +
                            uiState.availableCategoryLabels.map { it to it },
                        onSelected = viewModel::onCategoryFilterSelected,
                        modifier = Modifier.weight(1f),
                    )
                    val accountOptions = listOf<Pair<TransactionAccountFilter, String>>(
                        TransactionAccountFilter.All to "All accounts",
                        TransactionAccountFilter.Unassigned to "No account",
                    ) + uiState.accounts.map { TransactionAccountFilter.Assigned(it.id) to it.filterLabel() }
                    TransactionFilterDropdown(
                        label = "Account",
                        selectedLabel = accountOptions.firstOrNull { it.first == uiState.accountFilter }?.second ?: "Account",
                        options = accountOptions,
                        onSelected = viewModel::onAccountFilterSelected,
                        modifier = Modifier.weight(1f),
                    )
                }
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
                        FinanceTransactionRow(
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
private fun <T> TransactionFilterDropdown(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
                .heightIn(min = 64.dp),
            shape = MaterialTheme.shapes.extraSmall,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        selectedLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
        }
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            matchTextFieldWidth = false,
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelected(value)
                        expanded = false
                    },
                )
            }
        }
    }
}

private fun Account.filterLabel(): String = buildString {
    append(name)
    accountTail?.takeIf { it.isNotBlank() && !name.contains(it) }?.let { append(" · •$it") }
    if (isArchived) append(" (archived)")
}
