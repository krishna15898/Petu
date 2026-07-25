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
import androidx.compose.material.icons.filled.Inbox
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.AccountType
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.label
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun FinanceHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToEditor: () -> Unit,
    onNavigateToReviewQueue: () -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: FinanceHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var showNewAccountDialog by remember { mutableStateOf(false) }

    if (showNewAccountDialog || editingAccount != null) {
        AccountEditDialog(
            existing = editingAccount,
            onDismiss = {
                showNewAccountDialog = false
                editingAccount = null
            },
            onSave = { account ->
                viewModel.onAccountUpsert(account)
                showNewAccountDialog = false
                editingAccount = null
            },
            onArchive = { id ->
                viewModel.onAccountArchive(id)
                editingAccount = null
            },
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PetuTopBar(
                title = "Finance",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onNavigateToReviewQueue) {
                        Icon(Icons.Filled.Inbox, contentDescription = "Review queue")
                    }
                    IconButton(onClick = onNavigateToSources) {
                        Icon(Icons.Filled.Settings, contentDescription = "Sources")
                    }
                },
            )

            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(text = "Net worth")
                Text(
                    text = formatMinorAsRupees(uiState.netWorthMinor),
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionLabel(text = if (uiState.period == Period.WEEK) "This week's spend" else "This month's spend")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = uiState.period == Period.WEEK,
                            onClick = { viewModel.onPeriodSelected(Period.WEEK) },
                            label = { Text("Week") },
                        )
                        FilterChip(
                            selected = uiState.period == Period.MONTH,
                            onClick = { viewModel.onPeriodSelected(Period.MONTH) },
                            label = { Text("Month") },
                        )
                    }
                }
                Text(
                    text = formatMinorAsRupees(uiState.periodSpendMinor),
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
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
                                        .background(AppTints.Finance.accent, RoundedCornerShape(3.dp)),
                                )
                            }
                        }
                    }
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
                            TxnRow(txn)
                            if (index != uiState.recentTxns.lastIndex) PetuListDivider()
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(text = "Accounts")
                PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    uiState.accounts.forEach { account ->
                        PetuListRow(
                            title = account.name,
                            subtitle = account.type.name.lowercase().replaceFirstChar { it.uppercase() },
                            onClick = { editingAccount = account },
                            trailing = { Text(formatMinorAsRupees(account.balanceMinor), style = MaterialTheme.typography.bodyMedium) },
                        )
                        PetuListDivider()
                    }
                    PetuListRow(
                        title = "Add account",
                        onClick = { showNewAccountDialog = true },
                    )
                }
            }
        }
    }
}

private val TXN_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
private fun TxnRow(txn: Txn) {
    val signedAmount = (if (txn.direction == Direction.CREDIT) "+" else "-") + formatMinorAsRupees(txn.amountMinor)
    val dateAndSource = "${txn.category.label} · ${TXN_DATE_FORMAT.format(txn.occurredAt.atZone(ZoneId.systemDefault()))}" +
        (txn.source.badgeLabel?.let { " · $it" } ?: "")
    PetuListRow(
        title = txn.merchant,
        subtitle = dateAndSource,
        trailing = {
            Text(
                text = signedAmount,
                style = MaterialTheme.typography.bodyMedium,
                color = if (txn.direction == Direction.CREDIT) AppTints.Finance.onContainer else MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

@Composable
private fun AccountEditDialog(
    existing: Account?,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit,
    onArchive: (Long) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: AccountType.BANK) }
    var balanceText by remember { mutableStateOf(existing?.let { (it.balanceMinor / 100.0).toString() }.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add account" else "Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountType.entries.forEach { candidate ->
                        FilterChip(
                            selected = type == candidate,
                            onClick = { type = candidate },
                            label = { Text(candidate.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("Balance (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existing != null) {
                    TextButton(onClick = { onArchive(existing.id) }) { Text("Archive account") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val balanceMinor = ((balanceText.toDoubleOrNull() ?: 0.0) * 100).toLong()
                    onSave(
                        Account(
                            id = existing?.id ?: 0,
                            name = name.trim(),
                            type = type,
                            balanceMinor = balanceMinor,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
