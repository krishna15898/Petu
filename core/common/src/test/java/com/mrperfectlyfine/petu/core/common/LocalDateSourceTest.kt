package com.mrperfectlyfine.petu.core.common

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalDateSourceTest {
    private class SchedulerClock(
        private val scheduler: TestCoroutineScheduler,
        private val start: Instant,
    ) : Clock() {
        var adjustment: Duration = Duration.ZERO
        var reads = 0
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant {
            reads++
            return start.plusMillis(scheduler.currentTime).plus(adjustment)
        }
    }

    @Test fun midnightRefreshesWithoutForegroundOrDataChanges() = runTest {
        val clock = SchedulerClock(testScheduler, Instant.parse("2026-10-09T23:59:58Z"))
        val dates = LocalDateSource(clock, { ZoneOffset.UTC }, backgroundScope)
        runCurrent()
        assertEquals(LocalDate.of(2026, 10, 9), dates.current.value.date)
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(LocalDate.of(2026, 10, 9), dates.current.value.date)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(LocalDay(LocalDate.of(2026, 10, 10), ZoneOffset.UTC), dates.current.value)
    }

    @Test fun delayedWakeSamplesActualDayInsteadOfIncrementingOldDay() = runTest {
        val clock = SchedulerClock(testScheduler, Instant.parse("2026-10-09T23:59:58Z"))
        val dates = LocalDateSource(clock, { ZoneOffset.UTC }, backgroundScope)
        runCurrent()
        clock.adjustment = Duration.ofDays(2)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(LocalDate.of(2026, 10, 12), dates.current.value.date)
    }

    @Test fun shortDstDayUsesNextLocalMidnight() = checkDstMidnight(LocalDate.of(2026, 3, 29), 23)

    @Test fun longDstDayUsesNextLocalMidnight() = checkDstMidnight(LocalDate.of(2026, 10, 25), 25)

    private fun checkDstMidnight(day: LocalDate, hours: Long) = runTest {
        val zone = ZoneId.of("Europe/Berlin")
        val clock = SchedulerClock(testScheduler, day.atStartOfDay(zone).toInstant())
        val dates = LocalDateSource(clock, { zone }, backgroundScope)
        runCurrent()
        advanceTimeBy(Duration.ofHours(hours).toMillis() - 1)
        runCurrent()
        assertEquals(day, dates.current.value.date)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(day.plusDays(1), dates.current.value.date)
    }

    @Test fun foregroundDateCorrectionRearmsAndCancelsPreviousDeadline() = runTest {
        val clock = SchedulerClock(testScheduler, Instant.parse("2026-10-09T23:30:00Z"))
        val dates = LocalDateSource(clock, { ZoneOffset.UTC }, backgroundScope)
        runCurrent()
        clock.adjustment = Duration.ofHours(23)
        dates.refresh()
        runCurrent()
        assertEquals(LocalDate.of(2026, 10, 10), dates.current.value.date)
        val readsAfterRefresh = clock.reads
        advanceTimeBy(Duration.ofMinutes(30).toMillis())
        runCurrent()
        assertEquals(readsAfterRefresh, clock.reads)
        advanceTimeBy(Duration.ofMinutes(60).toMillis())
        runCurrent()
        assertEquals(LocalDate.of(2026, 10, 11), dates.current.value.date)
    }

    @Test fun sameDateZoneChangePublishesAndUsesNewMidnight() = runTest {
        val clock = SchedulerClock(testScheduler, Instant.parse("2026-10-09T22:00:00Z"))
        var zone: ZoneId = ZoneOffset.UTC
        val dates = LocalDateSource(clock, { zone }, backgroundScope)
        runCurrent()
        zone = ZoneId.of("Europe/London")
        dates.refresh()
        runCurrent()
        assertEquals(LocalDay(LocalDate.of(2026, 10, 9), zone), dates.current.value)
        advanceTimeBy(Duration.ofHours(1).toMillis())
        runCurrent()
        assertEquals(LocalDate.of(2026, 10, 10), dates.current.value.date)
        val readsAtNewMidnight = clock.reads
        advanceTimeBy(Duration.ofHours(1).toMillis())
        runCurrent()
        assertEquals(readsAtNewMidnight, clock.reads)
    }
}
