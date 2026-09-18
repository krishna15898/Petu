package com.example.petu.feature.finance.ui.home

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSplitCodec
import com.example.petu.feature.finance.data.model.label

@Composable
fun FinanceHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToEditor: () -> Unit,
    onNavigateToEditTxn: (Long) -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: FinanceHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    var editingAccount by remember { mutableStateOf<Account?>(null) }

    editingAccount?.let { account ->
        AccountEditDialog(
            account = account,
            onSave = { name, balanceMinor ->
                viewModel.onAccountSaved(account, name, balanceMinor)
                editingAccount = null
            },
            onDismiss = { editingAccount = null },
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

            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "‹",
                        fontSize = 22.sp,
                        color = PetuInkMuted,
                        modifier = Modifier.clickable(onClick = viewModel::onPreviousPeriod),
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SectionLabel(text = uiState.periodLabel)
                    }
                    Text(
                        text = "›",
                        fontSize = 22.sp,
                        color = if (uiState.periodSelection.isCurrent) MaterialTheme.colorScheme.outlineVariant else PetuInkMuted,
                        modifier = Modifier.clickable(onClick = viewModel::onNextPeriod),
                    )
                }
                Text(
                    text = formatMinorAsRupees(uiState.periodSpendMinor),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = uiState.periodSelection.period == SpendPeriod.WEEK,
                        onClick = { viewModel.onPeriodTypeSelected(SpendPeriod.WEEK) },
                        label = { Text("Week") },
                    )
                    FilterChip(
                        selected = uiState.periodSelection.period == SpendPeriod.MONTH,
                        onClick = { viewModel.onPeriodTypeSelected(SpendPeriod.MONTH) },
                        label = { Text("Month") },
                    )
                }
                if (uiState.categoryTotals.isNotEmpty()) {
                    val maxTotal = uiState.categoryTotals.maxOf { it.total }.coerceAtLeast(1)
                    Column(modifier = Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        uiState.categoryTotals.take(5).forEach { entry ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(text = entry.category.label, style = MaterialTheme.typography.bodySmall)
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
                        text = "No spending in this period.",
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
                ) {
                    SectionLabel(text = "Recent transactions")
                    TextButton(onClick = onNavigateToTransactions) { Text("View all") }
                }
                if (uiState.recentTxns.isEmpty()) {
                    Text(
                        text = "No transactions yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                    )
                } else {
                    PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        uiState.recentTxns.forEachIndexed { index, txn ->
                            val accountName = uiState.accounts.firstOrNull { it.id == txn.accountId }?.name
                            TxnRow(txn, accountName = accountName, onClick = { onNavigateToEditTxn(txn.id) })
                            if (index != uiState.recentTxns.lastIndex) PetuListDivider()
                        }
                    }
                }
            }

            if (uiState.accounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(text = "Accounts")
                    PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        uiState.accounts.forEachIndexed { index, account ->
                            PetuListRow(
                                title = account.name,
                                subtitle = account.type.name.lowercase().replaceFirstChar { it.uppercase() },
                                onClick = { editingAccount = account },
                                trailing = {
                                    Text(
                                        text = if (account.balanceSetAt != null) formatMinorAsRupees(account.balanceMinor) else "Unknown",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (account.balanceSetAt != null) MaterialTheme.colorScheme.onSurface else PetuInkMuted,
                                    )
                                },
                            )
                            if (index != uiState.accounts.lastIndex) PetuListDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TxnRow(txn: Txn, accountName: String?, onClick: () -> Unit) {
    val signedAmount = (if (txn.direction == Direction.CREDIT) "+" else "-") + formatMinorAsRupees(txn.amountMinor)
    val subtitle = buildString {
        append(txn.category.label)
        if (accountName != null) append(" · $accountName")
        if (txn.needsReview) append(" · Needs review")
        TxnSplitCodec.decode(txn.splitPlanJson)?.takeIf { it.isSplit }?.let {
            append(" · Split ${it.peers.size + 1} ways")
        }
    }
    PetuListRow(
        title = txn.merchant.ifBlank { "Unknown transaction" },
        subtitle = subtitle,
        onClick = onClick,
        trailing = {
            Text(
                text = signedAmount,
                style = MaterialTheme.typography.bodyMedium,
                color = if (txn.direction == Direction.CREDIT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

/** The only way to correct an account's name/balance now that neither is guaranteed accurate from parsed messages alone (see Account.balanceSetAt). */
@Composable
private fun AccountEditDialog(
    account: Account,
    onSave: (name: String, balanceMinor: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(account.id) { mutableStateOf(account.name) }
    var balanceText by remember(account.id) { mutableStateOf((account.balanceMinor / 100).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { text -> balanceText = text.filter { it.isDigit() } },
                    label = { Text("Balance (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim().ifBlank { account.name }, (balanceText.toLongOrNull() ?: 0) * 100) },
                enabled = name.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
