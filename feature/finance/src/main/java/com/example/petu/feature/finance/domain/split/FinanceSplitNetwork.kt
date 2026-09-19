package com.example.petu.feature.finance.domain.split

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import javax.inject.Inject
import javax.inject.Singleton

data class NearbyPeer(
    val id: String,
    val name: String,
    val photoBase64: String?,
    val host: String,
    val port: Int,
)

@Serializable
private data class NearbyRequest(
    val protocolVersion: Int = 2,
    val type: String,
    val sender: NearbyProfile,
    val transfer: SplitTransfer? = null,
)

@Serializable
private data class NearbyReply(
    val protocolVersion: Int = 2,
    val ok: Boolean,
    val profile: NearbyProfile,
    val transferId: String? = null,
)

/**
 * Same-Wi-Fi peer discovery with a durable outbox.
 *
 * Device identity is the random install id in [ProfileStore], not a model name, IP or
 * MAC address. Splits are committed to Room before network delivery; retries always
 * reuse the same transfer id, so an ACK loss cannot duplicate the recipient ledger.
 */
@Singleton
class FinanceSplitNetwork @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val profiles: ProfileStore,
    private val sharing: SharingRepository,
    private val feedback: ActionFeedback,
) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _nearbyPeers = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = _nearbyPeers.asStateFlow()
    private val _status = MutableStateFlow("Nearby sharing is off")
    val status: StateFlow<String> = _status.asStateFlow()

    @Volatile private var engine: Job? = null
    private val owners = linkedSetOf<String>()

    fun start() = acquire("foreground")
    fun stop() = release("foreground")

    @Synchronized
    fun acquire(owner: String) {
        owners.add(owner)

        if (engine?.isActive == true) return
        engine = scope.launch {
            profiles.ensureDeviceId()
            profiles.profile.collectLatest { profile ->
                _nearbyPeers.value = emptyList()
                if (!profile.nearbyEnabled) {
                    _status.value = "Nearby sharing is off"
                } else {
                    while (isActive) {
                        if (!isWifiConnected()) {
                            _status.value = "Waiting for Wi-Fi · queued shares are safe"
                            delay(5_000)
                            continue
                        }
                        try {
                            runSession()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            _status.value = "Nearby sharing interrupted · retrying"
                            delay(5_000)
                        }
                    }
                }
            }
        }
    }

    @Synchronized
    fun release(owner: String) {
        owners.remove(owner)
        if (owners.isNotEmpty()) return
        engine?.cancel()
        engine = null
        _nearbyPeers.value = emptyList()
    }

    fun startDiscovery() = start()
    fun stopDiscovery() = Unit

    fun syncNow() {
        start()
        scope.launch {
            sharing.retryPending()
            _nearbyPeers.value.forEach { peer -> flush(peer) }
        }
    }

    private suspend fun runSession(): Unit = coroutineScope {
        val local = profiles.snapshot().toNearbyProfile().also(NearbyProfile::validate)
        val server = withContext(Dispatchers.IO) { ServerSocket(0).apply { reuseAddress = true } }
        val resolving = mutableSetOf<String>()
        var registeredServiceName: String? = null
        var discoveryListener: NsdManager.DiscoveryListener? = null
        var registrationListener: NsdManager.RegistrationListener? = null

        val acceptJob = launch(Dispatchers.IO) {
            while (isActive) {
                val socket = try {
                    server.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    continue
                }
                launch { handleIncoming(socket) }
            }
        }

        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = serviceInfo.serviceName
            }
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                _status.value = "Could not advertise Petu on this Wi-Fi"
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = registration
        nsd.registerService(
            NsdServiceInfo().apply {
                serviceName = "$SERVICE_PREFIX${local.deviceId}"
                serviceType = SERVICE_TYPE
                port = server.localPort
            },
            NsdManager.PROTOCOL_DNS_SD,
            registration,
        )

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                _status.value = "Looking for Petu people on this Wi-Fi"
            }
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsd.stopServiceDiscovery(this) }
                _status.value = "Nearby discovery is unavailable on this Wi-Fi"
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName ?: return
                if (name == registeredServiceName) return
                synchronized(resolving) {
                    if (!resolving.add(name)) return
                }
                @Suppress("DEPRECATION")
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        synchronized(resolving) { resolving.remove(name) }
                    }
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        synchronized(resolving) { resolving.remove(name) }
                        val host = resolved.host?.hostAddress ?: return
                        val port = resolved.port
                        if (port !in 1..65535) return
                        launch {
                            val peer = probe(host, port) ?: return@launch
                            if (peer.id == local.deviceId) return@launch
                            sharing.remember(NearbyProfile(peer.id, peer.name, peer.photoBase64))
                            _nearbyPeers.update { peers ->
                                (peers.filterNot { it.id == peer.id } + peer).sortedBy { it.name.lowercase() }
                            }
                            flush(peer)
                        }
                    }
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val advertisedId = serviceInfo.serviceName?.removePrefix(SERVICE_PREFIX) ?: return
                _nearbyPeers.update { peers -> peers.filterNot { it.id == advertisedId } }
            }
        }
        discoveryListener = discovery
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)

        val retryJob = launch {
            while (isActive) {
                delay(10_000)
                _nearbyPeers.value.forEach { peer -> flush(peer) }
            }
        }

        try {
            awaitCancellation()
        } finally {
            retryJob.cancel()
            acceptJob.cancel()
            runCatching { discoveryListener?.let(nsd::stopServiceDiscovery) }
            runCatching { registrationListener?.let(nsd::unregisterService) }
            runCatching { server.close() }
            _nearbyPeers.value = emptyList()
        }
    }

    private suspend fun probe(host: String, port: Int): NearbyPeer? = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket.soTimeout = READ_TIMEOUT_MS
                write(
                    socket,
                    NearbyRequest(
                        type = "hello",
                        sender = profiles.snapshot().toNearbyProfile(),
                    ),
                )
                val reply = readReply(socket)
                require(reply.ok && reply.protocolVersion == 2)
                reply.profile.validate()
                NearbyPeer(reply.profile.deviceId, reply.profile.name, reply.profile.photoBase64, host, port)
            }
        }.getOrNull()
    }

    private suspend fun flush(peer: NearbyPeer) {
        val due = sharing.dueFor(peer.id)
        if (due.isEmpty()) return
        for (item in due) {
            try {
                val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson)
                val reply = withContext(Dispatchers.IO) {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(peer.host, peer.port), CONNECT_TIMEOUT_MS)
                        socket.soTimeout = READ_TIMEOUT_MS
                        write(
                            socket,
                            NearbyRequest(
                                type = "split",
                                sender = profiles.snapshot().toNearbyProfile(),
                                transfer = transfer,
                            ),
                        )
                        readReply(socket)
                    }
                }
                if (reply.ok && reply.transferId == item.transferId && reply.profile.deviceId == peer.id) {
                    sharing.markDelivered(item.transferId)
                } else {
                    sharing.markFailed(item.transferId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                sharing.markFailed(item.transferId)
                _nearbyPeers.update { peers -> peers.filterNot { it.id == peer.id } }
                return
            }
        }
    }

    private suspend fun handleIncoming(socket: Socket) {
        socket.use {
            it.soTimeout = READ_TIMEOUT_MS
            val request = readRequest(it)
            require(request.protocolVersion == 2)
            request.sender.validate()
            sharing.remember(request.sender)
            val local = profiles.snapshot().toNearbyProfile()
            when (request.type) {
                "hello" -> write(it, NearbyReply(ok = true, profile = local))
                "split" -> {
                    val transfer = checkNotNull(request.transfer)
                    val result = sharing.receiveSplit(request.sender, transfer)
                    if (result.created) feedback.show("Shared expense received from ${request.sender.name}")
                    write(it, NearbyReply(ok = true, profile = local, transferId = result.transferId))
                }
                else -> write(it, NearbyReply(ok = false, profile = local))
            }
        }
    }

    private fun readRequest(socket: Socket): NearbyRequest =
        json.decodeFromString(NearbyRequest.serializer(), readFrame(socket))

    private fun readReply(socket: Socket): NearbyReply =
        json.decodeFromString(NearbyReply.serializer(), readFrame(socket))

    private fun write(socket: Socket, request: NearbyRequest) =
        writeFrame(socket, json.encodeToString(NearbyRequest.serializer(), request))

    private fun write(socket: Socket, reply: NearbyReply) =
        writeFrame(socket, json.encodeToString(NearbyReply.serializer(), reply))

    private fun readFrame(socket: Socket): String {
        val input = DataInputStream(socket.getInputStream())
        val size = input.readInt()
        require(size in 1..MAX_FRAME_BYTES)
        return String(ByteArray(size).also(input::readFully), Charsets.UTF_8)
    }

    private fun writeFrame(socket: Socket, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size in 1..MAX_FRAME_BYTES)
        DataOutputStream(socket.getOutputStream()).apply {
            writeInt(bytes.size)
            write(bytes)
            flush()
        }
    }

    private fun isWifiConnected(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        return connectivity.getNetworkCapabilities(network)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private companion object {
        const val SERVICE_TYPE = "_petu-split2._tcp."
        const val SERVICE_PREFIX = "Petu-"
        const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 6_000
        const val MAX_FRAME_BYTES = 256 * 1024
    }
}
