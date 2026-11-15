package com.mrperfectlyfine.petu.feature.finance.ui.settings

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import javax.inject.Inject

data class FinanceAccountsUiState(val accounts: List<Account> = emptyList())

@HiltViewModel
class FinanceAccountsViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val backupGate: BackupStateGate,
) : PetuViewModel<FinanceAccountsUiState, Nothing>(FinanceAccountsUiState()) {
    init {
        viewModelScope.launch {
            repository.getActiveAccounts().collectLatest { accounts ->
                setState { copy(accounts = accounts) }
            }
        }
    }

    fun rename(account: Account, name: String, onSaved: () -> Unit) {
        val cleaned = name.trim()
        if (cleaned.isBlank()) return
        val generation = try { backupGate.captureCommandGeneration() }
        catch (error: BackupStateException) { feedback.show(error.message.orEmpty()); return }
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { repository.upsertAccount(account.copy(name = cleaned)) }
                feedback.show("Account name saved")
                onSaved()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
        }
    }
}

@Composable
fun FinanceAccountsScreen(
    onNavigateBack: () -> Unit,
    viewModel: FinanceAccountsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Account?>(null) }

    editing?.let { account ->
        var name by remember(account.id) { mutableStateOf(account.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Name account") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Account name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                PetuActionButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.rename(account, name) { editing = null }
                    }, style = PetuActionStyle.Primary) { Text("Save") }
            },
            dismissButton = { PetuActionButton(onClick = { editing = null }) { Text("Cancel") } },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PetuTopBar(title = "Accounts", onNavigateBack = onNavigateBack)

            if (state.accounts.isEmpty()) {
                Text(
                    "No accounts detected yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    state.accounts.forEachIndexed { index, account ->
                        PetuListRow(
                            title = account.name,
                            subtitle = buildString {
                                append(account.type.name.lowercase().replaceFirstChar { it.titlecase() })
                                account.accountTail?.let { append(" · •$it") }
                            },
                            onClick = { editing = account },
                        )
                        if (index != state.accounts.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}
