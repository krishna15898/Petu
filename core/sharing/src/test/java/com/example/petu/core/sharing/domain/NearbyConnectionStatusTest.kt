package com.example.petu.core.sharing.domain

import org.junit.Assert.*
import org.junit.Test

class NearbyConnectionStatusTest {
    @Test fun failedProbeKeepsRetryGuidanceEvenWhenOtherPeersAreAvailable() {
        assertTrue(nearbyConnectionStatus(0, 1).contains("Retry"))
        assertTrue(nearbyConnectionStatus(2, 1).contains("Retry"))
        assertFalse(nearbyConnectionStatus(0, 0).contains("Retry"))
        assertEquals("1 person nearby · shares sync automatically", nearbyConnectionStatus(1, 0))
        assertEquals("2 people nearby · shares sync automatically", nearbyConnectionStatus(2, 0))
    }
}
