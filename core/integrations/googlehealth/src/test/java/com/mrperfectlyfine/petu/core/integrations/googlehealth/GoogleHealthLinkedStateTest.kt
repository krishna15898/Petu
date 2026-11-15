package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.content.Context
import android.os.Looper
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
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
class GoogleHealthLinkedStateTest {
    @Test fun connectionFlowReadsCurrentGrantAndUpdatesWithoutApiCalls() = runBlocking {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("owned-link-${UUID.randomUUID()}", Context.MODE_PRIVATE)
        val client = HttpClient(MockEngine { error("Observing linkage must not call GoogleHealth") })
        try {
            val repo = GoogleHealthAuthRepositoryImpl(client, prefs, GoogleHealthTokenProvider { error("Observation does not renew tokens") })
            val seen = kotlinx.coroutines.channels.Channel<Boolean>(kotlinx.coroutines.channels.Channel.UNLIMITED)
            val job = launch(Dispatchers.Default) { repo.observeLinked().collect { seen.send(it) } }
            assertFalse(withTimeout(5000) { seen.receive() })
            prefs.edit().putString("google_account", "synthetic@example.test").putString("health_user_id", "test-user").commit()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(withTimeout(5000) { seen.receive() })
            // Refresh/expiry metadata does not silently unlink the saved grant.
            prefs.edit().putLong("fitbit_expires_at", 0).commit()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(seen.tryReceive().isFailure)
            prefs.edit().remove("google_account").commit()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(withTimeout(5000) { seen.receive() })
            job.cancelAndJoin()
        } finally { client.close(); prefs.edit().clear().commit() }
    }
    @Test fun unavailableCredentialStorageFailsClosedWithoutEagerReadsOrNetworkRetries(): Unit = runBlocking {
        var opened = 0
        val client = HttpClient(MockEngine { error("Observing credentials must not call the network") })
        try {
            val repo = GoogleHealthAuthRepositoryImpl(client, dagger.Lazy<android.content.SharedPreferences> {
                opened++; throw java.io.IOException("synthetic keystore failure")
            }, GoogleHealthTokenProvider { error("Unknown account must not authorize") })
            assertEquals(0, opened)
            assertNull(repo.observeUserId().first())
            assertEquals(1, opened)
        } finally { client.close() }
    }

}
