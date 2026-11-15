package com.mrperfectlyfine.petu.feature.finance.domain.rules

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class AnalysisRuleRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), FinanceDatabase::class.java)
        .allowMainThreadQueries().build()
    private val backups = mock<AutoBackupScheduler>()
    private val repository = AnalysisRuleRepository(db, backups, BackupStateGate(RuntimeEnvironment.getApplication()))
    private fun rule(id: String = "swiggy") = AnalysisRule(
        id = id, name = "Swiggy purchases", matchText = "Paid INR {number} to SWIGGY.",
        fields = "category", prompt = "Category: FOOD_DELIVERY", exampleMessage = "Paid INR 420 to SWIGGY.",
    )
    @After fun close() = db.close()

    @Test fun editsAndTogglesRetainVersionsAndRequestBackup() = runBlocking {
        val first = repository.save(rule())
        val second = repository.save(first.copy(prompt = "Category: Office lunches", enabled = false))
        assertEquals(1, first.revision)
        assertEquals(2, second.revision)
        assertEquals(first, AnalysisRules.decode(repository.versions(first.id).last().snapshotJson))
        assertEquals(second, repository.get(first.id))
        assertEquals(first.createdAtEpochMs, second.createdAtEpochMs)
        verify(backups, times(2)).requestBackup()
    }

    @Test fun staleEditsCannotOverwriteNewerPrompt() = runBlocking {
        val first = repository.save(rule())
        val second = repository.save(first.copy(prompt = "Category: Office lunches"))
        assertTrue(runCatching { repository.save(first.copy(prompt = "Category: GROCERIES")) }.isFailure)
        assertEquals(second, repository.get(first.id))
    }

    @Test fun duplicateEnabledMatchRequiresExplicitResolution() = runBlocking {
        repository.save(rule())
        assertTrue(runCatching { repository.save(rule("duplicate")) }.isFailure)
        assertEquals(1, repository.snapshot().size)
        repository.save(rule("disabled").copy(enabled = false))
        assertEquals(2, repository.snapshot().size)
    }

    @Test fun deleteRemovesRuleAndHistoryAndRequestsBackup() = runBlocking {
        val saved = repository.save(rule())
        repository.delete(saved.id)
        assertNull(repository.get(saved.id))
        assertTrue(repository.versions(saved.id).isEmpty())
        verify(backups, times(2)).requestBackup()
    }
}
