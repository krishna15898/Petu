package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class LoggedMealDayBoundaryTest {
    private val context = RuntimeEnvironment.getApplication()
    private val directExecutor = Executor { it.run() }
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(directExecutor)
        .setTransactionExecutor(directExecutor)
        .build()
    private val meals = RoomMealLoggerImpl(
        database.loggedMealDao(), database.savedMealDao(), mock(), BackupStateGate(context),
    )

    @After
    fun close() = database.close()

    @Test
    fun `midnight belongs only to the day that starts there`() = runBlocking {
        val start = Instant.parse("2026-10-10T00:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-10-11T00:00:00Z").toEpochMilli()
        assertPartition(
            date = LocalDate.of(2026, 10, 10),
            zone = ZoneId.of("UTC"),
            fixtures = listOf(meal(1, start - 1), meal(2, start), meal(3, end)),
            previous = listOf(1L), current = listOf(2L), next = listOf(3L),
        )
    }

    @Test
    fun `spring transition queries the captured zones 23 hour day`() = runBlocking {
        // New York changes from UTC-5 to UTC-4 during this local day.
        val start = Instant.parse("2026-03-08T05:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-03-09T04:00:00Z").toEpochMilli()
        assertPartition(
            date = LocalDate.of(2026, 3, 8),
            zone = ZoneId.of("America/New_York"),
            fixtures = listOf(meal(1, start - 1), meal(2, start), meal(3, end - 1), meal(4, end)),
            previous = listOf(1L), current = listOf(3L, 2L), next = listOf(4L),
        )
    }

    @Test
    fun `fall transition queries the captured zones full 25 hour day`() = runBlocking {
        // New York changes from UTC-4 to UTC-5 during this local day.
        val start = Instant.parse("2026-11-01T04:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-11-02T05:00:00Z").toEpochMilli()
        assertPartition(
            date = LocalDate.of(2026, 11, 1),
            zone = ZoneId.of("America/New_York"),
            fixtures = listOf(meal(1, start - 1), meal(2, start), meal(3, end - 1), meal(4, end)),
            previous = listOf(1L), current = listOf(3L, 2L), next = listOf(4L),
        )
    }

    private suspend fun assertPartition(
        date: LocalDate,
        zone: ZoneId,
        fixtures: List<LoggedMeal>,
        previous: List<Long>,
        current: List<Long>,
        next: List<Long>,
    ) {
        database.loggedMealDao().insertAll(fixtures)
        assertEquals(previous, meals.getMealsForDate(date.minusDays(1), zone).first().map { it.id })
        assertEquals(current, meals.getMealsForDate(date, zone).first().map { it.id })
        assertEquals(next, meals.getMealsForDate(date.plusDays(1), zone).first().map { it.id })
        assertEquals(fixtures.sortedByDescending { it.timestamp }, meals.getAllMeals().first())
    }

    private fun meal(id: Long, timestamp: Long) = LoggedMeal(
        id = id,
        foodName = "Boundary meal $id",
        imageFileName = "boundary-$id.jpg",
        timestamp = timestamp,
        nutrients = listOf(NutrientDetail("Calories", 100.0 + id, "kcal")),
    )
}
