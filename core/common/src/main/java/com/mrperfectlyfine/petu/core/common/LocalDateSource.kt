package com.mrperfectlyfine.petu.core.common

import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LocalDay(val date: LocalDate, val zone: ZoneId)

/** Current local day, refreshed at the next local midnight and on foregrounding. */
@Singleton
class LocalDateSource internal constructor(
    private val clock: Clock,
    private val zone: () -> ZoneId,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(@DefaultDispatcher dispatcher: CoroutineDispatcher) : this(
        Clock.systemUTC(), ZoneId::systemDefault, CoroutineScope(SupervisorJob() + dispatcher),
    )

    private val lock = Any()
    private var timer: Job? = null
    private val mutableCurrent = MutableStateFlow(sample())
    val current: StateFlow<LocalDay> = mutableCurrent.asStateFlow()

    init { refresh() }

    private fun sample(): LocalDay {
        val currentZone = zone()
        return LocalDay(clock.instant().atZone(currentZone).toLocalDate(), currentZone)
    }

    fun refresh(): Unit = synchronized(lock) {
        val currentZone = zone()
        val now = clock.instant()
        val day = LocalDay(now.atZone(currentZone).toLocalDate(), currentZone)
        mutableCurrent.value = day
        timer?.cancel()
        val nextMidnight = day.date.plusDays(1).atStartOfDay(currentZone).toInstant()
        val untilMidnight = Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1)
        timer = scope.launch {
            delay(untilMidnight)
            refresh()
        }
    }
}
