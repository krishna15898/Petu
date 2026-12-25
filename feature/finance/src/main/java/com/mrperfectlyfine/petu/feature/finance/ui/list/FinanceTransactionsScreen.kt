package com.mrperfectlyfine.petu.feature.finance.ui.list

import androidx.compose.foundation.layout.imePadding

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuMonthHeader
import com.mrperfectlyfine.petu.core.designsystem.components.petuMonthSwipe
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.ui.components.DeleteTransactionDialog
import com.mrperfectlyfine.petu.feature.finance.ui.components.FinanceTransactionRow
import com.mrperfectlyfine.petu.feature.finance.ui.components.SwipeToDeleteTransaction
import com.mrperfectlyfine.petu.feature.finance.ui.formatFinanceHistoryMonth

@Composable
fun FinanceTransactionsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditor: (Long) -> Unit,
    viewModel: FinanceTransactionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var deleteTxnId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    var displayedMonth by remember { mutableStateOf(uiState.selectedMonth) }
    val locale = LocalConfiguration.current.locales[0]
    val filterMinWidth = 180.dp * LocalDensity.current.fontScale

    LaunchedEffect(uiState.selectedMonth) {
        if (displayedMonth != uiState.selectedMonth) {
            displayedMonth = uiState.selectedMonth
            showDeleteConfirm = false
            deleteTxnId = null
            scrollState.scrollTo(0)
        }
    }

    uiState.visibleTxns.firstOrNull { it.id == deleteTxnId }?.let { txn ->
        DeleteTransactionDialog(txn, onDismiss = { deleteTxnId = null }, onConfirm = {
            deleteTxnId = null
            viewModel.onDeleteTransaction(txn.id)
        })
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete transactions") },
            text = { Text("Delete ${uiState.selectedIds.size} selected transaction(s)? This can't be undone.") },
            confirmButton = {
                PetuActionButton(onClick = {
                    viewModel.onDeleteSelectedClicked()
                    showDeleteConfirm = false
                }, style = PetuActionStyle.Destructive) { Text("Delete") }
            },
            dismissButton = {
                PetuActionButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize().imePadding()
                .verticalScroll(scrollState)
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

            PetuMonthHeader(
                monthLabel = formatFinanceHistoryMonth(uiState.selectedMonth, locale),
                onPrevious = viewModel::onPreviousMonth,
                onNext = viewModel::onNextMonth,
                modifier = Modifier.petuMonthSwipe(
                    onPrevious = viewModel::onPreviousMonth,
                    onNext = viewModel::onNextMonth,
                ),
            )

            if (!uiState.isSelectionMode) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    label = { Text("Search transaction") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TransactionFilterDropdown(
                        label = "Category",
                        selectedLabel = uiState.categoryFilter ?: "All categories",
                        options = listOf<Pair<String?, String>>(null to "All categories") +
                            uiState.availableCategoryLabels.map { it to it },
                        onSelected = viewModel::onCategoryFilterSelected,
                        modifier = Modifier.widthIn(min = filterMinWidth).weight(1f),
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
                        modifier = Modifier.widthIn(min = filterMinWidth).weight(1f),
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
                        key(txn.id) {
                            val row: @Composable (Modifier) -> Unit = { rowModifier ->
                                FinanceTransactionRow(
                                    txn = txn,
                                    people = uiState.people,
                                    isSelectionMode = uiState.isSelectionMode,
                                    selected = txn.id in uiState.selectedIds,
                                    onClick = {
                                        if (uiState.isSelectionMode) viewModel.onSelectionToggled(txn.id) else onNavigateToEditor(txn.id)
                                    },
                                    onLongClick = { viewModel.onSelectionStarted(txn.id) },
                                    modifier = rowModifier,
                                )
                            }
                            if (uiState.isSelectionMode) {
                                row(Modifier)
                            } else {
                                SwipeToDeleteTransaction(onRequestDelete = { deleteTxnId = txn.id }, content = row)
                            }
                        }
                        if (index != visible.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> TransactionFilterDropdown(
    label: String, selectedLabel: String, options: List<Pair<T, String>>, onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    PetuSelectField(label, selectedLabel, modifier) { close ->
        options.forEach { (value, text) ->
            PetuSelectOption(text, selected = text == selectedLabel, onClick = { onSelected(value); close() })
        }
    }
}

private fun Account.filterLabel(): String = buildString {
    append(name)
    accountTail?.takeIf { it.isNotBlank() && !name.contains(it) }?.let { append(" · •$it") }
    if (isArchived) append(" (archived)")
}
