package com.mrperfectlyfine.petu.feature.finance.ui

import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceSourcesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceCaptureConsentTest {
    private val models = ViewModelStore()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { models.clear(); Dispatchers.resetMain() }

    @Test fun openingSettingsNeverGrantsConsentAndOsSettingsWaitForASuccessfulExplicitSave() = runTest {
        val settings = mock<FinanceConsentState>()
        val consent = MutableStateFlow(false)
        whenever(settings.consentGiven).thenReturn(consent)
        whenever(settings.setConsentGiven(true)).thenThrow(IllegalStateException("synthetic storage failure"))
            .thenAnswer { consent.value = true; Unit }
        val feedback = mock<ActionFeedback>()
        val model = FinanceSourcesViewModel(settings, BackupStateGate(RuntimeEnvironment.getApplication()), feedback)
        models.put("capture", model)
        assertFalse(model.state.value.consentGiven)
        verify(settings, never()).setConsentGiven(any())
        var opens = 0
        model.onConsentGiven { opens++ }
        assertEquals(0, opens)
        assertFalse(model.state.value.consentGiven)
        verify(feedback).show(any())
        model.onConsentGiven { opens++ }
        assertEquals(1, opens)
        assertTrue(model.state.value.consentGiven)
        verify(settings, times(2)).setConsentGiven(true)
    }
}
