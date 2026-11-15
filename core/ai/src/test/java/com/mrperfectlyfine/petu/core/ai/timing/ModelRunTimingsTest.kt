package com.mrperfectlyfine.petu.core.ai.timing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelRunTimingsTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun modelAverageUsesLastTenAcrossTasksWhileEachTaskRetainsItsOwnTen() {
        val samples = (1..20).map { ModelRunTiming("a", "meal", it * 1000L, true) } +
            (1..3).map { ModelRunTiming("a", "spend", it * 100L, it != 2) } +
            ModelRunTiming("b", "meal", 999999, true)
        val retained = retainRecentTimings(samples)
        assertEquals(14, retained.size)
        val overview = retained.averageFor("a")!!
        assertEquals(10, overview.count)
        assertEquals(1, overview.failed)
        assertEquals(((14..20).sum() * 1000.0 + 600) / 10, overview.averageMillis, 0.001)
        assertEquals(15500.0, retained.averageFor("a", "meal")!!.averageMillis, 0.001)
        assertEquals(200.0, retained.averageFor("a", "spend")!!.averageMillis, 0.001)
        assertNull(retained.averageFor("unknown"))
    }

    @Test fun fewerThanTenAndFailuresAreMeasuredWithoutInventingSamples() {
        val samples = listOf(ModelRunTiming("m", "targets", 4500, true), ModelRunTiming("m", "targets", 1000, false))
        assertEquals(RunTimingAverage(2, 2750.0, 1), samples.averageFor("m"))
    }

    @Test fun completedSamplesSurviveStoreRecreation() = runBlocking {
        val file = File(files.root, "timings.preferences_pb")
        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val first = ModelRunTimings(PreferenceDataStoreFactory.create(scope = firstScope, produceFile = { file }))
        first.record("local-gemma4-e2b", "nutrition.analyze_text", 12345, true)
        first.record("gemini-2.5-flash", "finance.categorize", 2500, false)
        val expected = first.runs.first()
        firstScope.coroutineContext[Job]!!.cancelAndJoin()
        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val second = ModelRunTimings(PreferenceDataStoreFactory.create(scope = secondScope, produceFile = { file }))
            assertEquals(expected, second.runs.first())
        } finally { secondScope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun concurrentCompletionsDoNotLoseOtherTasksAndRemainBounded() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = ModelRunTimings(PreferenceDataStoreFactory.create(scope = scope,
                produceFile = { File(files.root, "concurrent.preferences_pb") }))
            coroutineScope {
                (0..99).map { index -> async { store.record("m", "task${index % 2}", index.toLong(), index % 3 != 0) } }.awaitAll()
            }
            val rows = store.runs.first()
            assertEquals(20, rows.size)
            assertEquals(10, rows.count { it.taskId == "task0" })
            assertEquals(10, rows.count { it.taskId == "task1" })
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }
}
