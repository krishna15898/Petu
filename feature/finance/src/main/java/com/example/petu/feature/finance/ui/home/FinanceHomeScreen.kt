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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.domain.ai.background.FinanceAiJobState
import com.example.petu.feature.finance.domain.split.SplitTransfer
import com.example.petu.feature.finance.domain.split.splitInfoOrNull
import com.example.petu.feature.finance.domain.split.splitJson

@Composable
fun FinanceHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: (Category?) -> Unit,
    onNavigateToEditor: () -> Unit,
    onNavigateToEditTxn: (Long) -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: FinanceHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var editingAccount by remember { mutableStateOf<Account?>(null) }

    editingAccount?.let { account ->
        AccountEditDialog(
            account = account,
            onSave = { name ->
                viewModel.onAccountSaved(account, name)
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
                        color = if (uiState.periodSelection.isCurrent) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else {
                            PetuInkMuted
                        },
                        modifier = Modifier.clickable(onClick = viewModel::onNextPeriod),
                    )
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
                                    .clickable { onNavigateToTransactions(entry.category) }
                                    .padding(vertical = 4.dp),
                            ) {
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
                    TextButton(onClick = { onNavigateToTransactions(null) }) { Text("View all") }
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
                            val accountName = uiState.accounts.firstOrNull { it.id == txn.accountId }?.name
                            TxnRow(
                                txn,
                                accountName = accountName,
                                people = uiState.people,
                                aiState = uiState.aiJobStates[txn.id],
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
                        TextButton(onClick = viewModel::retrySharedExpenses) { Text("Retry") }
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
                                    if (item.status == "NEEDS_REPAIR") "Delivery paused" else "Waiting to reconnect",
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

            if (uiState.accounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(text = "Accounts")
                    PetuOutlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        uiState.accounts.forEachIndexed { index, account ->
                            PetuListRow(
                                title = account.name,
                                subtitle = buildString {
                                    append(account.type.name.lowercase().replaceFirstChar { it.uppercase() })
                                    account.accountTail?.let { append(" · •$it") }
                                },
                                onClick = { editingAccount = account },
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
private fun TxnRow(
    txn: Txn,
    accountName: String?,
    people: List<SavedPerson>,
    aiState: FinanceAiJobState?,
    onClick: () -> Unit,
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
                .map { participant ->
                    people.firstOrNull { it.deviceId == participant.deviceId }?.displayName ?: participant.name
                }
            "Split with ${names.joinToString(", ")}"
        }
    }
    val subtitle = buildString {
        append(txn.category.label)
        if (accountName != null) append(" · $accountName")
        if (txn.needsReview) append(" · Needs review")
        when (aiState) {
            FinanceAiJobState.PENDING, FinanceAiJobState.PROCESSING -> append(" · Analyzing locally…")
            FinanceAiJobState.FAILED -> append(" · AI analysis failed")
            null -> Unit
        }
        if (splitLabel != null) append(" · $splitLabel")
    }
    PetuListRow(
        title = txn.merchant.ifBlank { "Unknown transaction" },
        subtitle = subtitle,
        onClick = onClick,
        trailing = {
            Text(
                text = signedAmount,
                style = MaterialTheme.typography.bodyMedium,
                color = if (txn.direction == Direction.CREDIT) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        },
    )
}

/** Lets the user give an auto-detected account/card a friendly name without editing balances. */
@Composable
private fun AccountEditDialog(
    account: Account,
    onSave: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(account.id) { mutableStateOf(account.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    placeholder = { Text("e.g. SBI Card") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                account.accountTail?.let { tail ->
                    Text(
                        text = "This keeps the detected account/card ending •$tail linked to future transactions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim().ifBlank { account.name }) },
                enabled = name.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
