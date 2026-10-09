package com.example.petu.feature.period.data.repository

import android.content.Context
import androidx.room.Room
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.period.data.db.PeriodDatabase
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import com.example.petu.feature.period.domain.service.PeriodBackupContributor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import com.example.petu.feature.period.data.model.CycleEntry
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonObject

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodSymptomPersistenceTest {
    private val date = LocalDate.of(2026, 10, 6)
    private val context: Context = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder(context, PeriodDatabase::class.java).allowMainThreadQueries().build()
    private val scheduler = mock<AutoBackupScheduler>()
    private val cycleOverride = MutableStateFlow<Int?>(null)
    private val periodOverride = MutableStateFlow<Int?>(null)
    private val preferences = mock<PeriodPreferences>().also {
        whenever(it.averageCycleLengthOverrideDays).thenReturn(cycleOverride)
        whenever(it.averagePeriodLengthOverrideDays).thenReturn(periodOverride)
    }
    private val repository = RoomPeriodRepositoryImpl(database.cycleEntryDao(), database.symptomLogDao(), preferences, scheduler)

    @After
    fun close() {
        database.close()
    }

    @Test
    fun `saving a day replaces the entire selection and note without touching other dates`() = runBlocking {
        val other = SymptomLog(id = 4, date = date.minusDays(1), tag = SymptomTag.BLOATING, note = "Earlier note")
        database.symptomLogDao().insertAll(
            listOf(
                SymptomLog(id = 1, date = date, tag = SymptomTag.HEADACHE, note = "Old note"),
                SymptomLog(id = 2, date = date, tag = SymptomTag.HEADACHE, note = "Duplicate"),
                SymptomLog(id = 3, date = date, tag = SymptomTag.FATIGUE),
                other,
            ),
        )
        repository.saveSymptomLogsForDate(date, setOf(SymptomTag.HEADACHE, SymptomTag.CRAMPS), "  New shared note  ")

        val saved = database.symptomLogDao().getForDateSnapshot(date)
        assertEquals(setOf(SymptomTag.HEADACHE, SymptomTag.CRAMPS), saved.map { it.tag }.toSet())
        assertEquals(2, saved.size)
        assertTrue(saved.all { it.note == "New shared note" })
        assertEquals(1L, saved.single { it.tag == SymptomTag.HEADACHE }.id)
        assertEquals(listOf(other), database.symptomLogDao().getForDateSnapshot(other.date))
        verify(scheduler, times(1)).requestBackup()
    }

    @Test
    fun `failed replacement rolls back removed rows and does not request backup`() = runBlocking {
        val existing = SymptomLog(id = 1, date = date, tag = SymptomTag.FATIGUE, note = "Saved note")
        database.symptomLogDao().upsert(existing)
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject_symptom_insert BEFORE INSERT ON symptom_logs BEGIN SELECT RAISE(ABORT, 'insert rejected'); END",
        )

        try {
            repository.saveSymptomLogsForDate(date, setOf(SymptomTag.HEADACHE), "Replacement")
            fail("Expected the failed insert to abort the entire save")
        } catch (_: android.database.sqlite.SQLiteException) {
            // The delete must have rolled back along with the failed insert.
        }

        assertEquals(listOf(existing), database.symptomLogDao().getForDateSnapshot(date))
        verify(scheduler, never()).requestBackup()
    }

    @Test
    fun `committed cycles symptoms notes and valid overrides survive backup export wipe and restore`() = runBlocking {
        cycleOverride.value = 30
        periodOverride.value = 7
        repository.upsertCycleEntry(CycleEntry(startDate = date.minusDays(28), endDate = date.minusDays(24)))
        val committedCycles = repository.getAllCycleEntriesSnapshot()
        repository.saveSymptomLogsForDate(date, setOf(SymptomTag.HEADACHE, SymptomTag.FATIGUE), "Together in history")
        repository.saveSymptomLogsForDate(date.minusDays(1), setOf(SymptomTag.CRAMPS), null)
        val committed = repository.getAllSymptomLogsSnapshot().sortedBy { it.id }
        val backup = PeriodBackupContributor(repository)
        val exported = backup.export(object : BackupWriteContext {
            override suspend fun putFile(relativePath: String, source: File) = Unit
        })

        assertEquals("30", exported.jsonObject.getValue("averageCycleLengthOverrideDays").jsonPrimitive.content)
        assertEquals("7", exported.jsonObject.getValue("averagePeriodLengthOverrideDays").jsonPrimitive.content)

        database.cycleEntryDao().deleteAll()
        database.symptomLogDao().deleteAll()
        backup.import(JsonObject(exported.jsonObject - "sharing"), 1, object : BackupReadContext {
            override suspend fun getFile(relativePath: String): File? = null
        })

        assertEquals(committed, repository.getAllSymptomLogsSnapshot().sortedBy { it.id })
        assertEquals(committedCycles, repository.getAllCycleEntriesSnapshot())
        verify(preferences).setAverageCycleLengthOverrideDays(30)
        verify(preferences).setAveragePeriodLengthOverrideDays(7)
        assertEquals(2, backup.version)
    }

    @Test
    fun `older invalid override values restore with computed defaults while retaining cycle rows`() = runBlocking {
        cycleOverride.value = 0
        periodOverride.value = -1
        val cycle = CycleEntry(id = 5, startDate = date, endDate = date.plusDays(4))
        database.cycleEntryDao().upsert(cycle)
        val backup = PeriodBackupContributor(repository)
        val exported = backup.export(object : BackupWriteContext {
            override suspend fun putFile(relativePath: String, source: File) = Unit
        })
        database.cycleEntryDao().deleteAll()
        backup.import(exported, backup.version, object : BackupReadContext {
            override suspend fun getFile(relativePath: String): File? = null
        })
        assertEquals(listOf(cycle), repository.getAllCycleEntriesSnapshot())
        verify(preferences).setAverageCycleLengthOverrideDays(null)
        verify(preferences).setAveragePeriodLengthOverrideDays(null)
    }
}
