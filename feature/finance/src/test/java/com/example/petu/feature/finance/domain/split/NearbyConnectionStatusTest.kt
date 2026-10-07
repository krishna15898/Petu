package com.example.petu.feature.finance.domain.split

import org.junit.Assert.*
import org.junit.Test

class NearbyConnectionStatusTest {
    @Test fun failedProbeKeepsRetryGuidanceEvenWhenOtherPeersAreAvailable() {
        assertTrue(nearbyConnectionStatus(0, 1).contains("Retry"))
        assertTrue(nearbyConnectionStatus(2, 1).contains("Retry"))
        assertFalse(nearbyConnectionStatus(0, 0).contains("Retry"))
        assertEquals("2 people nearby · shares sync automatically", nearbyConnectionStatus(2, 0))
    }
}
