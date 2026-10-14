package com.example.petu.feature.finance.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.example.petu.feature.finance.domain.ingestion.IngestPipeline
import com.example.petu.feature.finance.domain.ingestion.notification.NotificationAppCatalog
import com.example.petu.feature.finance.domain.ingestion.notification.TrackedNotificationApp
import com.example.petu.feature.finance.domain.repository.FinanceRepository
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
        Dispatchers.setMain(UnconfinedTestDispatcher())
        whenever(consent.trackedApps).thenReturn(overrides)
        whenever(catalog.ownPackage).thenReturn("com.srikrishna.petu")
    }
    @After fun close() { store.clear(); Dispatchers.resetMain() }
    private fun model(saved: SavedStateHandle = SavedStateHandle()): FinanceCapturedMessagesViewModel {
        val repository = mock<FinanceRepository>()
        whenever(repository.getAllRawMessages()).thenReturn(flowOf(listOf(a, b)))
        return FinanceCapturedMessagesViewModel(repository, pipeline, feedback,
            BackupStateGate(RuntimeEnvironment.getApplication()), saved, catalog, consent).also {
            store.put("model-${modelCount++}", it)
        }
    }
    @Test fun appFilterCombinesWithSearchAndMonthWithoutMergingIdenticalLabels() {
        val month = YearMonth.now()
        val state = FinanceCapturedMessagesUiState(selectedMonth = month,
            messages = listOf(a, b.copy(sourceLabel = a.sourceLabel), a.copy(id = 3, body = "Coffee"),
                a.copy(id = 4, postedAt = a.postedAt.minusSeconds(90 * 86400))))
        assertEquals(2, state.appChoices.size)
        assertEquals(listOf(1L, 3L), state.copy(selectedApp = a.appKey).visibleMessages.map { it.id })
        assertEquals(listOf(3L), state.copy(selectedApp = a.appKey, searchQuery = "coffee").visibleMessages.map { it.id })
        assertTrue(state.copy(selectedApp = b.appKey, searchQuery = "coffee").visibleMessages.isEmpty())
        assertTrue(state.copy(selectedApp = "notification:missing.app").visibleMessages.isEmpty())
    }
    @Test fun selectedAppSurvivesRecreationAndMonthPagingAndAllAppsClearsIt() = runTest {
        val saved = SavedStateHandle()
        val first = model(saved)
        first.onAppSelected(a.appKey); first.onSearchQueryChanged("Paid"); first.onPreviousMonth()
        val restored = model(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        assertEquals(a.appKey, restored.state.value.selectedApp)
        assertEquals(first.state.value.selectedMonth, restored.state.value.selectedMonth)
        assertEquals("Paid", restored.state.value.searchQuery)
        restored.onAppSelected(null)
        assertNull(restored.state.value.selectedApp)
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
}
