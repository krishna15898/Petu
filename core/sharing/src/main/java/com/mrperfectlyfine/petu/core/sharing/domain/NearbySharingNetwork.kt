package com.mrperfectlyfine.petu.core.sharing.domain

import android.content.Context
import com.mrperfectlyfine.petu.core.common.petuInstallation
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.toNearbyProfile
import com.mrperfectlyfine.petu.core.security.DeviceIdentityCrypto
import com.mrperfectlyfine.petu.core.security.SealedPayload
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class NearbyPeer(
    val id: String,
    val name: String,
    val photoBase64: String?,
    val publicKey: String,
    val host: String,
    val port: Int,
)

@Serializable
internal data class NearbyRequest(
    val protocolVersion: Int = 3,
    val type: String,
    val sender: NearbyProfile,
    val transferId: String? = null,
    val nonceBase64: String? = null,
    val payloadBase64: String? = null,
)

@Serializable
internal data class NearbyReply(
    val protocolVersion: Int = 3,
    val ok: Boolean,
    val profile: NearbyProfile,
    val transferId: String? = null,
    val digest: String? = null,
    val proof: String? = null,
    val waitingForApproval: Boolean = false,
)
private data class WifiLink(val network: Network, val addresses: List<LinkAddress>, val interfaceName: String?)
private data class Candidate(val serviceName: String, val address: InetAddress, val port: Int)

internal enum class NearbyIncomingStage(val event: String) {
    ACCEPT("incoming_accept"), ADMISSION("incoming_admission"), ADMITTED("incoming_admitted"),
    REJECTED("incoming_rejected"), HANDLER("incoming_handler_start"),
    READ_HEADER("incoming_read_header"), READ_BODY("incoming_read_body"), DECODE("incoming_decode"),
    STABLE_ADMISSION("incoming_stable_admission"), PROFILE("incoming_profile"),
    VALIDATE("incoming_validate"), REMEMBER("incoming_remember"), DISPATCH("incoming_dispatch"),
    REPLY_ENCODE("incoming_reply_encode"), REPLY_WRITE("incoming_reply_write"),
    COMPLETE("incoming_complete"), CANCELLED("incoming_cancelled"),
}

/** Process-local counter only; no peer or request content enters diagnostics. */
internal class NearbyIncomingTrace(private val counter: Int, private val verbose: Boolean) {
    private var stage = NearbyIncomingStage.ACCEPT
    fun enter(next: NearbyIncomingStage) {
        stage = next
        if (verbose) PetuDiagnostics.status("nearby", next.event, counter)
    }
    fun failure(error: Exception) = PetuDiagnostics.failure("nearby", "${stage.event}_$counter", error)
}

/**
 * Local, opt-in Wi-Fi sharing. Saved UUIDs are app identities, not verified accounts.
 * Domain data, outboxes and receipts stay with their owning mini-apps.
 * Use a trusted Wi-Fi network. This protocol does not claim Internet authentication.
 */
@Singleton
class NearbySharingNetwork @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val profiles: ProfileStore,
    private val people: PeopleRepository,
    adapters: Set<@JvmSuppressWildcards NearbyDomainAdapter>,
    private val crypto: DeviceIdentityCrypto,
    private val feedback: ActionFeedback,
    private val failures: NearbyFailureStore,
    private val stateGate: BackupStateGate,
) {
    private val domains = adapters.associateBy { it.type }.also {
        require(it.size == adapters.size && it.keys.all { type -> type != "hello" && Regex("[a-z][a-z0-9_]{0,31}").matches(type) })
    }
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verboseDiagnostics = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val incomingSequence = AtomicInteger()
    private val owners = linkedSetOf<String>()
    private var engine: Job? = null
    private val retryGeneration = MutableStateFlow(0L)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val deliveryLock = Mutex()
    private val nearby = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = nearby.asStateFlow()
    private val connectionStatus = MutableStateFlow("Nearby sharing is off")
    val status: StateFlow<String> = connectionStatus.asStateFlow()

    fun start() = acquire("foreground")
    fun stop() = release("foreground")
    fun startDiscovery() = start()
    fun stopDiscovery() = Unit
    @Synchronized
    fun acquire(owner: String) {
        owners.add(owner)
        if (failures.sessionFailed) {
            connectionStatus.value = "Nearby connection failed. Tap refresh in People & sharing to search again."
            return
        }
        if (engine?.isActive == true) return
        if (failures.failedServiceCount > 0) connectionStatus.value = nearbyConnectionStatus(0, failures.failedServiceCount)
        engine = scope.launch {
            try {
                profiles.ensureDeviceId()
                combine(profiles.profile, wifiLinks(), retryGeneration, stateGate.state) { profile, link, _, stability -> Triple(profile, link, stability) }.collectLatest { (profile, link, stability) ->
                    nearby.value = emptyList()
                    when {
                        !stability.isStable -> connectionStatus.value = stability.message ?: "Restore in progress · nearby sharing paused"
                        !profile.nearbyEnabled -> connectionStatus.value = "Nearby sharing is off"
                        failures.sessionFailed -> connectionStatus.value = "Nearby connection failed. Tap refresh in People & sharing to search again."
                        link == null -> connectionStatus.value = if (failures.failedServiceCount > 0)
                            nearbyConnectionStatus(0, failures.failedServiceCount)
                        else "Waiting for Wi-Fi · queued shares are safe"
                        else -> {
                            try { session(link, profile.toNearbyProfile(crypto.publicKeyBase64())) }
                            catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) {
                                failures.markSessionFailed()
                                connectionStatus.value = "Nearby connection failed. Tap refresh in People & sharing to search again."
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                failures.markSessionFailed()
                connectionStatus.value = "Nearby connection failed. Tap refresh in People & sharing to search again."
            }
        }
    }
    @Synchronized
    fun release(owner: String) {
        owners.remove(owner)
        if (owners.isNotEmpty()) return
        engine?.cancel()
        engine = null
        nearby.value = emptyList()
    }
    /** Wake never-attempted deliveries without clearing any failure. */
    fun wakePending() { wake.trySend(Unit) }

    /** Search again without unpausing failed expense or Period deliveries. */
    fun refreshDiscovery(): Job? = restartSession(retryDeliveries = false)

    /** Explicit delivery Retry targets its domain, or all domains when omitted. */
    fun syncNow(domainType: String? = null) {
        restartSession(retryDeliveries = true, domainType = domainType)
    }

    private fun restartSession(retryDeliveries: Boolean, domainType: String? = null): Job? {
        val generation = try { stateGate.captureCommandGeneration() }
        catch (blocked: BackupStateException) {
            connectionStatus.value = blocked.message.orEmpty()
            feedback.show(blocked.message.orEmpty())
            return null
        }
        return scope.launch {
            try {
                stateGate.withStableState(expectedGeneration = generation) {
                    if (retryDeliveries) retryFailedDomains(domainType)
                    failures.clearForExplicitRetry()
                    retryGeneration.update { it + 1 }
                    synchronized(this@NearbySharingNetwork) { owners.firstOrNull()?.let(::acquire) }
                    wake.trySend(Unit)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (blocked: BackupStateException) {
                connectionStatus.value = blocked.message.orEmpty()
                feedback.show(blocked.message.orEmpty())
            }
        }
    }

    internal suspend fun retryFailedDomains(domainType: String?) {
        val selected = domainType?.let { listOf(checkNotNull(domains[it]) { "Unknown sharing domain." }) }
            ?: domains.values
        stateGate.withStableState { selected.forEach { it.retryFailed() } }
    }

    private fun wifiLinks(): Flow<WifiLink?> = callbackFlow {
        fun snapshot(excluded: Network? = null): WifiLink? {
            val network = connectivity.allNetworks.firstOrNull {
                it != excluded && connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return null
            val properties = connectivity.getLinkProperties(network)
            val addresses = properties?.linkAddresses.orEmpty()
            return if (addresses.isEmpty()) null else WifiLink(network, addresses, properties?.interfaceName)
        }
        trySend(snapshot())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(snapshot()) }
            override fun onLost(network: Network) { trySend(snapshot(network)) }
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) { trySend(snapshot()) }
        }
        connectivity.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), callback)
        awaitClose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()

    private suspend fun session(link: WifiLink, local: NearbyProfile): Unit = coroutineScope {
        local.validate()
        val wifiInterfaceIndex = link.interfaceName?.let { NetworkInterface.getByName(it)?.index }
        val sessionScope = this
        val server = ServerSocket(0)
        val sockets = ConcurrentHashMap.newKeySet<Socket>()
        val closed = AtomicBoolean(false)
        val failed = AtomicBoolean(false)
        val services = ConcurrentHashMap<String, NsdServiceInfo>()
        val serviceIds = ConcurrentHashMap<String, String>()
        val lastSeen = ConcurrentHashMap<String, Long>()
        val queued = ConcurrentHashMap.newKeySet<String>()
        val resolutions = Channel<NsdServiceInfo>(32)
        val inbound = Semaphore(4)
        val outbound = Semaphore(4)
        val multicast = context.applicationContext.getSystemService(WifiManager::class.java)
            .createMulticastLock("petu-nearby-sharing").apply { setReferenceCounted(false) }
        fun localAddresses(): List<InetAddress> = checkNotNull(NetworkInterface.getNetworkInterfaces()) {
            "Local interfaces unavailable."
        }.toList().flatMap { it.inetAddresses.toList() }
        fun allowed(address: InetAddress): Boolean =
            allowedNearbyEndpoint(address, link.addresses, wifiInterfaceIndex, localAddresses())
        fun queue(info: NsdServiceInfo) {
            if (!closed.get() && failures.canProbe(info.serviceName) && queued.add(info.serviceName) && resolutions.trySend(info).isFailure) queued.remove(info.serviceName)
        }
        fun offline(id: String) { nearby.update { peers -> peers.filterNot { it.id == id } } }
        suspend fun exchange(
            address: InetAddress,
            port: Int,
            request: NearbyRequest,
            onStage: (String) -> Unit = {},
        ): NearbyReply = outbound.withPermit {
            onStage("probe_exchange_admission")
            require(allowed(address) && port in 1..65535)
            onStage("probe_socket_create")
            link.network.socketFactory.createSocket().use { socket ->
                sockets.add(socket)
                try {
                    onStage("probe_connect")
                    socket.connect(InetSocketAddress(address, port), 4_000)
                    socket.soTimeout = 6_000
                    onStage("probe_encode")
                    val frame = nearbyJson.encodeToString(NearbyRequest.serializer(), request)
                    onStage("probe_write")
                    writeFrame(socket, frame)
                    onStage("probe_read")
                    var readStage = "probe_read_header"
                    val replyFrame = try {
                        readFrame(socket) {
                            readStage = if (it == FrameReadStage.HEADER) "probe_read_header" else "probe_read_body"
                            if (verboseDiagnostics) PetuDiagnostics.event("nearby", readStage)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        PetuDiagnostics.failure("nearby", readStage, error)
                        throw error // Preserve the caller's outer probe_read failure stage.
                    }
                    onStage("probe_decode")
                    nearbyJson.decodeFromString(NearbyReply.serializer(), replyFrame).also {
                        onStage("probe_validate")
                        require(it.protocolVersion == 3)
                        it.profile.validate()
                    }
                } finally { sockets.remove(socket) }
            }
        }
        suspend fun flush() = deliveryLock.withLock {
            for (peer in nearby.value.toList()) {
                for (domain in domains.values) {
                    var sent = 0
                    while (sent++ < 20) {
                        val more = stateGate.withStableState {
                            val profile = profiles.snapshot()
                            if (!profile.nearbyEnabled) return@withStableState false
                            val sender = profile.toNearbyProfile(local.publicKey)
                            val item = domain.dueFor(peer.id).firstOrNull() ?: return@withStableState false
                            try {
                                require(item.recipientDeviceId == peer.id)
                                if (item.senderDeviceId != sender.deviceId) {
                                    domain.blockForeignDelivery(item.transferId)
                                    return@withStableState true
                                }
                                val saved = people.savedPerson(peer.id)
                                if (saved?.publicKey == null || saved.publicKey != peer.publicKey) {
                                    domain.markFailed(item.transferId, waitingForApproval = true)
                                    return@withStableState true
                                }
                                val aad = payloadAad(domain.type, sender.deviceId, peer.id, item.transferId)
                                val sealed = crypto.seal(peer.publicKey, item.payloadJson.toByteArray(Charsets.UTF_8), aad)
                                val reply = exchange(InetAddress.getByName(peer.host), peer.port, NearbyRequest(
                                    type = domain.type, sender = sender, transferId = item.transferId,
                                    nonceBase64 = sealed.nonceBase64, payloadBase64 = sealed.ciphertextBase64,
                                ))
                                applyReply(domain, item, peer, reply)
                                true
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) {
                                domain.markFailed(item.transferId, waitingForApproval = false)
                                offline(peer.id)
                                false
                            }
                        }
                        if (!more) break
                    }
                }
            }
        }
        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { if (closed.get()) runCatching { nsd.unregisterService(this) } }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) { if (!closed.get()) { failures.markSessionFailed(); failed.set(true); wake.trySend(Unit) } }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { if (!closed.get()) { failures.markSessionFailed(); failed.set(true); wake.trySend(Unit) } }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceFound(info: NsdServiceInfo) {
                if (closed.get() || services.size >= 32 || info.serviceName.startsWith("Petu-${local.deviceId}")) return
                services[info.serviceName] = info
                queue(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                services.remove(info.serviceName)
                serviceIds.remove(info.serviceName)?.let { lastSeen.remove(it); offline(it) }
            }
        }
        try {
            multicast.acquire()
            nsd.registerService(NsdServiceInfo().apply {
                serviceName = "Petu-${local.deviceId}"
                serviceType = context.petuInstallation.nearbyServiceType
                port = server.localPort
                advertisedNearbyEndpoint(link.addresses)?.let { setAttribute(WIFI_ENDPOINT_TXT, it) }
            }, NsdManager.PROTOCOL_DNS_SD, registration)
            nsd.discoverServices(context.petuInstallation.nearbyServiceType, NsdManager.PROTOCOL_DNS_SD, discovery)
            launch {
                while (isActive) {
                    if (verboseDiagnostics) PetuDiagnostics.event("nearby", "incoming_accept_wait")
                    val socket = try { server.accept() } catch (error: Exception) {
                        if (!closed.get() && isActive) PetuDiagnostics.failure("nearby", "incoming_accept_wait", error)
                        break
                    }
                    val trace = incomingTrace()
                    trace.enter(NearbyIncomingStage.ACCEPT)
                    trace.enter(NearbyIncomingStage.ADMISSION)
                    val admitted = try { allowed(socket.inetAddress) && inbound.tryAcquire() }
                    catch (error: Exception) {
                        trace.failure(error)
                        runCatching { socket.close() }
                        throw error
                    }
                    if (!admitted) {
                        trace.enter(NearbyIncomingStage.REJECTED)
                        socket.close()
                        continue
                    }
                    trace.enter(NearbyIncomingStage.ADMITTED)
                    sockets.add(socket)
                    launch {
                        try { handleIncoming(socket, local, trace) }
                        finally { sockets.remove(socket); inbound.release() }
                    }
                }
            }
            // Android 10/11 NSD resolution is serialized. Failed probes wait for explicit Retry.
            launch {
                for (info in resolutions) {
                    var stage = "probe_resolve_start"
                    try {
                        val resolved = resolve(info)
                        if (resolved == null) {
                            failures.markServiceFailed(info.serviceName)
                            connectionStatus.value = nearbyConnectionStatus(nearby.value.size, failures.failedServiceCount)
                            continue
                        }
                        stage = "probe_endpoint"
                        @Suppress("DEPRECATION") val address = selectNearbyEndpoint(
                            resolved.attributes, resolved.host, resolved.port, link.addresses,
                            wifiInterfaceIndex, localAddresses(),
                        )
                        stage = "probe_state"
                        val profile = stateGate.withStableState {
                            val current = profiles.snapshot()
                            if (!current.nearbyEnabled) return@withStableState null
                            val sender = current.toNearbyProfile(local.publicKey)
                            val challenge = java.util.UUID.randomUUID().toString()
                            val reply = exchange(address, resolved.port, NearbyRequest(type = "hello", sender = sender, transferId = challenge)) {
                                stage = it
                            }
                            stage = "probe_response"
                            if (!reply.ok || reply.profile.deviceId == sender.deviceId || closed.get() ||
                                !services.containsKey(info.serviceName)) return@withStableState null
                            stage = "probe_remember"
                            people.remember(reply.profile)
                            applyHelloApproval(reply, challenge, sender)
                            reply.profile
                        } ?: continue
                        stage = "probe_presence"
                        serviceIds[info.serviceName] = profile.deviceId
                        lastSeen[profile.deviceId] = System.currentTimeMillis()
                        val peer = NearbyPeer(
                            profile.deviceId,
                            profile.name,
                            profile.photoBase64,
                            profile.publicKey,
                            address.hostAddress ?: continue,
                            resolved.port,
                        )
                        nearby.update { peers -> (peers.filterNot { it.id == peer.id } + peer).sortedBy { it.name.lowercase() } }
                        wake.trySend(Unit)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        PetuDiagnostics.failure("nearby", stage, error)
                        failures.markServiceFailed(info.serviceName)
                        serviceIds[info.serviceName]?.let(::offline)
                        connectionStatus.value = nearbyConnectionStatus(nearby.value.size, failures.failedServiceCount)
                    }
                    finally { queued.remove(info.serviceName) }
                }
            }
            launch {
                while (isActive) {
                    delay(15_000)
                    services.values.toList().forEach(::queue)
                    wake.trySend(Unit)
                }
            }
            domains.values.forEach { domain -> launch { domain.changes.collect { wake.trySend(Unit) } } }
            while (isActive) {
                check(!failed.get()) { "NSD discovery failed" }
                nearby.update { peers -> peers.filter { System.currentTimeMillis() - (lastSeen[it.id] ?: 0L) < 60_000L } }
                flush()
                connectionStatus.value = nearbyConnectionStatus(nearby.value.size, failures.failedServiceCount)
                withTimeoutOrNull(10_000) { wake.receive() }
            }
        } finally {
            closed.set(true)
            resolutions.close()
            runCatching { nsd.stopServiceDiscovery(discovery) }
            runCatching { nsd.unregisterService(registration) }
            runCatching { server.close() }
            sockets.forEach { runCatching { it.close() } }
            if (multicast.isHeld) multicast.release()
            nearby.value = emptyList()
        }
    }

    /** Called within the stable-state gate after discovery. A nonce prevents replayed approval. */
    internal suspend fun applyHelloApproval(reply: NearbyReply, challenge: String, local: NearbyProfile): Boolean {
        if (!reply.ok || reply.protocolVersion != 3 || reply.transferId != challenge || reply.profile.deviceId == local.deviceId) return false
        val proof = reply.proof ?: return false
        val saved = people.savedPerson(reply.profile.deviceId) ?: return false
        if (saved.publicKey != reply.profile.publicKey) return false
        val valid = try { crypto.verifyProof(reply.profile.publicKey,
            approvalValue(local.deviceId, reply.profile.deviceId, challenge), proof) }
        catch (_: IllegalArgumentException) { false }
        if (!valid) return false
        domains.values.forEach { it.peerApproved(reply.profile.deviceId) }
        return true
    }

    internal suspend fun applyReply(domain: NearbyDomainAdapter, item: NearbyTransfer, peer: NearbyPeer, reply: NearbyReply) {
        require(reply.profile.deviceId == peer.id && reply.profile.publicKey == peer.publicKey && reply.transferId == item.transferId)
        if (reply.ok) {
            require(reply.digest == item.digest && crypto.verifyProof(peer.publicKey,
                ackValue(domain.type, item.transferId, item.digest), requireNotNull(reply.proof)))
            domain.markDelivered(item.transferId)
        } else domain.markFailed(item.transferId, reply.waitingForApproval)
    }

    private fun incomingTrace() = NearbyIncomingTrace(incomingSequence.incrementAndGet(), verboseDiagnostics)

    internal suspend fun handleIncoming(
        socket: Socket,
        local: NearbyProfile,
        trace: NearbyIncomingTrace = incomingTrace(),
    ) {
        trace.enter(NearbyIncomingStage.HANDLER)
        try {
            socket.use {
                it.soTimeout = 6_000
                val frame = readFrame(it) { stage ->
                    trace.enter(if (stage == FrameReadStage.HEADER) NearbyIncomingStage.READ_HEADER else NearbyIncomingStage.READ_BODY)
                }
                trace.enter(NearbyIncomingStage.DECODE)
                val request = nearbyJson.decodeFromString(NearbyRequest.serializer(), frame)
                val reply = receiveRequest(request, local, trace::enter)
                trace.enter(NearbyIncomingStage.REPLY_ENCODE)
                val encoded = nearbyJson.encodeToString(NearbyReply.serializer(), reply)
                trace.enter(NearbyIncomingStage.REPLY_WRITE)
                writeFrame(it, encoded)
            }
            trace.enter(NearbyIncomingStage.COMPLETE)
        } catch (cancelled: CancellationException) {
            trace.enter(NearbyIncomingStage.CANCELLED)
            throw cancelled
        } catch (error: Exception) {
            // Local shutdown may close a blocking read as SocketException after cancellation.
            if (currentCoroutineContext().isActive) trace.failure(error)
            // A malformed peer cannot terminate the server or another delivery.
        }
    }

    internal suspend fun receiveRequest(
        request: NearbyRequest,
        local: NearbyProfile,
        onStage: (NearbyIncomingStage) -> Unit = {},
    ): NearbyReply {
        onStage(NearbyIncomingStage.STABLE_ADMISSION)
        return stateGate.withStableState {
            onStage(NearbyIncomingStage.PROFILE)
            val current = profiles.snapshot()
            require(current.nearbyEnabled)
            val stableLocal = current.toNearbyProfile(local.publicKey)
            onStage(NearbyIncomingStage.VALIDATE)
            require(request.protocolVersion == 3 && request.sender.deviceId != stableLocal.deviceId)
            request.sender.validate()
            onStage(NearbyIncomingStage.REMEMBER)
            people.remember(request.sender)
            onStage(NearbyIncomingStage.DISPATCH)
            if (request.type == "hello") {
                val challenge = request.transferId?.takeIf { runCatching { java.util.UUID.fromString(it).toString() == it }.getOrDefault(false) }
                val approved = people.savedPerson(request.sender.deviceId)?.publicKey == request.sender.publicKey
                NearbyReply(ok = true, profile = stableLocal, transferId = challenge,
                    proof = if (approved && challenge != null) crypto.proof(request.sender.publicKey,
                        approvalValue(request.sender.deviceId, stableLocal.deviceId, challenge)) else null)
            } else {
                val domain = domains[request.type]
                if (domain == null) NearbyReply(ok = false, profile = stableLocal) else {
                    val transferId = checkNotNull(request.transferId)
                    val approved = people.savedPerson(request.sender.deviceId)
                    if (approved?.publicKey == null || approved.publicKey != request.sender.publicKey) {
                        NearbyReply(ok = false, profile = stableLocal, transferId = transferId, waitingForApproval = true)
                    } else {
                        val plaintext = crypto.open(request.sender.publicKey, SealedPayload(
                            nonceBase64 = checkNotNull(request.nonceBase64),
                            ciphertextBase64 = checkNotNull(request.payloadBase64),
                        ), payloadAad(domain.type, request.sender.deviceId, stableLocal.deviceId, transferId)).toString(Charsets.UTF_8)
                        val result = domain.receive(request.sender, transferId, plaintext)
                        require(result.transferId == transferId)
                        result.userMessage?.takeIf { result.acknowledged }?.let(feedback::show)
                        NearbyReply(
                            ok = result.acknowledged, profile = stableLocal, transferId = result.transferId, digest = result.digest,
                            proof = if (result.acknowledged) crypto.proof(request.sender.publicKey,
                                ackValue(domain.type, result.transferId, result.digest)) else null,
                            // A validated, approved peer can still reject invalid/stale domain data.
                            // That is a real failure, not an approval wait to resume on discovery.
                            waitingForApproval = false,
                        )
                    }
                }
            }
        }
    }
    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? {
        val completed = AtomicBoolean(false)
        val resolved = withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine<NsdServiceInfo?> { continuation ->
                try {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            if (continuation.isActive) {
                                completed.set(true)
                                PetuDiagnostics.status("nearby", "probe_resolve_failed", errorCode)
                                continuation.resume(null)
                            }
                        }
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            if (continuation.isActive) {
                                completed.set(true)
                                continuation.resume(serviceInfo)
                            }
                        }
                    })
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    if (continuation.isActive) {
                        completed.set(true)
                        PetuDiagnostics.failure("nearby", "probe_resolve_start", error)
                        continuation.resume(null)
                    }
                }
            }
        }
        if (!completed.get()) PetuDiagnostics.event("nearby", "probe_resolve_timeout")
        return resolved
    }
    private enum class FrameReadStage { HEADER, BODY }
    private fun readFrame(socket: Socket, onStage: (FrameReadStage) -> Unit = {}): String {
        val input = DataInputStream(socket.getInputStream())
        onStage(FrameReadStage.HEADER)
        val size = input.readInt()
        require(size in 1..MAX_FRAME_BYTES)
        onStage(FrameReadStage.BODY)
        return String(ByteArray(size).also(input::readFully), Charsets.UTF_8)
    }
    private fun writeFrame(socket: Socket, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size in 1..MAX_FRAME_BYTES)
        DataOutputStream(socket.getOutputStream()).apply { writeInt(bytes.size); write(bytes); flush() }
    }
    private companion object {
        const val MAX_FRAME_BYTES = 512 * 1024
    }
}

internal val nearbyJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun payloadAad(type: String, senderDeviceId: String, recipientDeviceId: String, transferId: String): String =
    if (type == "split") "petu-split-v3|$senderDeviceId|$recipientDeviceId|$transferId"
    else "petu-nearby-v3|$type|$senderDeviceId|$recipientDeviceId|$transferId"

internal fun ackValue(type: String, transferId: String, digest: String): String =
    if (type == "split") "petu-ack-v3|$transferId|$digest" else "petu-ack-v3|$type|$transferId|$digest"

internal fun sameSubnet(address: ByteArray, network: ByteArray, prefixLength: Int): Boolean {
    if (address.size != network.size || prefixLength !in 0..address.size * 8) return false
    val full = prefixLength / 8
    if ((0 until full).any { address[it] != network[it] }) return false
    val remaining = prefixLength % 8
    if (remaining == 0) return true
    val mask = (0xff shl (8 - remaining)) and 0xff
    return (address[full].toInt() and mask) == (network[full].toInt() and mask)
}

internal fun nearbyConnectionStatus(peerCount: Int, failedProbeCount: Int): String = when {
    failedProbeCount > 0 -> "Couldn't connect to some nearby people. Tap refresh in People & sharing to search again."
    peerCount == 0 -> "Ready on Wi-Fi · looking for people"
    peerCount == 1 -> "1 person nearby · shares sync automatically"
    else -> "$peerCount people nearby · shares sync automatically"
}

/** Domain-separated approval proof; contains no health data and binds both identities. */
internal fun approvalValue(requester: String, approver: String, challenge: String): String =
    "petu-people-approval|$requester|$approver|$challenge"
