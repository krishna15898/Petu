package com.example.petu.feature.finance.domain.nearby

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class NearbyPetuPeer(
    val id: String,
    val displayName: String,
)

/**
 * Discovers other foreground Petu installs on the same local network via Android NSD.
 *
 * No Petu account or contact upload is needed: identity is an install-scoped random id
 * plus a human-readable device model. Advertising/discovery run only while the Petu
 * activity is in the foreground.
 */
@Singleton
class NearbySplitDiscovery @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val localId: String = prefs.getString(KEY_INSTALL_ID, null)
        ?: UUID.randomUUID().toString().replace("-", "").take(8).also {
            prefs.edit().putString(KEY_INSTALL_ID, it).apply()
        }
    private val localDisplayName: String = Build.MODEL
        .ifBlank { "Android device" }
        .replace(Regex("[^A-Za-z0-9 ]"), " ")
        .trim()
        .replace(Regex("\\s+"), "_")
        .take(24)
        .ifBlank { "Android_device" }
    private val localServiceName = "$SERVICE_PREFIX-$localId-$localDisplayName"

    private val peerMap = linkedMapOf<String, NearbyPetuPeer>()
    private val _peers = MutableStateFlow<List<NearbyPetuPeer>>(emptyList())
    val peers: StateFlow<List<NearbyPetuPeer>> = _peers.asStateFlow()

    @Volatile
    private var started = false
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    @Synchronized
    fun start() {
        if (started) return
        started = true

        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = registration

        val serviceInfo = NsdServiceInfo().apply {
            serviceName = localServiceName
            serviceType = SERVICE_TYPE
            // Discovery is currently presence-only; no account/server endpoint is needed.
            port = DISCOVERY_PORT
        }
        runCatching {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registration)
        }

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                parsePeer(serviceInfo.serviceName)?.let(::putPeer)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                parsePeer(serviceInfo.serviceName)?.let { removePeer(it.id) }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }
        }
        discoveryListener = discovery
        runCatching { nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery) }
    }

    @Synchronized
    fun stop() {
        if (!started) return
        started = false
        discoveryListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
        registrationListener?.let { runCatching { nsdManager.unregisterService(it) } }
        discoveryListener = null
        registrationListener = null
        peerMap.clear()
        _peers.value = emptyList()
    }

    @Synchronized
    private fun putPeer(peer: NearbyPetuPeer) {
        if (peer.id == localId) return
        peerMap[peer.id] = peer
        _peers.value = peerMap.values.sortedBy { it.displayName.lowercase() }
    }

    @Synchronized
    private fun removePeer(peerId: String) {
        peerMap.remove(peerId)
        _peers.value = peerMap.values.sortedBy { it.displayName.lowercase() }
    }

    private fun parsePeer(serviceName: String): NearbyPetuPeer? {
        if (!serviceName.startsWith("$SERVICE_PREFIX-")) return null
        val parts = serviceName.split("-", limit = 3)
        if (parts.size < 3) return null
        val id = parts[1]
        if (id == localId) return null
        val device = parts[2].replace('_', ' ').trim().ifBlank { "Nearby device" }
        return NearbyPetuPeer(id = id, displayName = "Petu on $device")
    }

    private companion object {
        const val SERVICE_TYPE = "_petu-split._tcp."
        const val SERVICE_PREFIX = "Petu"
        const val DISCOVERY_PORT = 9
        const val PREFS_NAME = "petu_nearby_split"
        const val KEY_INSTALL_ID = "install_id"
    }
}
