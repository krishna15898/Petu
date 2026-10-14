package com.example.petu.feature.finance.ui.home

import com.example.petu.core.designsystem.components.PetuActionButton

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
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.petuMonthSwipe
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.db.displayLabel
import com.example.petu.feature.finance.domain.split.SplitTransfer
import com.example.petu.feature.finance.domain.split.splitJson
import com.example.petu.feature.finance.ui.components.FinanceTransactionRow
import java.time.YearMonth

@Composable
fun FinanceHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: (String?, YearMonth) -> Unit,
    onNavigateToEditor: () -> Unit,
    onNavigateToEditTxn: (Long) -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: FinanceHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    uiState.budgetEditor?.let { editor ->
        AlertDialog(
            onDismissRequest = viewModel::dismissBudget,
            title = { Text("Monthly budget") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("One limit for each month.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = editor.amount, onValueChange = viewModel::changeBudgetAmount,
                        label = { Text("Amount (₹)") }, singleLine = true, enabled = !editor.saving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = editor.error != null, modifier = Modifier.fillMaxWidth(),
                    )
                    editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (uiState.monthlyBudgetMinor != null) PetuActionButton(
                        onClick = { viewModel.saveBudget(remove = true) }, enabled = !editor.saving,
                    ) { Text("Remove budget") }
                }
            },
            confirmButton = { PetuActionButton(onClick = { viewModel.saveBudget() }, enabled = !editor.saving) {
                Text(if (editor.saving) "Saving…" else "Save")
            } },
            dismissButton = { PetuActionButton(onClick = viewModel::dismissBudget, enabled = !editor.saving) { Text("Cancel") } },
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
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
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

            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Monthly budget", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        PetuActionButton(onClick = viewModel::editBudget, enabled = uiState.budgetLoaded) {
                            Text(if (uiState.monthlyBudgetMinor == null) "Set budget" else "Edit")
                        }
                    }
                    uiState.monthlyBudgetMinor?.let { limit ->
                        val spent = uiState.periodSpendMinor
                        Text("${formatMinorAsRupees(spent)} of ${formatMinorAsRupees(limit)} spent")
                        LinearProgressIndicator(progress = { (spent.toDouble() / limit).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (spent > limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        Text(if (spent > limit) "${formatMinorAsRupees(spent - limit)} over budget"
                            else "${formatMinorAsRupees(limit - spent)} remaining",
                            color = if (spent > limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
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
                            FinanceTransactionRow(
                                txn = txn,
                                people = uiState.people,
                                onClick = { onNavigateToEditTxn(txn.id) },
                            )
                            if (index != uiState.recentTxns.lastIndex) PetuListDivider()
                        }
                    }
                }
            }

            val pendingShares = uiState.outbox.filterNot { it.status == "DELIVERED" }
            if (pendingShares.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel(text = "Shared expense sync", modifier = Modifier.weight(1f))
                        PetuActionButton(onClick = viewModel::retrySharedExpenses) { Text("Retry") }
                    }
                    PetuOutlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        pendingShares.forEachIndexed { index, item ->
                            val person = uiState.people.firstOrNull { it.deviceId == item.recipientDeviceId }
                            val transfer = remember(item.payloadJson) {
                                runCatching {
                                    splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson)
                                }.getOrNull()
                            }
                            val amount = transfer?.split?.participants
                                ?.firstOrNull { it.deviceId == item.recipientDeviceId }
                                ?.amountMinor

                            PetuListRow(
                                title = transfer?.merchant?.ifBlank { "Shared expense" } ?: "Shared expense",
                                subtitle = "To ${person?.displayName ?: "saved person"} · " +
                                    if (item.status == "NEEDS_REPAIR") "Delivery paused" else item.lastError ?: "Waiting to reconnect",
                                trailing = {
                                    if (amount != null) {
                                        Text(
                                            text = formatMinorAsRupees(amount),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                },
                            )
                            if (index != pendingShares.lastIndex) PetuListDivider()
                        }
                    }
                }
            }


        }
    }
}
