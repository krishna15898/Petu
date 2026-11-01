package com.example.petu.core.integrations.fitbit

import android.content.Context
import android.os.Looper
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitLinkedStateTest {
    @Test fun connectionFlowReadsCurrentGrantAndUpdatesWithoutApiCalls() = runTest {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("owned-link-${UUID.randomUUID()}", Context.MODE_PRIVATE)
        val client = HttpClient(MockEngine { error("Observing linkage must not call Fitbit") })
        try {
            val repo = FitbitAuthRepositoryImpl(client, prefs)
            val seen = mutableListOf<Boolean>()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.observeLinked().collect { seen += it } }
            runCurrent(); assertEquals(listOf(false), seen)
            prefs.edit().putString("fitbit_access_token", "synthetic-token").commit()
            shadowOf(Looper.getMainLooper()).idle(); runCurrent()
            assertEquals(listOf(false, true), seen)
            // Refresh/expiry metadata does not silently unlink the saved grant.
            prefs.edit().putLong("fitbit_expires_at", 0).commit()
            shadowOf(Looper.getMainLooper()).idle(); runCurrent()
            assertEquals(listOf(false, true), seen)
            prefs.edit().remove("fitbit_access_token").commit()
            shadowOf(Looper.getMainLooper()).idle(); runCurrent()
            assertEquals(listOf(false, true, false), seen)
            job.cancelAndJoin()
        } finally { client.close(); prefs.edit().clear().commit() }
    }
}
