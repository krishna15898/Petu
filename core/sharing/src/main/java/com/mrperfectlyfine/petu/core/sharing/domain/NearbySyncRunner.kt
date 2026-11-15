package com.mrperfectlyfine.petu.core.sharing.domain

import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** A bounded discovery window; waking work never clears a failed delivery. */
@Singleton
class NearbySyncRunner @Inject constructor(
    private val profiles: ProfileStore,
    private val network: NearbySharingNetwork,
) {
    suspend fun run(owner: String): Boolean {
        if (!profiles.snapshot().nearbyEnabled) return true
        network.acquire(owner)
        return try {
            network.wakePending()
            delay(30_000)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        } finally {
            network.release(owner)
        }
    }
}
