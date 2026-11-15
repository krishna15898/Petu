package com.mrperfectlyfine.petu.core.sharing.domain

import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*

class NearbySyncRunnerTest {
    @Test fun disabledNearbyConsentDoesNotAcquireOrRetryNetwork() = runBlocking {
        val profiles = mock<ProfileStore>()
        whenever(profiles.snapshot()).thenReturn(LocalProfile(nearbyEnabled = false))
        val network = mock<NearbySharingNetwork>()
        assertTrue(NearbySyncRunner(profiles, network).run("test"))
        verifyNoInteractions(network)
    }

    @Test fun cancellationReleasesTheListeningOwnerWithoutExplicitRetry() = runBlocking {
        val profiles = mock<ProfileStore>()
        whenever(profiles.snapshot()).thenReturn(LocalProfile(nearbyEnabled = true))
        val network = mock<NearbySharingNetwork>()
        val task = launch(start = CoroutineStart.UNDISPATCHED) { NearbySyncRunner(profiles, network).run("test") }
        task.cancelAndJoin()
        verify(network).acquire("test")
        verify(network).wakePending()
        verify(network).release("test")
        verify(network, never()).syncNow()
        Unit
    }

    @Test fun failedWindowReturnsFailureAndStillReleasesOwner() = runBlocking {
        val profiles = mock<ProfileStore>()
        whenever(profiles.snapshot()).thenReturn(LocalProfile(nearbyEnabled = true))
        val network = mock<NearbySharingNetwork>()
        doThrow(IllegalStateException("failed window")).whenever(network).wakePending()
        assertFalse(NearbySyncRunner(profiles, network).run("test"))
        verify(network).release("test")
        verify(network, never()).syncNow()
        Unit
    }
}
