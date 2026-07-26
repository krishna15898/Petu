package com.example.petu.feature.finance.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.ui.home.displayBadge
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun FinanceTransactionsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditor: (Long) -> Unit,
    viewModel: FinanceTransactionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(title = "Transactions", onNavigateBack = onNavigateBack)

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                label = { Text("Search merchant") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = uiState.categoryFilter == null,
                        onClick = { viewModel.onCategoryFilterSelected(null) },
                        label = { Text("All") },
                    )
                }
                items(Category.entries) { category ->
                    FilterChip(
                        selected = uiState.categoryFilter == category,
                        onClick = { viewModel.onCategoryFilterSelected(category) },
                        label = { Text(category.label) },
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
                        TransactionRow(txn = txn, onClick = { onNavigateToEditor(txn.id) })
                        if (index != visible.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

private val TXN_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
private fun TransactionRow(txn: Txn, onClick: () -> Unit) {
    val signedAmount = (if (txn.direction == Direction.CREDIT) "+" else "-") + formatMinorAsRupees(txn.amountMinor)
    val dateAndSource = "${txn.category.label} · ${TXN_DATE_FORMAT.format(txn.occurredAt.atZone(ZoneId.systemDefault()))}" +
        (txn.displayBadge?.let { " · $it" } ?: "") +
        (if (txn.needsReview) " · Needs review" else "")
    PetuListRow(
        title = txn.merchant.ifBlank { "Unknown merchant" },
        subtitle = dateAndSource,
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
