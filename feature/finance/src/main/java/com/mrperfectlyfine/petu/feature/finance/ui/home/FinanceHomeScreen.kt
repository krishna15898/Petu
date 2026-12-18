package com.mrperfectlyfine.petu.feature.finance.ui.home

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.petuMonthSwipe
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.finance.data.db.displayLabel
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitTransfer
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitJson
import com.mrperfectlyfine.petu.feature.finance.ui.components.DeleteTransactionDialog
import com.mrperfectlyfine.petu.feature.finance.ui.components.FinanceTransactionRow
import com.mrperfectlyfine.petu.feature.finance.ui.components.SwipeToDeleteTransaction
import java.time.YearMonth

@Composable
fun FinanceHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: (String?, YearMonth) -> Unit,
    onNavigateToEditor: () -> Unit,
    onNavigateToEditTxn: (Long) -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: FinanceHomeViewModel = hiltViewModel(),
    onNavigateToSettlements: () -> Unit = {},
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var showingPending by rememberSaveable { mutableStateOf(false) }
    var showingCategories by rememberSaveable { mutableStateOf(false) }
    var deleteTxnId by rememberSaveable { mutableStateOf<Long?>(null) }
    uiState.recentTxns.firstOrNull { it.id == deleteTxnId }?.let { txn ->
        DeleteTransactionDialog(txn, onDismiss = { deleteTxnId = null }, onConfirm = {
            deleteTxnId = null
            viewModel.onDeleteTransaction(txn.id)
        })
    }
    if (showingPending || showingCategories) {
        BackHandler { showingPending = false; showingCategories = false }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PetuTopBar(if (showingPending) "Pending sync" else "Category breakdown", onNavigateBack = { showingPending = false; showingCategories = false })
            if (showingPending) {
                PetuActionButton(onClick = viewModel::retrySharedExpenses) { Text("Retry sync") }
                if (uiState.pendingExpenses.isEmpty()) Text("No transactions pending sync.")
                uiState.pendingExpenses.forEach { expense ->
                    PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                        PetuListRow(title = expense.txn.merchant, onClick = { onNavigateToEditTxn(expense.txn.id) },
                            trailing = { Text(formatMinorAsRupees(expense.txn.originalAmountMinor ?: expense.txn.amountMinor)) })
                        expense.deliveries.forEach { delivery ->
                            val person = uiState.people.firstOrNull { it.deviceId == delivery.recipientDeviceId }
                            Text("To ${person?.displayName ?: "saved person"} · ${delivery.lastError ?: "Waiting to reconnect"}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Text(uiState.periodLabel, style = MaterialTheme.typography.titleMedium)
                val categories = uiState.categoryTotals.filter { it.total != 0L }
                if (categories.isEmpty()) Text("No spending for this month.")
                PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                    categories.forEachIndexed { index, entry ->
                        PetuListRow(title = entry.displayLabel, onClick = { onNavigateToTransactions(entry.displayLabel, uiState.selectedMonth) },
                            trailing = { Text(formatMinorAsRupees(entry.total)) })
                        if (index != categories.lastIndex) PetuListDivider()
                    }
                }
            }
        }
        return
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(
                title = "Spends",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onNavigateToSources) {
                        Icon(Icons.Filled.Settings, contentDescription = "Sources")
                    }
                },
            )

            PetuOutlineCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .petuMonthSwipe(
                        onPrevious = viewModel::onPreviousPeriod,
                        onNext = viewModel::onNextPeriod,
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = viewModel::onPreviousPeriod) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", tint = PetuInkMuted)
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SectionLabel(text = uiState.periodLabel)
                    }
                    IconButton(onClick = viewModel::onNextPeriod, enabled = !uiState.periodSelection.isCurrent) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month")
                    }
                }

                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "View category breakdown") { showingCategories = true }.padding(top = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatMinorAsRupees(uiState.periodSpendMinor),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }

                if (uiState.categoryTotals.isNotEmpty()) {
                    val maxTotal = uiState.categoryTotals.maxOf { it.total }.coerceAtLeast(1)
                    Column(modifier = Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.categoryTotals.take(5).forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToTransactions(entry.displayLabel, uiState.selectedMonth) }
                                    .padding(vertical = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(text = entry.displayLabel, style = MaterialTheme.typography.bodySmall)
                                    Text(text = formatMinorAsRupees(entry.total), style = MaterialTheme.typography.bodySmall)
                                }
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .fillMaxWidth(entry.total.toFloat() / maxTotal.toFloat())
                                        .height(6.dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No spending in this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }

            PetuPillButton(text = "Add transaction", onClick = onNavigateToEditor, modifier = Modifier.fillMaxWidth())

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel(text = "Recent transactions", modifier = Modifier.weight(1f))
                    PetuActionButton(onClick = { onNavigateToTransactions(null, uiState.selectedMonth) }) { Text("View all") }
                }
                if (uiState.recentTxns.isEmpty()) {
                    Text(
                        text = "No transactions yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                    )
                } else {
                    PetuOutlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        uiState.recentTxns.forEachIndexed { index, txn ->
                            key(txn.id) {
                                SwipeToDeleteTransaction(onRequestDelete = { deleteTxnId = txn.id }) { rowModifier ->
                                    FinanceTransactionRow(
                                        txn = txn,
                                        people = uiState.people,
                                        onClick = { onNavigateToEditTxn(txn.id) },
                                        modifier = rowModifier,
                                    )
                                }
                            }
                            if (index != uiState.recentTxns.lastIndex) PetuListDivider()
                        }
                    }
                }
            }

            if (uiState.outbox.any { it.status != "DELIVERED" }) {
                PetuOutlinedPillButton(
                    text = "Pending sync (${uiState.pendingExpenses.size})",
                    onClick = { showingPending = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PetuOutlinedPillButton(
                text = "Pending settlements",
                onClick = onNavigateToSettlements,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
