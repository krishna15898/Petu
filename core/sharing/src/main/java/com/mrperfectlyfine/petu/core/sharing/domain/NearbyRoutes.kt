package com.mrperfectlyfine.petu.core.sharing.domain

import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

enum class NearbyTransport { WIFI, BLUETOOTH, NFC }

internal class NearbyRoute(
    val profile: NearbyProfile,
    val transport: NearbyTransport,
    val observedAt: Long = android.os.SystemClock.elapsedRealtime(),
    val exchange: suspend (NearbyRequest) -> NearbyReply,
)

/** Endpoints live only in the active session. Identity and approval live in People. */
internal class NearbyRoutes(private val now: () -> Long = android.os.SystemClock::elapsedRealtime) {
    // An idle phone can sleep through discovery ticks. Wait for the next hello
    // before consuming a queued item on an endpoint that may no longer exist.
    // An NFC route is owned by the bounded foreground tap, never by discovery.
    private fun fresh(route: NearbyRoute) = route.transport == NearbyTransport.NFC || now() - route.observedAt < 30_000L

    private val state = MutableStateFlow<Map<Pair<String, NearbyTransport>, NearbyRoute>>(emptyMap())

    fun put(route: NearbyRoute) {
        state.update { it + ((route.profile.deviceId to route.transport) to route) }
    }

    fun remove(route: NearbyRoute) {
        val key = route.profile.deviceId to route.transport
        state.update { current -> if (current[key] === route) current - key else current }
    }

    fun clear(transport: NearbyTransport) {
        state.update { current -> current.filterKeys { it.second != transport } }
    }

    fun ids(): Set<String> = state.value.keys.mapTo(linkedSetOf()) { it.first }

    fun select(id: String, pinnedKey: String?): NearbyRoute? {
        val current = state.value
        return NearbyTransport.entries.firstNotNullOfOrNull { transport ->
            current[id to transport]?.takeIf { fresh(it) && (pinnedKey == null || it.profile.publicKey == pinnedKey) }
        }
    }

    fun people(): List<NearbyPeer> = state.value.values.filter(::fresh).groupBy { it.profile.deviceId }.values.map { routes ->
        // If a legacy Wi-Fi hello conflicts with an authenticated Bluetooth route,
        // don't present the two keys as routes to the same person.
        val profile = (routes.firstOrNull { it.transport == NearbyTransport.BLUETOOTH } ?: routes.first()).profile
        NearbyPeer(
            profile.deviceId, profile.name, profile.photoBase64, profile.publicKey,
            routes.filter { it.profile.publicKey == profile.publicKey }.mapTo(linkedSetOf()) { it.transport },
        )
    }.sortedBy { it.name.lowercase() }
}
