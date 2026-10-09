package com.example.petu.feature.finance.ui.settings

import androidx.compose.foundation.layout.imePadding

import com.example.petu.core.designsystem.components.PetuActionButton
import com.example.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.domain.ingestion.IngestOutcome
import com.example.petu.feature.finance.domain.ingestion.IngestPipeline
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.backup.BackupStateException
import com.example.petu.core.ai.task.InvalidModelSelectionException
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class FinanceCapturedMessagesUiState(
    val messages: List<RawMessageRecord> = emptyList(),
    val searchQuery: String = "",
    val processingIds: Set<Long> = emptySet(),
) {
    val visibleMessages: List<RawMessageRecord>
        get() {
            val q = searchQuery.trim()
            if (q.isBlank()) return messages
            return messages.filter {
                it.body.contains(q, ignoreCase = true) ||
                    it.sender.contains(q, ignoreCase = true) ||
                    it.sourceLabel.orEmpty().contains(q, ignoreCase = true)
            }
        }
}

@HiltViewModel
class FinanceCapturedMessagesViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val pipeline: IngestPipeline,
    private val feedback: ActionFeedback,
    private val backupGate: BackupStateGate,
) : PetuViewModel<FinanceCapturedMessagesUiState, Nothing>(FinanceCapturedMessagesUiState()) {

    init {
        viewModelScope.launch {
            repository.getAllRawMessages().collect { messages ->
                setState { copy(messages = messages) }
            }
        }
    }

    fun onSearchQueryChanged(value: String) = setState { copy(searchQuery = value) }

    private fun captureGeneration(): Long? = try {
        backupGate.captureCommandGeneration()
    } catch (error: BackupStateException) {
        feedback.show(error.message.orEmpty())
        null
    }

    fun clearHistory() {
        val generation = captureGeneration() ?: return
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { repository.replaceAllRawMessages(emptyList()) }
                feedback.show("Captured notification history cleared")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
        }
    }

    fun onTrack(recordId: Long) {
        if (recordId in state.value.processingIds) return
        val generation = captureGeneration() ?: return
        setState { copy(processingIds = processingIds + recordId) }
        viewModelScope.launch {
            try {
                val outcome = backupGate.withCommandGeneration(generation) { pipeline.trackCaptured(recordId) }
                when (outcome) {
                    is IngestOutcome.Created -> feedback.show("Transaction added from captured notification")
                    is IngestOutcome.MatchedExisting -> feedback.show("Matched an existing transaction")
                    IngestOutcome.Duplicate -> feedback.show("This notification is already tracked")
                    IngestOutcome.NotRelevant -> feedback.show("Notification kept for review")
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
            catch (error: InvalidModelSelectionException) { feedback.show(error.message.orEmpty()) }
            catch (_: Exception) { feedback.show("Couldn't track this notification") }
            finally { setState { copy(processingIds = processingIds - recordId) } }
        }
    }

}

@Composable
fun FinanceCapturedMessagesScreen(
    onNavigateBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    viewModel: FinanceCapturedMessagesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear captured notifications?") },
            text = {
                val count = state.messages.size
                Text(
                    "This deletes $count captured notification record" +
                        if (count == 1) ". Transactions already created from it are kept."
                        else "s. Transactions already created from them are kept.",
                )
            },
            confirmButton = {
                PetuActionButton(
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearHistory()
                    }, style = PetuActionStyle.Destructive) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { PetuActionButton(onClick = { showClearConfirm = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize().imePadding()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PetuTopBar(
                title = "Captured notifications",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (state.messages.isNotEmpty()) {
                        IconButton(onClick = { showClearConfirm = true }) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = "Clear captured notification history",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )

            Text(
                "Everything Petu received from enabled bank/UPI/SMS notification sources is listed here, including notifications the transaction detector ignored. " +
                    "Android does not give Petu access to old SMS inbox history, so this list starts with notifications delivered while access was enabled.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                label = { Text("Search captured notifications") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.visibleMessages.isEmpty()) {
                    item {
                        Text(
                            if (state.searchQuery.isBlank()) "No notifications captured yet." else "No captured notifications match.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }

                items(state.visibleMessages, key = { it.id }) { record ->
                    CapturedNotificationCard(
                        record = record,
                        processing = record.id in state.processingIds,
                        onTrack = { viewModel.onTrack(record.id) },
                        onOpenTransaction = record.resultingTxnId?.takeIf { record.status != RawMessageStatus.DELETED }
                            ?.let { txnId -> { onOpenTransaction(txnId) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun CapturedNotificationCard(
    record: RawMessageRecord,
    processing: Boolean,
    onTrack: () -> Unit,
    onOpenTransaction: (() -> Unit)?,
) {
    val timestamp = CAPTURE_TIME_FORMAT.format(record.postedAt.atZone(ZoneId.systemDefault()))
    val source = record.sourceLabel?.takeIf { it.isNotBlank() } ?: record.sender
    val statusText = when {
        record.status == RawMessageStatus.DELETED -> "Deleted"
        record.resultingTxnId != null -> "Tracked"
        processing || record.status == RawMessageStatus.PROCESSING -> "Processing"
        record.status == RawMessageStatus.FAILED_RETRYABLE -> "Processing failed"
        record.status == RawMessageStatus.IGNORED_NOT_TRANSACTION -> "Not tracked"
        record.status == RawMessageStatus.DISMISSED -> "Dismissed"
        record.status == RawMessageStatus.PENDING_REVIEW -> "Needs review"
        else -> record.status.name.lowercase().replace('_', ' ').replaceFirstChar { it.titlecase() }
    }

    PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(source, style = MaterialTheme.typography.titleSmall)
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (record.resultingTxnId != null && record.status != RawMessageStatus.DELETED) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(timestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(record.body, style = MaterialTheme.typography.bodyMedium)

            if (onOpenTransaction != null) {
                PetuActionButton(onClick = onOpenTransaction) { Text("Open transaction") }
            } else {
                PetuActionButton(
                    onClick = onTrack,
                    enabled = !processing,) {
                    Text(when {
                        processing -> "Tracking…"
                        record.status == RawMessageStatus.DELETED -> "Track again"
                        else -> "Track as transaction"
                    })
                }
            }
        }
    }
}

private val CAPTURE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a")
