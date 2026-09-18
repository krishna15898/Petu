package com.example.petu.feature.finance.domain.split

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class NearbyPeer(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
)

data class PeerSplitShare(
    val peer: NearbyPeer,
    val percent: Int,
)

@Serializable
data class NearbySplitTransfer(
    val protocolVersion: Int = 1,
    val transferId: String = UUID.randomUUID().toString(),
    val senderName: String,
    val amountMinor: Long,
    val merchant: String,
    val category: String,
    val occurredAtEpochMs: Long,
    val note: String? = null,
)

/**
 * Same-Wi-Fi peer discovery + tiny TCP transfer protocol for expense splitting.
 *
 * There is deliberately no cloud account/contact system here: while Petu is open it
 * advertises a DNS-SD service on the LAN. A sender discovers other foreground Petu
 * devices and sends only the split transaction payload the user explicitly confirms.
 */
@Singleton
class FinanceSplitNetwork @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
) {
    private val nsdManager = context.getSystemService(NsdManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _nearbyPeers = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = _nearbyPeers.asStateFlow()

    val localDisplayName: String =
        Build.MODEL.trim().takeIf { it.isNotEmpty() } ?: "Android device"

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registeredServiceName: String? = null
    private val resolving = mutableSetOf<String>()

    @Synchronized
    fun start() {
        if (serverSocket != null) return
        val server = runCatching { ServerSocket(0) }.getOrNull() ?: return
        server.reuseAddress = true
        serverSocket = server
        registerService(server.localPort)
        serverJob = scope.launch {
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
    }

    @Synchronized
    fun stop() {
        stopDiscovery()
        registrationListener?.let { listener ->
            runCatching { nsdManager.unregisterService(listener) }
        }
        registrationListener = null
        registeredServiceName = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        _nearbyPeers.value = emptyList()
    }

    fun startDiscovery() {
        start()
        if (discoveryListener != null) return

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
                discoveryListener = null
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryListener = null
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val serviceName = serviceInfo.serviceName ?: return
                if (serviceName == registeredServiceName) return
                synchronized(resolving) {
                    if (!resolving.add(serviceName)) return
                }
                @Suppress("DEPRECATION")
                nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        synchronized(resolving) { resolving.remove(serviceName) }
                    }

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        synchronized(resolving) { resolving.remove(serviceName) }
                        val resolvedName = resolved.serviceName ?: return
                        if (resolvedName == registeredServiceName) return
                        @Suppress("DEPRECATION")
                        val host = resolved.host?.hostAddress ?: return
                        val port = resolved.port
                        if (port <= 0) return
                        val peer = NearbyPeer(
                            id = resolvedName,
                            name = resolvedName.removePrefix(SERVICE_NAME_PREFIX).ifBlank { "Petu device" },
                            host = host,
                            port = port,
                        )
                        _nearbyPeers.update { peers ->
                            (peers.filterNot { it.id == peer.id } + peer).sortedBy { it.name.lowercase() }
                        }
                    }
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val serviceName = serviceInfo.serviceName ?: return
                _nearbyPeers.update { peers -> peers.filterNot { it.id == serviceName } }
            }
        }
        discoveryListener = listener
        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            discoveryListener = null
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        runCatching { nsdManager.stopServiceDiscovery(listener) }
        discoveryListener = null
        synchronized(resolving) { resolving.clear() }
        _nearbyPeers.value = emptyList()
    }

    suspend fun sendSplit(peer: NearbyPeer, transfer: NearbySplitTransfer): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(peer.host, peer.port), CONNECT_TIMEOUT_MS)
                    socket.soTimeout = READ_TIMEOUT_MS
                    val out = DataOutputStream(socket.getOutputStream())
                    val input = DataInputStream(socket.getInputStream())
                    out.writeUTF(json.encodeToString(NearbySplitTransfer.serializer(), transfer))
                    out.flush()
                    input.readUTF() == ACK
                }
            }.getOrDefault(false)
        }

    private fun registerService(port: Int) {
        val advertised = SERVICE_NAME_PREFIX + localDisplayName
            .replace(Regex("[^A-Za-z0-9 _.-]"), "")
            .take(32)

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = serviceInfo.serviceName
                _nearbyPeers.update { peers -> peers.filterNot { it.id == registeredServiceName } }
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = advertised
            serviceType = SERVICE_TYPE
            this.port = port
        }
        runCatching {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private suspend fun handleIncoming(socket: Socket) {
        socket.use {
            it.soTimeout = READ_TIMEOUT_MS
            val input = DataInputStream(it.getInputStream())
            val out = DataOutputStream(it.getOutputStream())
            val accepted = runCatching {
                val wire = input.readUTF()
                if (wire.length > MAX_WIRE_CHARS) return@runCatching false
                val transfer = json.decodeFromString(NearbySplitTransfer.serializer(), wire)
                acceptTransfer(transfer)
            }.getOrDefault(false)
            runCatching {
                out.writeUTF(if (accepted) ACK else NACK)
                out.flush()
            }
        }
    }

    private suspend fun acceptTransfer(transfer: NearbySplitTransfer): Boolean {
        if (transfer.protocolVersion != PROTOCOL_VERSION) return false
        if (transfer.amountMinor <= 0 || transfer.merchant.isBlank()) return false
        val category = Category.entries.firstOrNull { it.name == transfer.category } ?: return false
        val marker = SPLIT_HASH_PREFIX + transfer.transferId

        // A sender may retry after a socket timeout; acknowledge an already-created
        // split instead of duplicating it.
        if (repository.getAllTxnsSnapshot().any { it.rawMessageHash == marker }) return true

        val splitNote = listOfNotNull(
            transfer.note?.trim()?.takeIf { it.isNotEmpty() },
            "Split from ${transfer.senderName.take(40)}",
        ).joinToString(" · ")

        repository.upsertTxn(
            Txn(
                amountMinor = transfer.amountMinor,
                direction = Direction.DEBIT,
                merchant = transfer.merchant.trim().take(120),
                merchantNormalized = MerchantNormalizer.normalize(transfer.merchant),
                category = category,
                categorySource = CategorySource.USER,
                occurredAt = Instant.ofEpochMilli(transfer.occurredAtEpochMs),
                note = splitNote,
                source = TxnSource.NEARBY_SPLIT,
                sourceApp = transfer.senderName.take(80),
                rawMessageHash = marker,
                needsReview = false,
            ),
        )
        feedback.show("Split received from ${transfer.senderName.take(40)}")
        return true
    }

    private companion object {
        const val SERVICE_TYPE = "_petu-split._tcp."
        const val SERVICE_NAME_PREFIX = "Petu-"
        const val PROTOCOL_VERSION = 1
        const val ACK = "OK"
        const val NACK = "ERROR"
        const val SPLIT_HASH_PREFIX = "nearby-split:"
        const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 5_000
        const val MAX_WIRE_CHARS = 60_000
    }
}
