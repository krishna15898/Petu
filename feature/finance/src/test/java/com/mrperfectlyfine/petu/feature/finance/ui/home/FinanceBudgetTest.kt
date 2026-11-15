package com.mrperfectlyfine.petu.feature.finance.ui.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.feature.finance.domain.budget.parseBudgetMinor
import com.mrperfectlyfine.petu.feature.finance.domain.budget.FinanceBudgetSettings
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceBudgetTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun amountsKeepPaiseAndRejectPrecisionLossOverflowAndNonPositiveValues() {
        assertEquals(125050L, parseBudgetMinor("1250.50"))
        assertEquals(1L, parseBudgetMinor("0.01"))
        assertEquals(Long.MAX_VALUE, parseBudgetMinor("92233720368547758.07"))
        listOf("", "0", "-1", "1.001", "1e6", "NaN", "92233720368547758.08").forEach {
            assertNull(it, parseBudgetMinor(it))
        }
    }

    @Test fun budgetSurvivesStoreReopenAndRequestsBackupOnlyForSuccessfulChanges() = runBlocking {
        val file = File(files.root, "budget.preferences_pb")
        val backups = mock<AutoBackupScheduler>()
        val gate = BackupStateGate(RuntimeEnvironment.getApplication())
        suspend fun useStore(action: suspend (FinanceBudgetSettings) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val data = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                val factory = mock<DataStoreFactory>()
                whenever(factory.forFeature("finance_budget")).thenReturn(data)
                action(FinanceBudgetSettings(factory, backups, gate))
            } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore { assertNull(it.monthlyLimitMinor.first()); it.setMonthlyLimit(125050L) }
        useStore {
            assertEquals(125050L, it.monthlyLimitMinor.first())
            assertTrue(runCatching { it.setMonthlyLimit(0) }.exceptionOrNull() is IllegalArgumentException)
            assertEquals(125050L, it.monthlyLimitMinor.first())
            verify(backups, times(1)).requestBackup()
            it.setMonthlyLimit(null)
        }
        useStore { assertNull(it.monthlyLimitMinor.first()) }
        verify(backups, times(2)).requestBackup()
    }
}
