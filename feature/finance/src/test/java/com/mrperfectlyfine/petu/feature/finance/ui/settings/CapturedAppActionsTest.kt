package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestPipeline
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppCatalog
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.TrackedNotificationApp
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class CapturedAppActionsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val store = ViewModelStore()
    private var modelCount = 0
    private val overrides = MutableStateFlow<List<TrackedNotificationApp>>(emptyList())
    private val consent = mock<FinanceConsentState>()
    private val pipeline = mock<IngestPipeline>()
    private val feedback = mock<ActionFeedback>()
    private val catalog = mock<NotificationAppCatalog>()
    private val a = RawMessageRecord(id = 1, sourceId = "notification", sender = "dev.synthetic.chat",
        sourceLabel = "Synthetic Chat", body = "Paid 25", postedAt = Instant.now(), contentHash = "a",
        status = RawMessageStatus.IGNORED_APP_NOT_TRACKED)
    private val b = a.copy(id = 2, sender = "dev.synthetic.other", sourceLabel = "Other app", contentHash = "b")
    @Before fun prepare() {
        Dispatchers.setMain(dispatcher)
        whenever(consent.trackedApps).thenReturn(overrides)
        whenever(catalog.ownPackage).thenReturn("com.mrperfectlyfine.petu")
    }
    @After fun close() { store.clear(); Dispatchers.resetMain() }
    private fun model(saved: SavedStateHandle = SavedStateHandle()): FinanceCapturedMessagesViewModel {
        val repository = mock<FinanceRepository> { onBlocking { getRawMessageById(a.id) } doReturn a }
        whenever(repository.getAllRawMessages()).thenReturn(flowOf(listOf(a, b)))
        return FinanceCapturedMessagesViewModel(repository, pipeline, feedback,
            BackupStateGate(RuntimeEnvironment.getApplication()), saved, catalog, consent, dispatcher).also {
            store.put("model-${modelCount++}", it)
        }
    }
    @Test fun appFilterCombinesWithSearchAndMonthWithoutMergingIdenticalLabels() {
        val month = YearMonth.now()
        val state = FinanceCapturedMessagesUiState(selectedMonth = month,
            messages = listOf(a, b.copy(sourceLabel = a.sourceLabel), a.copy(id = 3, body = "Coffee"),
                a.copy(id = 4, postedAt = a.postedAt.minusSeconds(90 * 86400))))
        assertEquals(2, state.appChoices.size)
        assertEquals(listOf(3L, 2L, 1L), state.copy(selectedApps = setOf(a.appKey, b.appKey)).visibleMessages.map { it.id })
        assertEquals(listOf(3L, 1L), state.copy(selectedApps = setOf(a.appKey)).visibleMessages.map { it.id })
        assertEquals(listOf(3L), state.copy(selectedApps = setOf(a.appKey), searchQuery = "coffee").visibleMessages.map { it.id })
        assertTrue(state.copy(selectedApps = setOf(b.appKey), searchQuery = "coffee").visibleMessages.isEmpty())
        assertTrue(state.copy(selectedApps = setOf("notification:missing.app")).visibleMessages.isEmpty())
    }
    @Test fun trackingFilterUsesSavedTransactionsAndCombinesWithAppSearchAndMonthNewestFirst() {
        val time = Instant.parse("2026-10-14T12:00:00Z")
        val older = a.copy(id = 10, postedAt = time.minusSeconds(60), resultingTxnId = 91,
            status = RawMessageStatus.AUTO_MATCHED, body = "Coffee")
        val newer = b.copy(id = 11, postedAt = time, resultingTxnId = 92,
            status = RawMessageStatus.AUTO_MATCHED, body = "Coffee")
        val ignored = a.copy(id = 12, postedAt = time.plusSeconds(60))
        val deleted = a.copy(id = 13, postedAt = time.plusSeconds(120), resultingTxnId = 93,
            status = RawMessageStatus.DELETED)
        val failed = a.copy(id = 14, postedAt = time.plusSeconds(120), status = RawMessageStatus.FAILED_RETRYABLE)
        val lastMonth = older.copy(id = 15, postedAt = Instant.parse("2026-09-30T12:00:00Z"))
        val state = FinanceCapturedMessagesUiState(selectedMonth = YearMonth.of(2026, 10),
            messages = listOf(older, ignored, newer, deleted, failed, lastMonth))
        assertEquals(listOf(14L, 13L, 12L, 11L, 10L), state.visibleMessages.map { it.id })
        assertEquals(listOf(11L, 10L), state.copy(trackingFilter = CapturedTrackingFilter.TRACKED).visibleMessages.map { it.id })
        assertEquals(listOf(14L, 13L, 12L), state.copy(trackingFilter = CapturedTrackingFilter.NOT_TRACKED).visibleMessages.map { it.id })
        assertEquals(listOf(10L), state.copy(trackingFilter = CapturedTrackingFilter.TRACKED,
            selectedApps = setOf(a.appKey), searchQuery = "coffee").visibleMessages.map { it.id })
        assertTrue(state.copy(trackingFilter = CapturedTrackingFilter.NOT_TRACKED,
            selectedApps = setOf(b.appKey), searchQuery = "coffee").visibleMessages.isEmpty())
    }
    @Test fun selectedAppSurvivesRecreationAndMonthPagingAndAllAppsClearsIt() = runTest {
        val saved = SavedStateHandle()
        val first = model(saved)
        first.onAppSelected(a.appKey); first.onAppSelected(b.appKey); first.onSearchQueryChanged("Paid"); first.onPreviousMonth()
        first.onTrackingFilterSelected(CapturedTrackingFilter.NOT_TRACKED)
        val restoredSaved = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        val restored = model(restoredSaved)
        assertEquals(setOf(a.appKey, b.appKey), restored.state.value.selectedApps)
        assertEquals(first.state.value.selectedMonth, restored.state.value.selectedMonth)
        assertEquals("Paid", restored.state.value.searchQuery)
        assertEquals(CapturedTrackingFilter.NOT_TRACKED, restored.state.value.trackingFilter)
        restored.onAppSelected(null)
        assertTrue(restored.state.value.selectedApps.isEmpty())
        assertEquals(CapturedTrackingFilter.NOT_TRACKED, restored.state.value.trackingFilter)
        restored.onTrackingFilterSelected(CapturedTrackingFilter.ALL)
        assertEquals(CapturedTrackingFilter.ALL,
            model(SavedStateHandle(restoredSaved.keys().associateWith { restoredSaved.get<Any?>(it) })).state.value.trackingFilter)
    }
    @Test fun unknownSavedTrackingFilterUsesAll() {
        assertEquals(CapturedTrackingFilter.ALL,
            model(SavedStateHandle(mapOf(CAPTURED_TRACKING_FILTER to "retired"))).state.value.trackingFilter)
    }
    @Test fun enablingAnAppPersistsTheReadableChoiceButNeverReprocessesOldMessages() = runTest {
        doSuspendableAnswer { invocation ->
            overrides.value = listOf(invocation.getArgument(0)); Unit
        }.whenever(consent).setTrackedApp(any())
        val model = model()
        withTimeout(5_000) { model.state.first { it.trackingLoaded } }
        model.onTrackApp(a.id)
        withTimeout(5_000) { model.state.first { a.sender in it.enabledApps } }
        model.onTrackApp(a.id)
        verify(consent, times(1)).setTrackedApp(TrackedNotificationApp(a.sender, "Synthetic Chat", true))
        verifyNoInteractions(pipeline)
        assertEquals(RawMessageStatus.IGNORED_APP_NOT_TRACKED, model.state.value.messages.first().status)
        verify(feedback).show("App tracking enabled for future notifications")
    }
    @Test fun failedAppSelectionKeepsMessagesAndRequiresAnotherExplicitTap() = runTest {
        whenever(consent.setTrackedApp(any())).thenThrow(IllegalStateException("synthetic write failure"))
        val model = model()
        withTimeout(5_000) { model.state.first { it.trackingLoaded } }
        model.onTrackApp(a.id)
        withTimeout(5_000) { model.state.first { it.trackingApps.isEmpty() } }
        assertFalse(a.sender in model.state.value.enabledApps)
        verify(consent, times(1)).setTrackedApp(any())
        verifyNoInteractions(pipeline)
        verify(feedback).show("Couldn't enable app tracking. Please try again.")
    }
    @Test fun futureChoiceSavesSourceFormatAndTracksOnlySelectedMessage() = runTest {
        whenever(pipeline.trackCaptured(a.id)).thenReturn(com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestOutcome.NotRelevant)
        val model = model()
        model.onTrack(a.id, futureMatches = true)
        withTimeout(5_000) { model.state.first { a.id !in it.processingIds } }
        val pattern = argumentCaptor<com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPattern>()
        verify(consent).addTrackingPattern(pattern.capture())
        assertEquals(a.sender, pattern.firstValue.sender)
        assertEquals(a.sourceId, pattern.firstValue.sourceId)
        verify(pipeline, times(1)).trackCaptured(a.id)
        verify(consent, never()).setTrackedApp(any())
    }
    @Test fun singleMessageChoiceDoesNotSaveAFormatOrEnableItsApp() = runTest {
        whenever(pipeline.trackCaptured(a.id)).thenReturn(com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestOutcome.NotRelevant)
        val model = model(); model.onTrack(a.id)
        withTimeout(5_000) { model.state.first { a.id !in it.processingIds } }
        verify(pipeline).trackCaptured(a.id)
        verify(consent, never()).addTrackingPattern(any())
        verify(consent, never()).setTrackedApp(any())
    }

}
