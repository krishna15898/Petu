package com.mrperfectlyfine.petu.feature.period.data.repository

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.feature.period.data.db.PeriodDatabase
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.domain.repository.DuplicateCycleStartException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodCyclePersistenceTest {
    private val date = LocalDate.of(2026, 10, 9)
    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PeriodDatabase::class.java)
        .allowMainThreadQueries().build()
    private val scheduler = mock<AutoBackupScheduler>()
    private val repository = RoomPeriodRepositoryImpl(database.cycleEntryDao(), database.symptomLogDao(), mock(), scheduler)

    @After
    fun close() = database.close()

    @Test
    fun `invalid end and zero overrides are rejected without writes or backup`() = runBlocking {
        val writes: List<suspend () -> Unit> = listOf(
            { repository.upsertCycleEntry(CycleEntry(startDate = date, endDate = date.minusDays(1))); Unit },
            { repository.setAverageCycleLengthOverrideDays(0) },
            { repository.setAveragePeriodLengthOverrideDays(0) },
            { repository.upsertCycleEntry(CycleEntry(startDate = LocalDate.now().plusDays(1))); Unit },
        )
        writes.forEach { write ->
            try {
                write()
                fail("Expected invalid period data to be rejected")
            } catch (_: IllegalArgumentException) {
                // Validation happens before persistence.
            }
        }
        assertEquals(emptyList<CycleEntry>(), repository.getAllCycleEntriesSnapshot())
        verify(scheduler, never()).requestBackup()
    }

    @Test
    fun `creating a duplicate rejects the write and preserves the original`() = runBlocking {
        val originalId = repository.upsertCycleEntry(CycleEntry(startDate = date, endDate = date.plusDays(4)))
        val original = repository.getCycleEntryById(originalId)
        try {
            repository.upsertCycleEntry(CycleEntry(startDate = date, endDate = date.plusDays(6)))
            fail("Expected duplicate start to be rejected")
        } catch (_: DuplicateCycleStartException) {
            // No mutation or automatic backup is allowed for the rejected write.
        }
        assertEquals(listOf(original), repository.getAllCycleEntriesSnapshot())
        verify(scheduler, times(1)).requestBackup()
    }

    @Test
    fun `editing onto another start is rejected but keeping the same row start is allowed`() = runBlocking {
        val firstId = repository.upsertCycleEntry(CycleEntry(startDate = date, endDate = date.plusDays(4)))
        val secondDate = date.minusDays(28)
        val secondId = repository.upsertCycleEntry(CycleEntry(startDate = secondDate, endDate = secondDate.plusDays(4)))
        val before = repository.getAllCycleEntriesSnapshot()
        try {
            repository.upsertCycleEntry(CycleEntry(id = secondId, startDate = date, endDate = date.plusDays(4)))
            fail("Expected edit conflict to be rejected")
        } catch (_: DuplicateCycleStartException) {
            // Both existing periods remain intact.
        }
        assertEquals(before, repository.getAllCycleEntriesSnapshot())
        val edited = CycleEntry(id = firstId, startDate = date, endDate = date.plusDays(6))
        repository.upsertCycleEntry(edited)
        assertEquals(edited, repository.getCycleEntryById(firstId))
        verify(scheduler, times(3)).requestBackup()
    }
}
