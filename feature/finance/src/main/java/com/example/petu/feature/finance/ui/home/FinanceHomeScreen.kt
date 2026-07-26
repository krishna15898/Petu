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
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.label

@Composable
fun FinanceHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToEditor: () -> Unit,
    onNavigateToEditTxn: (Long) -> Unit,
    onNavigateToReviewQueue: () -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: FinanceHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()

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
                title = "Spends",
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
                SectionLabel(text = "This month's spend")
                Text(
                    text = formatMinorAsRupees(uiState.monthSpendMinor),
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
                                trailing = { Text(formatMinorAsRupees(account.balanceMinor), style = MaterialTheme.typography.bodyMedium) },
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
    }
    PetuListRow(
        title = txn.merchant.ifBlank { "Unknown transaction" },
        subtitle = subtitle,
        onClick = onClick,
        trailing = {
            Text(
                text = signedAmount,
                style = MaterialTheme.typography.bodyMedium,
                color = if (txn.direction == Direction.CREDIT) AppTints.Finance.onContainer else MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}
