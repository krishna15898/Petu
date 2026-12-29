package com.mrperfectlyfine.petu.feature.finance.ui.settlements

import com.mrperfectlyfine.petu.core.designsystem.components.PetuAvatar
import com.mrperfectlyfine.petu.core.sharing.data.model.deviceLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.feature.finance.data.model.SettledShare
import com.mrperfectlyfine.petu.feature.finance.data.model.SplitSettlement
import com.mrperfectlyfine.petu.feature.finance.domain.split.FriendBalance
import com.mrperfectlyfine.petu.feature.finance.domain.split.SettlementRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.Settlements
import com.mrperfectlyfine.petu.feature.finance.ui.home.formatMinorAsRupees
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigInteger
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
internal class FinanceSettlementsViewModel @Inject constructor(
    private val repository: SettlementRepository,
    people: PeopleRepository,
) : ViewModel() {
    val settlements = repository.state
    val people = people.people
    val history = repository.history
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var reviewed by mutableStateOf<FriendBalance?>(null)
        private set
    var undoReview by mutableStateOf<SplitSettlement?>(null)
        private set

    fun review(balance: FriendBalance) {
        error = null
        reviewed = balance
    }

    fun reviewUndo(record: SplitSettlement) {
        error = null
        undoReview = record
    }

    fun dismiss() {
        if (busy) return
        reviewed = null
        undoReview = null
    }

    fun settle() = reviewed?.let { balance -> record { repository.settle(balance, it) } }
    fun undo() = undoReview?.let { previous -> record { repository.undo(previous, it) } }

    private fun record(change: suspend (Long) -> Unit) {
        if (busy) return
        val generation = try { repository.captureGeneration() }
        catch (e: BackupStateException) { error = e.message; dismiss(); return }
        busy = true
        error = null
        viewModelScope.launch {
            try {
                change(generation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                error = (e as? IllegalStateException)?.message ?: "Couldn’t update the settlement. Try again."
            } finally {
                busy = false
                dismiss()
            }
        }
    }
}

@Composable
internal fun FinanceSettlementsScreen(
    onBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    viewModel: FinanceSettlementsViewModel = hiltViewModel(),
) {
    val state by viewModel.settlements.collectAsStateWithLifecycle(initialValue = null)
    val people by viewModel.people.collectAsStateWithLifecycle(initialValue = emptyList())
    var expandedPeer by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedRecord by rememberSaveable { mutableStateOf<Long?>(null) }
    fun nameFor(id: String, fallback: String) = people.firstOrNull { it.deviceId == id }?.deviceLabel(people) ?: fallback

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { PetuTopBar("Settlements", onNavigateBack = onBack) }
        item {
            Text("Review what you owe or are owed from shared expenses. Record a settlement here once you’ve paid or been paid.",
                style = MaterialTheme.typography.bodyMedium)
        }
        viewModel.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        val loaded: Settlements = state ?: run {
            item { Text("Loading settlements…") }
            return@LazyColumn
        }
        item { SectionLabel("Pending settlements") }
        if (loaded.balances.isEmpty()) {
            item {
                PetuOutlineCard(Modifier.fillMaxWidth()) {
                    Text("You’re all settled up", style = MaterialTheme.typography.titleMedium)
                    Text("New splits will appear here.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        for (balance in loaded.balances) {
            val expanded = expandedPeer == balance.peerId
            val name = nameFor(balance.peerId, balance.peerName)
            item(key = "peer-${balance.peerId}") {
                PetuOutlineCard(
                    Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (expanded) 16.dp else 4.dp),
                ) {
                    PetuListRow(
                        title = name,
                        leading = {
                            PetuAvatar(
                                name, people.firstOrNull { it.deviceId == balance.peerId }?.photoBase64,
                            )
                        },
                        modifier = Modifier.semantics {
                            stateDescription = if (expanded) "Expanded" else "Collapsed"
                            onClick(label = if (expanded) "Hide transactions" else "Show transactions", action = null)
                        },
                        subtitle = "${balance.net.balanceLabel()} · ${balance.entries.size} ${if (balance.entries.size == 1) "split" else "splits"}",
                        onClick = { expandedPeer = if (expanded) null else balance.peerId },
                        trailing = {
                            Icon(
                                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                    )
                    if (expanded) {
                        balance.entries.forEach { entry ->
                            key(entry.share.groupId) {
                                PetuListDivider()
                                ShareRow(entry.share, onClick = { onOpenTransaction(entry.transactionId) })
                            }
                        }
                        PetuPillButton(
                            text = "Mark as settled",
                            onClick = { viewModel.review(balance) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        if (loaded.history.isNotEmpty()) {
            val latest = loaded.history.distinctBy { it.peerId }.map { it.id }.toSet()
            item { SectionLabel("Settlement history") }
            for (record in loaded.history) {
                val expanded = expandedRecord == record.id
                item(key = "settlement-${record.id}") {
                    PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                        PetuListRow(
                            title = nameFor(record.peerId, record.peerName),
                            subtitle = "${dateLabel(record.recordedAtEpochMs)} · ${record.net.settledLabel()}",
                            onClick = { expandedRecord = if (expanded) null else record.id },
                        )
                    }
                }
                if (expanded) {
                    items(record.shares, key = { "settled-${record.id}-${it.groupId}" }) { share ->
                        ShareRow(share, settled = true)
                    }
                    if (record.id in latest) {
                        item(key = "undo-${record.id}") {
                            PetuOutlinedPillButton(text = "Undo settlement", onClick = { viewModel.reviewUndo(record) })
                        }
                    }
                }
            }
        }
    }
    viewModel.reviewed?.let { reviewed ->
        val name = nameFor(reviewed.peerId, reviewed.peerName)
        val payment = when (reviewed.net.signum()) {
            1 -> "Record that you received ${formatMinorAsRupees(reviewed.net)} from $name?"
            -1 -> "Record that you paid ${formatMinorAsRupees(reviewed.net.abs())} to $name?"
            else -> "The amounts you owe each other cancel out."
        }
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("Settle with $name?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(payment)
                    Text("This marks all ${reviewed.entries.size} listed splits as settled on this device. Any new splits or adjustments will appear in the next balance.")
                }
            },
            confirmButton = { PetuPillButton(text = "Mark settled", enabled = !viewModel.busy, onClick = { viewModel.settle() }) },
            dismissButton = { PetuOutlinedPillButton(text = "Cancel", enabled = !viewModel.busy, onClick = viewModel::dismiss) },
        )
    }
    viewModel.undoReview?.let {
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("Undo this settlement?") },
            text = { Text("These splits will count toward your balance again. Any money already exchanged stays with the people involved.") },
            confirmButton = { PetuPillButton(text = "Undo settlement", enabled = !viewModel.busy, onClick = { viewModel.undo() }) },
            dismissButton = { PetuOutlinedPillButton(text = "Cancel", enabled = !viewModel.busy, onClick = viewModel::dismiss) },
        )
    }
}

@Composable
private fun ShareRow(share: SettledShare, settled: Boolean = false, onClick: (() -> Unit)? = null) {
    val status = when {
        settled -> "Settled"
        share.priorMinor != 0L -> "Adjustment after settlement"
        else -> null
    }
    PetuListRow(
        title = share.title,
        subtitle = listOfNotNull(dateLabel(share.occurredAtEpochMs), status, share.difference.balanceLabel()).joinToString(" · "),
        onClick = onClick,
    )
}

private fun BigInteger.balanceLabel() = when (signum()) {
    1 -> "You receive ${formatMinorAsRupees(this)}"
    -1 -> "You pay ${formatMinorAsRupees(abs())}"
    else -> "No money due"
}

private fun BigInteger.settledLabel() = when (signum()) {
    1 -> "Received ${formatMinorAsRupees(this)}"
    -1 -> "Paid ${formatMinorAsRupees(abs())}"
    else -> "Settled without a payment"
}

private fun dateLabel(epochMs: Long): String =
    DateTimeFormatter.ofPattern("d MMM uuuu").format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
