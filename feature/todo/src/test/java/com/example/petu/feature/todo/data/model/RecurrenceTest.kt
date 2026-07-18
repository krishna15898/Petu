package com.example.petu.feature.todo.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

class RecurrenceTest {

    private val zone = ZoneId.systemDefault()

    /** Builds an Instant for a given zoned local date-time, in the same zone the
     * production code uses (ZoneId.systemDefault()), so tests are zone-agnostic. */
    private fun at(year: Int, month: Int, day: Int, hour: Int = 9): Instant =
        java.time.ZonedDateTime.of(year, month, day, hour, 0, 0, 0, zone).toInstant()

    @Test
    fun `Daily defaults to a 1-day interval`() {
        val from = at(2026, 1, 15)

        val next = Recurrence.Daily().nextOccurrenceAfter(from)

        assertEquals(at(2026, 1, 16), next)
    }

    @Test
    fun `Daily honors a custom interval`() {
        val from = at(2026, 1, 15)

        val next = Recurrence.Daily(interval = 3).nextOccurrenceAfter(from)

        assertEquals(at(2026, 1, 18), next)
    }

    @Test
    fun `Daily coerces a non-positive interval up to 1`() {
        val from = at(2026, 1, 15)

        val next = Recurrence.Daily(interval = 0).nextOccurrenceAfter(from)

        assertEquals(at(2026, 1, 16), next)
    }

    @Test
    fun `Weekly finds the next single matching weekday, wrapping into next week`() {
        // Jan 15 2026 is a Thursday.
        val thursday = at(2026, 1, 15)

        val next = Recurrence.Weekly(days = setOf(DayOfWeek.THURSDAY)).nextOccurrenceAfter(thursday)

        assertEquals(at(2026, 1, 22), next) // next Thursday, one week later
    }

    @Test
    fun `Weekly with multiple days picks the nearest one after from`() {
        // Jan 15 2026 is a Thursday; Monday and Wednesday should both be candidates,
        // with Monday (Jan 19) being the nearer one.
        val thursday = at(2026, 1, 15)

        val next = Recurrence.Weekly(days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)).nextOccurrenceAfter(thursday)

        assertEquals(at(2026, 1, 19), next)
    }

    @Test
    fun `Weekly never returns the same day as from, even if from's weekday is selected`() {
        // Jan 15 2026 is a Thursday, and Thursday is in the selected set - should still
        // roll forward to the following Thursday, not return "from" itself.
        val thursday = at(2026, 1, 15)

        val next = Recurrence.Weekly(days = setOf(DayOfWeek.THURSDAY, DayOfWeek.MONDAY)).nextOccurrenceAfter(thursday)

        assertEquals(at(2026, 1, 19), next) // the following Monday, not the same Thursday
    }

    @Test
    fun `Weekly with no days throws`() {
        val from = at(2026, 1, 15)

        assertThrows(IllegalArgumentException::class.java) {
            Recurrence.Weekly(days = emptySet()).nextOccurrenceAfter(from)
        }
    }

    @Test
    fun `Monthly defaults to a 1-month interval on the configured day`() {
        val from = at(2026, 1, 10)

        val next = Recurrence.Monthly(dayOfMonth = 15).nextOccurrenceAfter(from)

        assertEquals(at(2026, 2, 15), next)
    }

    @Test
    fun `Monthly honors a custom interval`() {
        val from = at(2026, 1, 10)

        val next = Recurrence.Monthly(dayOfMonth = 5, interval = 3).nextOccurrenceAfter(from)

        assertEquals(at(2026, 4, 5), next)
    }

    @Test
    fun `Monthly clamps day-of-month to the shorter target month`() {
        // Jan 31 -> next month is February, which never has a 31st.
        val from = at(2026, 1, 31)

        val next = Recurrence.Monthly(dayOfMonth = 31).nextOccurrenceAfter(from)

        assertEquals(at(2026, 2, 28), next) // 2026 is not a leap year
    }

    @Test
    fun `Yearly defaults to a 1-year interval`() {
        val from = at(2026, 3, 10)

        val next = Recurrence.Yearly().nextOccurrenceAfter(from)

        assertEquals(at(2027, 3, 10), next)
    }

    @Test
    fun `Yearly honors a custom interval`() {
        val from = at(2026, 3, 10)

        val next = Recurrence.Yearly(interval = 2).nextOccurrenceAfter(from)

        assertEquals(at(2028, 3, 10), next)
    }

    @Test
    fun `Yearly from Feb 29 on a leap year clamps to Feb 28 on a non-leap target year`() {
        val leapDayFrom = at(2024, 2, 29)

        val next = Recurrence.Yearly().nextOccurrenceAfter(leapDayFrom)

        assertEquals(at(2025, 2, 28), next)
    }
}
