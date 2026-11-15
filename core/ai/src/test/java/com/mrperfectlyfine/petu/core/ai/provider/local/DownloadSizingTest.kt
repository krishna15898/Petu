package com.mrperfectlyfine.petu.core.ai.provider.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSizingTest {
    @Test fun `remaining bytes account for an existing partial download`() {
        assertEquals(500_000_000L, remainingDownloadBytes(1_500, 1_000_000_000L))
        assertEquals(0L, remainingDownloadBytes(475, 600_000_000L))
    }

    @Test fun `space check retains headroom and tolerates unknown filesystem reports`() {
        val remaining = 500_000_000L
        assertFalse(hasEnoughDownloadSpace(remaining, remaining))
        assertTrue(hasEnoughDownloadSpace(remaining + DOWNLOAD_FREE_SPACE_HEADROOM_BYTES, remaining))
        assertTrue(hasEnoughDownloadSpace(0L, remaining))
        assertTrue(hasEnoughDownloadSpace(1L, null))
    }
}
