package com.mrperfectlyfine.petu.core.sharing.domain

import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NearbyFailureStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    @Before fun clearDeviceState() {
        assertTrue(context.getSharedPreferences("finance_nearby_failures", Context.MODE_PRIVATE).edit().clear().commit())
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
