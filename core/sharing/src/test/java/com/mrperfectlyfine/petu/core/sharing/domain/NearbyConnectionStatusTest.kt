package com.mrperfectlyfine.petu.core.sharing.domain

import org.junit.Assert.*
import org.junit.Test

class NearbyConnectionStatusTest {
    @Test fun failedProbeKeepsRefreshGuidanceEvenWhenOtherPeersAreAvailable() {
        assertTrue(nearbyConnectionStatus(0, 1).contains("refresh"))
        assertTrue(nearbyConnectionStatus(2, 1).contains("refresh"))
        assertTrue(nearbyConnectionStatus(1, 1).startsWith("1 person nearby"))
        assertFalse(nearbyConnectionStatus(0, 0).contains("refresh"))
        assertEquals("1 person nearby · shares sync automatically", nearbyConnectionStatus(1, 0))
        assertEquals("2 people nearby · shares sync automatically", nearbyConnectionStatus(2, 0))
    }
}
