package com.example.petu.feature.finance.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees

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
                .verticalScroll(rememberScrollState())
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

            CategoryFilterDropdown(selected = uiState.categoryFilter, onSelected = viewModel::onCategoryFilterSelected)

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
                        val accountName = uiState.accounts.firstOrNull { it.id == txn.accountId }?.name
                        TransactionRow(txn = txn, accountName = accountName, onClick = { onNavigateToEditor(txn.id) })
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
    selected: Category?,
    onSelected: (Category?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected?.label ?: "All categories",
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
            Category.entries.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.label) },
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
private fun TransactionRow(txn: Txn, accountName: String?, onClick: () -> Unit) {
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
