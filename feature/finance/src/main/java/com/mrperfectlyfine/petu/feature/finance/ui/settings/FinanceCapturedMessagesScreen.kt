package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn

import com.mrperfectlyfine.petu.core.designsystem.components.PetuMultiSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuScrollingControls
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppTracking
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.TrackedNotificationApp
import kotlinx.coroutines.flow.combine
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPatterns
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuMonthHeader
import com.mrperfectlyfine.petu.core.designsystem.components.petuMonthSwipe
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestOutcome
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestPipeline
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.common.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import com.mrperfectlyfine.petu.feature.finance.ui.FINANCE_HISTORY_MONTH_KEY
import com.mrperfectlyfine.petu.feature.finance.ui.FINANCE_HISTORY_SEARCH_KEY
import com.mrperfectlyfine.petu.feature.finance.ui.formatFinanceHistoryMonth
import com.mrperfectlyfine.petu.feature.finance.ui.isInFinanceHistoryMonth
import com.mrperfectlyfine.petu.feature.finance.ui.restoreFinanceHistoryMonth
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class FinanceCapturedMessagesUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val messages: List<RawMessageRecord> = emptyList(),
    val searchQuery: String = "",
    val processingIds: Set<Long> = emptySet(),
    val selectedApps: Set<String> = emptySet(),
    val trackingFilter: CapturedTrackingFilter = CapturedTrackingFilter.ALL,
    val enabledApps: Set<String> = emptySet(),
    val trackingApps: Set<String> = emptySet(),
    val trackingLoaded: Boolean = false,
) {
    val monthMessages: List<RawMessageRecord>
        get() = messages.filter { it.postedAt.isInFinanceHistoryMonth(selectedMonth) }

    val appChoices: List<RawMessageRecord>
        get() = messages.distinctBy { it.appKey }.sortedBy { (it.sourceLabel ?: it.sender).lowercase() }

    val visibleMessages: List<RawMessageRecord>
        get() {
            val q = searchQuery.trim()
            return monthMessages.filter { record ->
                (selectedApps.isEmpty() || record.appKey in selectedApps) &&
                    when (trackingFilter) {
                        CapturedTrackingFilter.ALL -> true
                        CapturedTrackingFilter.TRACKED -> record.isTracked
                        CapturedTrackingFilter.NOT_TRACKED -> !record.isTracked
                    } &&
                    (q.isBlank() || record.body.contains(q, ignoreCase = true) ||
                        record.sender.contains(q, ignoreCase = true) ||
                        record.sourceLabel.orEmpty().contains(q, ignoreCase = true))
            }.sortedWith(compareByDescending<RawMessageRecord> { it.postedAt }.thenByDescending { it.id })
        }
}

enum class CapturedTrackingFilter(val label: String) {
    ALL("All"), TRACKED("Tracked"), NOT_TRACKED("Not tracked"),
}

private val RawMessageRecord.isTracked: Boolean
    get() = resultingTxnId != null && status != RawMessageStatus.DELETED
internal val RawMessageRecord.appKey: String get() = "$sourceId:$sender"
internal const val CAPTURED_APPS_FILTER = "captured_apps_filter"
internal const val CAPTURED_APP_FILTER = "captured_app_filter"
internal const val CAPTURED_TRACKING_FILTER = "captured_tracking_filter"

@HiltViewModel
class FinanceCapturedMessagesViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val pipeline: IngestPipeline,
    private val feedback: ActionFeedback,
    private val backupGate: BackupStateGate,
    private val savedState: SavedStateHandle,
    private val apps: com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppCatalog,
    private val consent: FinanceConsentState,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PetuViewModel<FinanceCapturedMessagesUiState, Nothing>(
    FinanceCapturedMessagesUiState(
        selectedMonth = restoreFinanceHistoryMonth(savedState),
        searchQuery = savedState.get<String>(FINANCE_HISTORY_SEARCH_KEY).orEmpty(),
        selectedApps = savedState.get<ArrayList<String>>(CAPTURED_APPS_FILTER)?.toSet()
            ?: setOfNotNull(savedState.get<String>(CAPTURED_APP_FILTER)),
        trackingFilter = CapturedTrackingFilter.entries.firstOrNull {
            it.name == savedState.get<String>(CAPTURED_TRACKING_FILTER)
        } ?: CapturedTrackingFilter.ALL,
    ),
) {

    init {
        viewModelScope.launch {
            combine(repository.getAllRawMessages(), consent.trackedApps) { messages, tracked -> messages to tracked }
                .collect { (messages, tracked) ->
                fun needsLabel(record: RawMessageRecord) = record.sourceId == "notification" &&
                    (record.sourceLabel == "SMS" || record.sourceLabel == record.sender || record.sourceLabel.isNullOrBlank())
                val packages = messages.filter(::needsLabel).map { it.sender }.distinct()
                val names = if (packages.isEmpty()) emptyMap() else
                    kotlinx.coroutines.withContext(ioDispatcher) {
                        packages.associateWith { apps.label(it) }
                    }
                val readable = messages.map { record ->
                    if (needsLabel(record)) record.copy(sourceLabel = names[record.sender]) else record
                }
                val sms = if (readable.none { it.sourceId == "notification" }) null else
                    kotlinx.coroutines.withContext(ioDispatcher) { apps.defaultSmsPackage() }
                val enabled = readable.filter { record -> record.sourceId == "notification" &&
                    NotificationAppTracking.enabled(record.sender, record.sourceLabel ?: record.sender, sms, tracked)
                }.map { it.sender }.toSet()
                setState { copy(messages = readable, enabledApps = enabled, trackingLoaded = true) }
            }
        }
    }

    fun onSearchQueryChanged(value: String) {
        savedState[FINANCE_HISTORY_SEARCH_KEY] = value
        setState { copy(searchQuery = value) }
    }

    fun onAppSelected(key: String?) {
        val selected = if (key == null) emptySet() else state.value.selectedApps.let {
            if (key in it) it - key else it + key
        }
        savedState[CAPTURED_APPS_FILTER] = ArrayList(selected)
        savedState.remove<String>(CAPTURED_APP_FILTER)
        setState { copy(selectedApps = selected) }
    }

    fun onTrackingFilterSelected(filter: CapturedTrackingFilter) {
        savedState[CAPTURED_TRACKING_FILTER] = filter.name
        setState { copy(trackingFilter = filter) }
    }

    fun onTrackApp(recordId: Long) {
        val record = state.value.messages.firstOrNull { it.id == recordId } ?: return
        if (!state.value.trackingLoaded || record.sourceId != "notification" ||
            record.sender == apps.ownPackage || record.sender in state.value.enabledApps ||
            record.sender in state.value.trackingApps) return
        val generation = captureGeneration() ?: return
        setState { copy(trackingApps = trackingApps + record.sender) }
        viewModelScope.launch {
            try {
                backupGate.withCommandGeneration(generation) {
                    consent.setTrackedApp(TrackedNotificationApp(record.sender, record.sourceLabel ?: record.sender, true))
                }
                feedback.show("App tracking enabled for future notifications")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
            catch (_: Exception) { feedback.show("Couldn't enable app tracking. Please try again.") }
            finally { setState { copy(trackingApps = trackingApps - record.sender) } }
        }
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

    fun onTrack(recordId: Long, futureMatches: Boolean = false) {
        if (recordId in state.value.processingIds) return
        val generation = captureGeneration() ?: return
        setState { copy(processingIds = processingIds + recordId) }
        viewModelScope.launch {
            var formatSaved = false
            try {
                val outcome = backupGate.withCommandGeneration(generation) {
                    if (futureMatches) {
                        val record = repository.getRawMessageById(recordId)
                            ?: error("This notification is no longer available.")
                        consent.addTrackingPattern(NotificationTrackingPatterns.from(record))
                        formatSaved = true
                    }
                    pipeline.trackCaptured(recordId)
                }
                when (outcome) {
                    is IngestOutcome.Created -> feedback.show(if (formatSaved) "Transaction added; future matching messages will be tracked" else "Transaction added from captured notification")
                    is IngestOutcome.MatchedExisting -> feedback.show(if (formatSaved) "Matched transaction; future matching messages will be tracked" else "Matched an existing transaction")
                    IngestOutcome.Duplicate -> feedback.show("This notification is already tracked")
                    IngestOutcome.NotRelevant -> feedback.show("Notification kept for review")
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
            catch (error: InvalidModelSelectionException) { feedback.show(error.message.orEmpty()) }
            catch (_: Exception) { feedback.show(if (formatSaved) "Format saved; couldn’t track this notification. Retry when ready." else "Couldn't track this notification") }
            finally { setState { copy(processingIds = processingIds - recordId) } }
        }
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceCapturedMessagesScreen(
    onNavigateBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    viewModel: FinanceCapturedMessagesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var displayedMonth by remember { mutableStateOf(state.selectedMonth) }
    var displayedApp by remember { mutableStateOf(state.selectedApps) }
    var displayedTrackingFilter by remember { mutableStateOf(state.trackingFilter) }
    val locale = LocalConfiguration.current.locales[0]
    var trackingChoice by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    trackingChoice?.let { id ->
        state.messages.firstOrNull { it.id == id }?.let { record ->
            AlertDialog(
                onDismissRequest = { trackingChoice = null },
                title = { Text("Track transaction") },
                text = { Text("Track this message only, or this and future messages with the same format from ${record.sourceLabel ?: record.sender}?") },
                confirmButton = {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PetuActionButton(onClick = { trackingChoice = null; viewModel.onTrack(id) }) { Text("This message") }
                        PetuActionButton(onClick = { trackingChoice = null; viewModel.onTrack(id, futureMatches = true) }) { Text("Future matches") }
                        PetuActionButton(onClick = { trackingChoice = null }) { Text("Cancel") }
                    }
                },
            )
        }
    }
    val appChoices = state.appChoices
    val labelCounts = appChoices.groupingBy { it.sourceLabel ?: it.sender }.eachCount()

    LaunchedEffect(state.selectedMonth, state.selectedApps, state.trackingFilter) {
        if (displayedMonth != state.selectedMonth || displayedApp != state.selectedApps ||
            displayedTrackingFilter != state.trackingFilter) {
            displayedMonth = state.selectedMonth
            displayedApp = state.selectedApps
            displayedTrackingFilter = state.trackingFilter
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

            PetuScrollingControls(Modifier.weight(1f), controls = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    PetuMonthHeader(
                        monthLabel = formatFinanceHistoryMonth(state.selectedMonth, locale),
                        onPrevious = viewModel::onPreviousMonth,
                        onNext = viewModel::onNextMonth,
                        modifier = Modifier.petuMonthSwipe(
                            onPrevious = viewModel::onPreviousMonth,
                            onNext = viewModel::onNextMonth,
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PetuMultiSelectField(
                            label = "App", options = appChoices.map { it.appKey }, selected = state.selectedApps,
                            optionText = { key -> appChoices.first { it.appKey == key }.let { it.sourceLabel ?: it.sender } },
                            optionSupportingText = { key -> appChoices.first { it.appKey == key }.let {
                                it.sender.takeIf { _ -> (labelCounts[it.sourceLabel ?: it.sender] ?: 0) > 1 }
                            } },
                            onToggle = viewModel::onAppSelected, onClear = { viewModel.onAppSelected(null) },
                            emptyText = "All apps", clearText = "All apps", singleLine = false, matchRowHeight = true,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        PetuSelectField(label = "Status", value = state.trackingFilter.label,
                            singleLine = false, matchRowHeight = true, modifier = Modifier.weight(1f).fillMaxHeight()) { close ->
                            CapturedTrackingFilter.entries.forEach { filter ->
                                PetuSelectOption(filter.label, selected = state.trackingFilter == filter, onClick = {
                                    viewModel.onTrackingFilterSelected(filter); close()
                                })
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        label = { Text("Search captured notifications") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                }
            }) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Text("Newest first. App tracking applies to future notifications.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.visibleMessages.isEmpty()) {
                        item {
                            Text(
                                if (state.searchQuery.isBlank() && state.selectedApps.isEmpty() && state.trackingFilter == CapturedTrackingFilter.ALL)
                                    "No notifications captured this month." else "No captured notifications match.",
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
                            onTrack = { trackingChoice = record.id },
                            appEnabled = record.sender in state.enabledApps,
                            trackingApp = record.sender in state.trackingApps,
                            onTrackApp = if (state.trackingLoaded && record.sourceId == "notification" &&
                                record.status == RawMessageStatus.IGNORED_APP_NOT_TRACKED && record.sender !in state.enabledApps
                            ) ({ viewModel.onTrackApp(record.id) }) else null,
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
    appEnabled: Boolean,
    trackingApp: Boolean,
    onTrackApp: (() -> Unit)?,
    onOpenTransaction: (() -> Unit)?,
) {
    val timestamp = CAPTURE_TIME_FORMAT.format(record.postedAt.atZone(ZoneId.systemDefault()))
    val source = record.sourceLabel?.takeIf { it.isNotBlank() } ?: record.sender
    val statusText = when {
        record.status == RawMessageStatus.DELETED -> "Not tracked"
        record.resultingTxnId != null -> "Tracked"
        processing || record.status == RawMessageStatus.PROCESSING -> "Processing"
        record.status == RawMessageStatus.FAILED_RETRYABLE -> "Processing failed"
        record.status == RawMessageStatus.IGNORED_NOT_TRANSACTION -> "Not tracked"
        record.status == RawMessageStatus.IGNORED_APP_NOT_TRACKED -> if (appEnabled) "Not tracked" else "App not tracked"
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

            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onTrackApp != null) {
                    PetuActionButton(
                        onClick = onTrackApp,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        enabled = !trackingApp,
                    ) {
                        Text(if (trackingApp) "Tracking…" else "Track app", textAlign = TextAlign.Center)
                    }
                }
                val transactionModifier = if (onTrackApp != null) Modifier.weight(1.5f).fillMaxHeight() else Modifier
                if (onOpenTransaction != null) {
                    PetuActionButton(onClick = onOpenTransaction, modifier = transactionModifier) { Text("Open transaction") }
                } else {
                    PetuActionButton(
                        onClick = onTrack,
                        modifier = transactionModifier,
                        enabled = !processing,
                    ) {
                        Text(when {
                            processing -> "Tracking…"
                            record.status == RawMessageStatus.DELETED -> "Track again"
                            else -> "Track transaction"
                        }, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

private val CAPTURE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a")
