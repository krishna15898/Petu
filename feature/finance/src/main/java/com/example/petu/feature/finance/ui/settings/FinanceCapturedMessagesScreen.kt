package com.example.petu.feature.finance.ui.settings

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn

import com.example.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.PetuMonthHeader
import com.example.petu.core.designsystem.components.petuMonthSwipe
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
import com.example.petu.feature.finance.ui.FINANCE_HISTORY_MONTH_KEY
import com.example.petu.feature.finance.ui.FINANCE_HISTORY_SEARCH_KEY
import com.example.petu.feature.finance.ui.formatFinanceHistoryMonth
import com.example.petu.feature.finance.ui.isInFinanceHistoryMonth
import com.example.petu.feature.finance.ui.restoreFinanceHistoryMonth
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class FinanceCapturedMessagesUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val messages: List<RawMessageRecord> = emptyList(),
    val searchQuery: String = "",
    val processingIds: Set<Long> = emptySet(),
) {
    val monthMessages: List<RawMessageRecord>
        get() = messages.filter { it.postedAt.isInFinanceHistoryMonth(selectedMonth) }

    val visibleMessages: List<RawMessageRecord>
        get() {
            val q = searchQuery.trim()
            if (q.isBlank()) return monthMessages
            return monthMessages.filter {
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
    private val savedState: SavedStateHandle,
    private val apps: com.example.petu.feature.finance.domain.ingestion.notification.NotificationAppCatalog,
) : PetuViewModel<FinanceCapturedMessagesUiState, Nothing>(
    FinanceCapturedMessagesUiState(
        selectedMonth = restoreFinanceHistoryMonth(savedState),
        searchQuery = savedState.get<String>(FINANCE_HISTORY_SEARCH_KEY).orEmpty(),
    ),
) {

    init {
        viewModelScope.launch {
            repository.getAllRawMessages().collect { messages ->
                fun needsLabel(record: RawMessageRecord) = record.sourceId == "notification" &&
                    (record.sourceLabel == "SMS" || record.sourceLabel == record.sender || record.sourceLabel.isNullOrBlank())
                val packages = messages.filter(::needsLabel).map { it.sender }.distinct()
                val names = if (packages.isEmpty()) emptyMap() else
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        packages.associateWith { apps.label(it) }
                    }
                val readable = messages.map { record ->
                    if (needsLabel(record)) record.copy(sourceLabel = names[record.sender]) else record
                }
                setState { copy(messages = readable) }
            }
        }
    }

    fun onSearchQueryChanged(value: String) {
        savedState[FINANCE_HISTORY_SEARCH_KEY] = value
        setState { copy(searchQuery = value) }
    }

    fun onPreviousMonth() = selectMonth(state.value.selectedMonth.minusMonths(1))
    fun onNextMonth() = selectMonth(state.value.selectedMonth.plusMonths(1))

    private fun selectMonth(month: YearMonth) {
        savedState[FINANCE_HISTORY_MONTH_KEY] = month.toString()
        setState { copy(selectedMonth = month) }
    }

    private fun captureGeneration(): Long? = try {
        backupGate.captureCommandGeneration()
    } catch (error: BackupStateException) {
        feedback.show(error.message.orEmpty())
        null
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
    val listState = rememberLazyListState()
    var displayedMonth by remember { mutableStateOf(state.selectedMonth) }
    val locale = LocalConfiguration.current.locales[0]

    LaunchedEffect(state.selectedMonth) {
        if (displayedMonth != state.selectedMonth) {
            displayedMonth = state.selectedMonth
            listState.scrollToItem(0)
        }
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
            )

            PetuMonthHeader(
                monthLabel = formatFinanceHistoryMonth(state.selectedMonth, locale),
                onPrevious = viewModel::onPreviousMonth,
                onNext = viewModel::onNextMonth,
                modifier = Modifier.petuMonthSwipe(
                    onPrevious = viewModel::onPreviousMonth,
                    onNext = viewModel::onNextMonth,
                ),
            )

            Text(
                "Notifications from other apps, grouped by app, including messages that are not tracked. " +
                    "Tracked apps in Spends settings controls automatic spends. History starts when access is enabled; older inbox messages aren’t available.",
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
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.visibleMessages.isEmpty()) {
                    item {
                        Text(
                            if (state.searchQuery.isBlank()) "No notifications captured this month." else "No captured notifications match.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }

                state.visibleMessages.groupBy { it.sourceId + ":" + it.sender }
                    .values.sortedBy { (it.first().sourceLabel ?: it.first().sender).lowercase() }.forEach { group ->
                    item(key = "app:" + group.first().sourceId + ":" + group.first().sender) {
                        SectionLabel("${group.first().sourceLabel ?: group.first().sender} (${group.size})")
                    }
                    items(group, key = { it.id }) { record ->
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
        record.status == RawMessageStatus.IGNORED_APP_NOT_TRACKED -> "App not tracked"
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
                Text(source, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    statusText,
                    modifier = Modifier.padding(start = 10.dp).widthIn(max = 125.dp),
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
