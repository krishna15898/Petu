package com.mrperfectlyfine.petu.core.sharing.domain

import android.content.Context
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NearbyFailureStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    @Before fun clearDeviceState() {
        assertTrue(context.getSharedPreferences("finance_nearby_failures", Context.MODE_PRIVATE).edit().clear().commit())
    }

    @Test fun recreatedNetworkDoesNotRestartAFailedSession() {
        NearbyFailureStore(context).markSessionFailed()
        val restored = NearbyFailureStore(context)
        val profiles = mock<ProfileStore>()
        val sharing = mock<PeopleRepository>()
        val network = NearbySharingNetwork(context, profiles, sharing, emptySet(), mock(), mock(), restored, BackupStateGate(context))
        network.acquire("periodic-worker")
        network.wakePending()
        network.release("periodic-worker")
        network.start()
        assertTrue(restored.sessionFailed)
        assertTrue(network.status.value.contains("Tap refresh"))
        verifyNoInteractions(profiles, sharing)
    }

    @Test fun failedProbesRemainPausedWhileOtherServicesRemainEligible() {
        NearbyFailureStore(context).markServiceFailed("Petu-failed-person")
        val restored = NearbyFailureStore(context)
        assertFalse(restored.canProbe("Petu-failed-person"))
        assertTrue(restored.canProbe("Petu-new-person"))
        assertTrue(nearbyConnectionStatus(0, restored.failedServiceCount).contains("Tap refresh"))
    }

    @Test fun explicitRetryClearsBothFailureGatesDurably() {
        NearbyFailureStore(context).apply { markSessionFailed(); markServiceFailed("Petu-person") }
        NearbyFailureStore(context).clearForExplicitRetry()
        val restored = NearbyFailureStore(context)
        assertFalse(restored.sessionFailed)
        assertEquals(0, restored.failedServiceCount)
        assertTrue(restored.canProbe("Petu-person"))
    }
}
