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
import android.os.Build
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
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
    val transports: Set<NearbyTransport>,
)

internal class NfcSighting(val peer: NearbyPeer)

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
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val nfcChallenge: String? = null,
)
private data class WifiLink(val network: Network, val addresses: List<LinkAddress>, val interfaceName: String?)
private data class SharingSession(val profile: NearbyProfile, val generation: Long, val retry: Long)
private data class WifiPresence(val route: NearbyRoute, val lastSeen: Long)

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
 * Local, opt-in Wi-Fi, Bluetooth and NFC sharing. Saved UUIDs are app identities, not verified accounts.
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
        require(it.size == adapters.size && it.keys.all { type -> type !in setOf("hello", "nfc_confirm") && Regex("[a-z][a-z0-9_]{0,31}").matches(type) })
    }
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verboseDiagnostics = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val incomingSequence = AtomicInteger()
    private val owners = linkedSetOf<String>()
    private val bluetoothOwner = MutableStateFlow(false)
    private var engine: Job? = null
    private var stopping: Job? = null
    private val bluetooth = NearbyBluetooth(context)
    private val bluetoothChanged = MutableStateFlow(0L)
    private val bluetoothAvailability = MutableStateFlow(BluetoothAvailability.PAUSED)
    val bluetoothStatus: StateFlow<BluetoothAvailability> = bluetoothAvailability.asStateFlow()
    private val wifiAvailability = MutableStateFlow("Wi-Fi paused")
    val wifiStatus: StateFlow<String> = wifiAvailability.asStateFlow()
    private val retryGeneration = MutableStateFlow(0L)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val deliveryLock = Mutex()
    private val nearby = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = nearby.asStateFlow()
    private val recentTap = MutableStateFlow<NfcSighting?>(null)
    internal val recentNfcPeer = recentTap.asStateFlow()
    private val connectionStatus = MutableStateFlow("Nearby sharing is off")
    val status: StateFlow<String> = connectionStatus.asStateFlow()

    fun start() = acquire("foreground")
    fun stop() = release("foreground")
    fun startDiscovery() = start()
    fun stopDiscovery() = Unit
    @Synchronized
    fun acquire(owner: String) {
        owners.add(owner)
        updateBluetoothOwner()
        if (engine?.isActive == true) return
        val previous = stopping
        engine = scope.launch {
            previous?.join()
            try {
                profiles.ensureDeviceId()
                combine(profiles.profile, retryGeneration, stateGate.state) { profile, retry, stability ->
                    Triple(profile, retry, stability)
                }.distinctUntilChanged().collectLatest { (profile, retry, stability) ->
                    try {
                        when {
                            !stability.isStable -> {
                                recentTap.value = null
                                connectionStatus.value = stability.message ?: "Restore in progress · nearby sharing paused"
                            }
                            !profile.nearbyEnabled -> {
                                recentTap.value = null
                                connectionStatus.value = "Nearby sharing is off"
                            }
                            else -> {
                                val local = profile.toNearbyProfile(crypto.publicKeyBase64()).also { it.validate() }
                                activeSession(SharingSession(local, stability.generation, retry))
                            }
                        }
                    } finally {
                        nearby.value = emptyList()
                        bluetoothAvailability.value = BluetoothAvailability.PAUSED
                        wifiAvailability.value = "Wi-Fi paused"
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                connectionStatus.value = "Nearby connection failed. Tap refresh in People & sharing to search again."
            }
        }
    }

    @Synchronized
    fun release(owner: String) {
        owners.remove(owner)
        updateBluetoothOwner()
        if (owners.isNotEmpty()) return
        engine?.let {
            it.cancel()
            stopping = it
        }
        engine = null
        nearby.value = emptyList()
        recentTap.value = null
        connectionStatus.value = "Nearby sharing is paused"
    }

    private fun updateBluetoothOwner() {
        bluetoothOwner.value = "foreground" in owners ||
            (Build.VERSION.SDK_INT >= 31 && NearbySharingService.OWNER in owners)
    }

    fun recheckBluetooth() { bluetoothChanged.update { it + 1 } }

    private suspend fun activeSession(session: SharingSession): Unit = coroutineScope {
        val routes = NearbyRoutes()
        launch { monitorWifi(session, routes) }
        launch {
            bluetoothOwner.collectLatest { allowed ->
                if (allowed) monitorBluetooth(session, routes) else {
                    bluetoothAvailability.value = BluetoothAvailability.PAUSED
                    wake.trySend(Unit)
                }
            }
        }
        domains.values.forEach { domain -> launch { domain.changes.collect { wake.trySend(Unit) } } }
        launch { people.people.collect { wake.trySend(Unit) } }
        wake.trySend(Unit)
        while (isActive) {
            wake.receive()
            val visible = routes.people()
            nearby.value = visible
            connectionStatus.value = when {
                failures.sessionFailed || failures.failedServiceCount > 0 || failures.bluetoothProbeFailed ->
                    nearbyConnectionStatus(visible.size, 1)
                visible.isNotEmpty() -> nearbyConnectionStatus(visible.size, 0)
                wifiAvailability.value == WIFI_READY || bluetoothAvailability.value == BluetoothAvailability.READY ->
                    "Looking for nearby people"
                else -> "No connection available · queued shares are safe"
            }
            deliveryLock.withLock {
                if (retryGeneration.value == session.retry) {
                    try { flush(routes, session) }
                    catch (_: BackupStateException) { /* The stability observer replaces this session. */ }
                }
            }
        }
    }

    private suspend fun monitorWifi(session: SharingSession, routes: NearbyRoutes) {
        if (failures.sessionFailed) {
            wifiAvailability.value = "Wi-Fi search failed"
            return
        }
        try {
            wifiLinks().collectLatest { link ->
                try {
                    if (link == null) wifiAvailability.value = "Wi-Fi not connected"
                    else wifiSession(link, session, routes)
                } finally {
                    routes.clear(NearbyTransport.WIFI)
                    wake.trySend(Unit)
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            failures.markSessionFailed()
            wifiAvailability.value = "Wi-Fi search failed"
            wake.trySend(Unit)
        }
    }

    private suspend fun monitorBluetooth(session: SharingSession, routes: NearbyRoutes) {
        if (failures.bluetoothSessionFailed) {
            bluetoothAvailability.value = BluetoothAvailability.FAILED
            wake.trySend(Unit)
            return
        }
        fun recordFailure(write: () -> Unit) = synchronized(failures) {
            // A late callback from a replaced session must not undo explicit Retry.
            if (retryGeneration.value == session.retry) write()
        }
        combine(bluetooth.changes(), bluetoothChanged) { _, _ -> bluetooth.availability() }
            .catch { error ->
                if (error is CancellationException) throw error
                recordFailure(failures::markBluetoothSessionFailed)
                bluetoothAvailability.value = BluetoothAvailability.FAILED
                wake.trySend(Unit)
            }
            .distinctUntilChanged().collectLatest { availability ->
                bluetoothAvailability.value = availability
                wake.trySend(Unit)
                if (availability != BluetoothAvailability.STARTING) return@collectLatest
                if (failures.bluetoothSessionFailed) {
                    bluetoothAvailability.value = BluetoothAvailability.FAILED
                    return@collectLatest
                }
                try {
                    bluetooth.run(
                        onReady = {
                            bluetoothAvailability.value = BluetoothAvailability.READY
                            wake.trySend(Unit)
                        },
                        receive = { socket ->
                            handleIncomingFrames({ socket.inputStream }, { socket.outputStream }, session.profile, incomingTrace(),
                                NearbyTransport.BLUETOOTH, session.generation)
                        },
                        discovered = { exchange ->
                            val current = profiles.snapshot()
                            if (!current.nearbyEnabled) null else {
                                val sender = current.toNearbyProfile(session.profile.publicKey)
                                val challenge = UUID.randomUUID().toString()
                                val reply = exchange(NearbyRequest(type = "hello", sender = sender, transferId = challenge))
                                require(admitAuthenticatedHello(reply, sender, challenge, session.generation))
                                NearbyRoute(reply.profile, NearbyTransport.BLUETOOTH, exchange = exchange).also {
                                    routes.put(it)
                                    wake.trySend(Unit)
                                }
                            }
                        },
                        onGone = { route -> routes.remove(route); wake.trySend(Unit) },
                        canProbe = failures::canProbeBluetooth,
                        onProbeFailure = { address, port ->
                            recordFailure { failures.markBluetoothProbeFailed(address, port) }
                            check(!failures.bluetoothSessionFailed) { "Bluetooth search paused. Tap refresh." }
                            wake.trySend(Unit)
                        },
                    )
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    val current = bluetooth.availability()
                    if (current == BluetoothAvailability.STARTING) recordFailure(failures::markBluetoothSessionFailed)
                    bluetoothAvailability.value = if (failures.bluetoothSessionFailed) BluetoothAvailability.FAILED else current
                } finally {
                    routes.clear(NearbyTransport.BLUETOOTH)
                    wake.trySend(Unit)
                }
            }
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
                deliveryLock.withLock {
                    stateGate.withStableState(expectedGeneration = generation) {
                        if (retryDeliveries) retryFailedDomains(domainType)
                        synchronized(failures) {
                            failures.clearForExplicitRetry()
                            retryGeneration.update { it + 1 }
                        }
                        synchronized(this@NearbySharingNetwork) { owners.firstOrNull()?.let(::acquire) }
                    }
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

    private suspend fun wifiSession(link: WifiLink, session: SharingSession, routes: NearbyRoutes): Unit = coroutineScope {
        val local = session.profile
        val wifiInterfaceIndex = link.interfaceName?.let { NetworkInterface.getByName(it)?.index }
        val server = ServerSocket(0)
        val sockets = ConcurrentHashMap.newKeySet<Socket>()
        val closed = AtomicBoolean(false)
        val failed = AtomicBoolean(false)
        val wifiWake = Channel<Unit>(Channel.CONFLATED)
        val services = ConcurrentHashMap<String, NsdServiceInfo>()
        val presence = ConcurrentHashMap<String, WifiPresence>()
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
        fun offline(serviceName: String) {
            presence.remove(serviceName)?.route?.let(routes::remove)
            wake.trySend(Unit)
        }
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
                    check(!closed.get()) { "Wi-Fi sharing stopped." }
                    onStage("probe_connect")
                    socket.connect(InetSocketAddress(address, port), 4_000)
                    socket.soTimeout = 6_000
                    onStage("probe_encode")
                    val frame = nearbyJson.encodeToString(NearbyRequest.serializer(), request)
                    onStage("probe_write")
                    writeNearbyFrame(socket.getOutputStream(), frame)
                    onStage("probe_read")
                    var readStage = "probe_read_header"
                    val replyFrame = try {
                        readNearbyFrame(socket.getInputStream()) {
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
        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { if (closed.get()) runCatching { nsd.unregisterService(this) } }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) { if (!closed.get()) { failed.set(true); wifiWake.trySend(Unit) } }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { if (!closed.get()) { failed.set(true); wifiWake.trySend(Unit) } }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceFound(info: NsdServiceInfo) {
                if (closed.get() || services.size >= 32 || info.serviceName.startsWith("Petu-${local.deviceId}")) return
                services[info.serviceName] = info
                queue(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                synchronized(presence) {
                    services.remove(info.serviceName)
                    offline(info.serviceName)
                }
            }
        }
        try {
            multicast.acquire()
            nsd.registerService(NsdServiceInfo().apply {
                // NSD caches SRV/TXT by instance name. A new listener must never inherit
                // an old port or address after the other phone leaves and returns.
                serviceName = wifiInstanceName(local.deviceId)
                serviceType = context.petuInstallation.nearbyServiceType
                port = server.localPort
                advertisedNearbyEndpoint(link.addresses)?.let { setAttribute(WIFI_ENDPOINT_TXT, it) }
            }, NsdManager.PROTOCOL_DNS_SD, registration)
            nsd.discoverServices(context.petuInstallation.nearbyServiceType, NsdManager.PROTOCOL_DNS_SD, discovery)
            wifiAvailability.value = WIFI_READY
            wake.trySend(Unit)
            launch {
                while (isActive) {
                    if (verboseDiagnostics) PetuDiagnostics.event("nearby", "incoming_accept_wait")
                    val socket = try { server.accept() } catch (error: Exception) {
                        if (!closed.get() && isActive) {
                            PetuDiagnostics.failure("nearby", "incoming_accept_wait", error)
                            failed.set(true)
                            wifiWake.trySend(Unit)
                        }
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
                    launch { handleIncoming(socket, local, trace, session.generation) }.invokeOnCompletion {
                        if (sockets.remove(socket) && !socket.isClosed) runCatching { socket.close() }
                        inbound.release()
                    }
                }
            }
            // Android 10/11 NSD resolution is serialized. Failed probes wait for explicit Retry.
            launch {
                for (info in resolutions) {
                    var stage = "probe_resolve_start"
                    try {
                        if (services[info.serviceName] !== info) continue
                        val resolved = resolve(info)
                        if (services[info.serviceName] !== info || closed.get()) continue
                        if (resolved == null) {
                            failures.markServiceFailed(info.serviceName)
                            wake.trySend(Unit)
                            continue
                        }
                        stage = "probe_endpoint"
                        @Suppress("DEPRECATION") val address = selectNearbyEndpoint(
                            resolved.attributes, resolved.host, resolved.port, link.addresses,
                            wifiInterfaceIndex, localAddresses(),
                        )
                        stage = "probe_state"
                        val profile = stateGate.withStableState(expectedGeneration = session.generation) {
                            val current = profiles.snapshot()
                            if (!current.nearbyEnabled) return@withStableState null
                            val sender = current.toNearbyProfile(local.publicKey)
                            val challenge = UUID.randomUUID().toString()
                            val reply = exchange(address, resolved.port, NearbyRequest(type = "hello", sender = sender, transferId = challenge)) {
                                stage = it
                            }
                            stage = "probe_response"
                            if (!reply.ok || reply.profile.deviceId == sender.deviceId || closed.get() ||
                                services[info.serviceName] !== info) return@withStableState null
                            stage = "probe_remember"
                            people.remember(reply.profile)
                            applyHelloApproval(reply, challenge, sender)
                            reply.profile
                        } ?: continue
                        stage = "probe_presence"
                        val route = NearbyRoute(profile, NearbyTransport.WIFI) { request ->
                            exchange(address, resolved.port, request)
                        }
                        // Service-loss callbacks can race a completed probe.
                        synchronized(presence) {
                            if (!closed.get() && services[info.serviceName] === info) {
                                val previous = presence.put(info.serviceName, WifiPresence(route, android.os.SystemClock.elapsedRealtime()))
                                routes.put(route)
                                previous?.route?.let(routes::remove)
                            }
                        }
                        wake.trySend(Unit)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: BackupStateException) { /* The stability observer replaces this session. */ }
                    catch (error: Exception) {
                        currentCoroutineContext().ensureActive()
                        if (services[info.serviceName] !== info || closed.get()) continue
                        PetuDiagnostics.failure("nearby", stage, error)
                        failures.markServiceFailed(info.serviceName)
                        offline(info.serviceName)
                        wake.trySend(Unit)
                    }
                    finally {
                        queued.remove(info.serviceName)
                        services[info.serviceName]?.takeIf { it !== info }?.let(::queue)
                    }
                }
            }
            while (isActive) {
                check(!failed.get()) { "NSD discovery failed" }
                withTimeoutOrNull(15_000) { wifiWake.receive() }
                if (!failed.get()) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    synchronized(presence) {
                        presence.entries.filter { now - it.value.lastSeen >= 60_000L }
                            .forEach { offline(it.key) }
                    }
                    services.values.toList().forEach(::queue)
                }
            }
        } finally {
            closed.set(true)
            resolutions.close()
            runCatching { nsd.stopServiceDiscovery(discovery) }
            runCatching { nsd.unregisterService(registration) }
            runCatching { server.close() }
            sockets.forEach { runCatching { it.close() } }
            if (multicast.isHeld) multicast.release()
        }
    }

    internal suspend fun admitAuthenticatedHello(
        reply: NearbyReply,
        sender: NearbyProfile,
        challenge: String,
        generation: Long,
        transport: NearbyTransport = NearbyTransport.BLUETOOTH,
    ): Boolean = stateGate.withStableState(expectedGeneration = generation) {
        if (!profiles.snapshot().nearbyEnabled || !reply.ok || reply.protocolVersion != 3 ||
            reply.transferId != challenge || reply.profile.deviceId == sender.deviceId) return@withStableState false
        val proof = reply.proof ?: return@withStableState false
        reply.profile.validate()
        if (!crypto.verifyProof(reply.profile.publicKey,
                authenticatedHelloValue(transport, sender.deviceId, reply.profile, challenge, !reply.waitingForApproval), proof)
        ) return@withStableState false
        if (!people.rememberAuthenticated(reply.profile)) return@withStableState false
        if (transport == NearbyTransport.NFC) noteNfcSighting(reply.profile)
        if (!reply.waitingForApproval && people.savedPerson(reply.profile.deviceId)?.publicKey == reply.profile.publicKey) {
            domains.values.forEach { it.peerApproved(reply.profile.deviceId) }
        }
        true
    }

    internal fun captureNfcGeneration(): Long = stateGate.captureCommandGeneration()

    private fun noteNfcSighting(profile: NearbyProfile) {
        val sighting = NfcSighting(NearbyPeer(
            profile.deviceId, profile.name, profile.photoBase64, profile.publicKey, setOf(NearbyTransport.NFC),
        ))
        recentTap.value = sighting
        scope.launch {
            delay(NFC_SIGHTING_MS)
            recentTap.compareAndSet(sighting, null)
        }
    }

    internal fun forgetNfcSighting(deviceId: String) {
        recentTap.update { it?.takeUnless { sighting -> sighting.peer.id == deviceId } }
    }

    internal suspend fun sendByNfc(
        generation: Long,
        exchange: suspend (NearbyRequest) -> NearbyReply,
    ): NfcSendResult = deliveryLock.withLock {
        val local = nfcProfile(generation)
        val nonce = UUID.randomUUID().toString()
        val reply = exchange(NearbyRequest(type = "hello", sender = local, transferId = nonce))
        require(admitAuthenticatedHello(reply, local, nonce, generation, NearbyTransport.NFC))
        val challenge = requireNotNull(reply.nfcChallenge)
        require(UUID.fromString(challenge).toString() == challenge)
        val proof = crypto.proof(reply.profile.publicKey, nfcProofValue(reply.profile.deviceId, local, challenge))
        val confirmed = exchange(NearbyRequest(type = "nfc_confirm", sender = local.copy(photoBase64 = null),
            transferId = challenge, payloadBase64 = proof))
        require(confirmed.ok && confirmed.protocolVersion == 3 && confirmed.transferId == challenge &&
            confirmed.profile.deviceId == reply.profile.deviceId && confirmed.profile.publicKey == reply.profile.publicKey)
        val saved = people.savedPerson(reply.profile.deviceId)?.publicKey == reply.profile.publicKey
        if (!saved || reply.waitingForApproval) return@withLock NfcSendResult(0, ready = false)
        val routes = NearbyRoutes()
        routes.put(NearbyRoute(reply.profile, NearbyTransport.NFC) { request ->
            exchange(request.copy(sender = request.sender.copy(photoBase64 = null)))
        })
        var delivered = 0
        flushPeer(routes, reply.profile.deviceId, local, generation) { delivered++ }
        NfcSendResult(delivered, ready = true)
    }

    internal suspend fun openNfcContact(
        generation: Long,
        onReceived: suspend (String, Boolean) -> Unit,
    ): suspend (NearbyRequest) -> NearbyReply {
        val local = nfcProfile(generation)
        val challenge = UUID.randomUUID().toString()
        var offered: NearbyProfile? = null
        var peer: NearbyProfile? = null
        return { request ->
            stateGate.withStableState(expectedGeneration = generation) {
                require(profiles.snapshot().nearbyEnabled)
                when {
                    offered == null -> {
                        require(request.type == "hello")
                        val reply = receiveRequest(request, local, transport = NearbyTransport.NFC, generation = generation)
                        require(reply.proof != null)
                        offered = request.sender
                        reply.copy(nfcChallenge = challenge)
                    }
                    peer == null -> {
                        val profile = checkNotNull(offered)
                        require(request.type == "nfc_confirm" && request.protocolVersion == 3 &&
                            request.transferId == challenge && request.sender == profile.copy(photoBase64 = null))
                        require(crypto.verifyProof(profile.publicKey, nfcProofValue(local.deviceId, profile, challenge),
                            requireNotNull(request.payloadBase64)))
                        require(people.rememberAuthenticated(profile))
                        noteNfcSighting(profile)
                        peer = profile
                        onReceived(profile.name, false)
                        NearbyReply(ok = true, profile = local.copy(photoBase64 = null), transferId = challenge)
                    }
                    else -> {
                        val profile = checkNotNull(peer)
                        require(request.type != "hello" && request.type != "nfc_confirm" &&
                            request.sender == profile.copy(photoBase64 = null))
                        val reply = receiveRequest(request, local, transport = NearbyTransport.NFC, generation = generation)
                        if (reply.ok) onReceived(profile.name, true)
                        reply.copy(profile = reply.profile.copy(photoBase64 = null))
                    }
                }
            }
        }
    }

    private suspend fun nfcProfile(generation: Long): NearbyProfile = stateGate.withStableState(expectedGeneration = generation) {
        profiles.ensureDeviceId()
        val profile = profiles.snapshot()
        check(profile.nearbyEnabled)
        profile.toNearbyProfile(crypto.publicKeyBase64()).also { it.validate() }
    }

    private suspend fun flush(routes: NearbyRoutes, session: SharingSession) {
        for (peerId in routes.ids()) flushPeer(routes, peerId, session.profile, session.generation)
    }

    private suspend fun flushPeer(
        routes: NearbyRoutes,
        peerId: String,
        local: NearbyProfile,
        generation: Long,
        onDelivered: () -> Unit = {},
    ) {
        for (domain in domains.values) {
            var sent = 0
            while (sent++ < 20 && deliverNext(routes, peerId, domain, local, generation, onDelivered)) {
                // Bound each domain's batch to leave time for other peers.
            }
        }
    }

    internal suspend fun deliverNext(
        routes: NearbyRoutes,
        peerId: String,
        domain: NearbyDomainAdapter,
        local: NearbyProfile,
        generation: Long,
        onDelivered: () -> Unit = {},
    ): Boolean = stateGate.withStableState(expectedGeneration = generation) {
        val profile = profiles.snapshot()
        if (!profile.nearbyEnabled) return@withStableState false
        val sender = profile.toNearbyProfile(local.publicKey)
        val pinned = people.savedPerson(peerId)?.publicKey
        val route = routes.select(peerId, pinned) ?: return@withStableState false
        val item = domain.dueFor(peerId).firstOrNull() ?: return@withStableState false
        try {
            require(item.recipientDeviceId == peerId)
            if (item.senderDeviceId != sender.deviceId) {
                domain.blockForeignDelivery(item.transferId)
                return@withStableState true
            }
            if (pinned == null) {
                domain.markFailed(item.transferId, waitingForApproval = true)
                return@withStableState true
            }
            val aad = payloadAad(domain.type, sender.deviceId, peerId, item.transferId)
            val sealed = crypto.seal(pinned, item.payloadJson.toByteArray(Charsets.UTF_8), aad)
            val reply = route.exchange(NearbyRequest(
                type = domain.type, sender = sender, transferId = item.transferId,
                nonceBase64 = sealed.nonceBase64, payloadBase64 = sealed.ciphertextBase64,
            ))
            currentCoroutineContext().ensureActive()
            applyReply(domain, item, route.profile, reply, route.transport, sealed.nonceBase64)
            if (reply.ok) onDelivered()
            true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            PetuDiagnostics.failure("nearby", "delivery_${route.transport.name}", error)
            domain.markFailed(item.transferId, waitingForApproval = false)
            routes.remove(route)
            wake.trySend(Unit)
            false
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

    internal suspend fun applyReply(
        domain: NearbyDomainAdapter,
        item: NearbyTransfer,
        peer: NearbyProfile,
        reply: NearbyReply,
        transport: NearbyTransport = NearbyTransport.WIFI,
        nonce: String? = null,
    ) {
        require(reply.protocolVersion == 3 && reply.profile.deviceId == peer.deviceId &&
            reply.profile.publicKey == peer.publicKey && reply.transferId == item.transferId)
        if (reply.ok) {
            require(reply.digest == item.digest && crypto.verifyProof(peer.publicKey,
                ackValue(domain.type, item.transferId, item.digest), requireNotNull(reply.proof)))
            domain.markDelivered(item.transferId)
        } else {
            if (transport != NearbyTransport.WIFI && reply.waitingForApproval) {
                require(crypto.verifyProof(peer.publicKey,
                    bluetoothApprovalWaitValue(domain.type, item.senderDeviceId, peer.deviceId, item.transferId, requireNotNull(nonce)),
                    requireNotNull(reply.proof)))
            }
            domain.markFailed(item.transferId, reply.waitingForApproval)
        }
    }

    private fun incomingTrace() = NearbyIncomingTrace(incomingSequence.incrementAndGet(), verboseDiagnostics)

    internal suspend fun handleIncoming(
        socket: Socket,
        local: NearbyProfile,
        trace: NearbyIncomingTrace = incomingTrace(),
        generation: Long? = null,
    ) {
        try {
            handleIncomingFrames(
                input = {
                    socket.soTimeout = 6_000
                    socket.getInputStream()
                },
                output = socket::getOutputStream,
                local = local,
                trace = trace,
                transport = NearbyTransport.WIFI,
                generation = generation,
            )
        } finally {
            runCatching { socket.close() }
        }
    }

    private suspend fun handleIncomingFrames(
        input: () -> InputStream,
        output: () -> OutputStream,
        local: NearbyProfile,
        trace: NearbyIncomingTrace,
        transport: NearbyTransport,
        generation: Long? = null,
    ) {
        trace.enter(NearbyIncomingStage.HANDLER)
        try {
            val frame = readNearbyFrame(input()) { stage ->
                trace.enter(if (stage == FrameReadStage.HEADER) NearbyIncomingStage.READ_HEADER else NearbyIncomingStage.READ_BODY)
            }
            trace.enter(NearbyIncomingStage.DECODE)
            val request = nearbyJson.decodeFromString(NearbyRequest.serializer(), frame)
            val reply = receiveRequest(request, local, trace::enter, transport, generation)
            trace.enter(NearbyIncomingStage.REPLY_ENCODE)
            val encoded = nearbyJson.encodeToString(NearbyReply.serializer(), reply)
            trace.enter(NearbyIncomingStage.REPLY_WRITE)
            writeNearbyFrame(output(), encoded)
            trace.enter(NearbyIncomingStage.COMPLETE)
        } catch (cancelled: CancellationException) {
            trace.enter(NearbyIncomingStage.CANCELLED)
            throw cancelled
        } catch (error: Exception) {
            // Local shutdown may close a blocking read after cancellation.
            if (currentCoroutineContext().isActive) trace.failure(error)
        }
    }

    internal suspend fun receiveRequest(
        request: NearbyRequest,
        local: NearbyProfile,
        onStage: (NearbyIncomingStage) -> Unit = {},
        transport: NearbyTransport = NearbyTransport.WIFI,
        generation: Long? = null,
    ): NearbyReply {
        currentCoroutineContext().ensureActive()
        onStage(NearbyIncomingStage.STABLE_ADMISSION)
        return stateGate.withStableState(expectedGeneration = generation) {
            onStage(NearbyIncomingStage.PROFILE)
            val current = profiles.snapshot()
            require(current.nearbyEnabled)
            val stableLocal = current.toNearbyProfile(local.publicKey)
            onStage(NearbyIncomingStage.VALIDATE)
            require(request.protocolVersion == 3 && request.sender.deviceId != stableLocal.deviceId)
            request.sender.validate()
            onStage(NearbyIncomingStage.REMEMBER)
            if (transport == NearbyTransport.WIFI) people.remember(request.sender)
            onStage(NearbyIncomingStage.DISPATCH)
            if (request.type == "hello") {
                val challenge = request.transferId?.takeIf { runCatching { UUID.fromString(it).toString() == it }.getOrDefault(false) }
                val approved = people.savedPerson(request.sender.deviceId)?.publicKey == request.sender.publicKey
                val authenticatedHello = transport != NearbyTransport.WIFI
                val statement = when {
                    challenge == null -> null
                    authenticatedHello -> authenticatedHelloValue(transport, request.sender.deviceId, stableLocal, challenge, approved)
                    approved -> approvalValue(request.sender.deviceId, stableLocal.deviceId, challenge)
                    else -> null
                }
                NearbyReply(ok = true, profile = stableLocal, transferId = challenge,
                    proof = statement?.let { crypto.proof(request.sender.publicKey, it) },
                    waitingForApproval = authenticatedHello && !approved)
            } else {
                val domain = domains[request.type]
                if (domain == null) NearbyReply(ok = false, profile = stableLocal) else {
                    val transferId = checkNotNull(request.transferId)
                    val approved = people.savedPerson(request.sender.deviceId)
                    if (approved?.publicKey == null || approved.publicKey != request.sender.publicKey) {
                        NearbyReply(ok = false, profile = stableLocal, transferId = transferId, waitingForApproval = true,
                            proof = if (transport != NearbyTransport.WIFI) {
                                val nonce = requireNotNull(request.nonceBase64)
                                require(nonce.length == 16)
                                crypto.proof(request.sender.publicKey,
                                    bluetoothApprovalWaitValue(domain.type, request.sender.deviceId, stableLocal.deviceId, transferId, nonce))
                            } else null)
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
    private companion object {
        const val NFC_SIGHTING_MS = 120_000L
        const val WIFI_READY = "Wi-Fi available"
    }
}

internal fun wifiInstanceName(deviceId: String): String =
    "Petu-$deviceId-${UUID.randomUUID().toString().take(12)}"

internal enum class FrameReadStage { HEADER, BODY }
internal const val MAX_FRAME_BYTES = 512 * 1024

internal fun readNearbyFrame(stream: InputStream, onStage: (FrameReadStage) -> Unit = {}): String {
    val input = DataInputStream(stream)
    onStage(FrameReadStage.HEADER)
    val size = input.readInt()
    require(size in 1..MAX_FRAME_BYTES)
    onStage(FrameReadStage.BODY)
    return String(ByteArray(size).also(input::readFully), Charsets.UTF_8)
}

internal fun writeNearbyFrame(stream: OutputStream, value: String) {
    val bytes = value.toByteArray(Charsets.UTF_8)
    require(bytes.size in 1..MAX_FRAME_BYTES)
    // Keep the header and body together for short LE messages.
    stream.write(ByteBuffer.allocate(Int.SIZE_BYTES + bytes.size).putInt(bytes.size).put(bytes).array())
    stream.flush()
}

internal fun exchangeFrames(input: InputStream, output: OutputStream, request: NearbyRequest): NearbyReply {
    writeNearbyFrame(output, nearbyJson.encodeToString(NearbyRequest.serializer(), request))
    return nearbyJson.decodeFromString(NearbyReply.serializer(), readNearbyFrame(input)).also {
        require(it.protocolVersion == 3)
        it.profile.validate()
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
    failedProbeCount > 0 && peerCount > 0 -> {
        val connected = if (peerCount == 1) "1 person nearby" else "$peerCount people nearby"
        "$connected · For missing devices, refresh People & sharing."
    }
    failedProbeCount > 0 -> "Couldn't connect to some nearby people. Tap refresh in People & sharing to search again."
    peerCount == 0 -> "Looking for nearby people"
    peerCount == 1 -> "1 person nearby · shares sync automatically"
    else -> "$peerCount people nearby · shares sync automatically"
}

/** Domain-separated approval proof; contains no health data and binds both identities. */
internal fun approvalValue(requester: String, approver: String, challenge: String): String =
    "petu-people-approval|$requester|$approver|$challenge"

internal fun bluetoothHelloValue(requester: String, responder: NearbyProfile, challenge: String, approved: Boolean): String =
    "petu-bluetooth-hello|$requester|$challenge|$approved|${nearbyJson.encodeToString(NearbyProfile.serializer(), responder)}"

private fun authenticatedHelloValue(
    transport: NearbyTransport,
    requester: String,
    responder: NearbyProfile,
    challenge: String,
    approved: Boolean,
): String = if (transport == NearbyTransport.NFC) {
    "petu-nfc-hello|$requester|$challenge|$approved|${nearbyJson.encodeToString(NearbyProfile.serializer(), responder)}"
} else bluetoothHelloValue(requester, responder, challenge, approved)

private fun bluetoothApprovalWaitValue(type: String, sender: String, receiver: String, transferId: String, nonce: String): String =
    "petu-bluetooth-approval-wait|$type|$sender|$receiver|$nonce|$transferId"

internal data class NfcSendResult(val delivered: Int, val ready: Boolean)

private fun nfcProofValue(recipient: String, sender: NearbyProfile, challenge: String): String =
    "petu-nfc-confirm|$recipient|$challenge|${nearbyJson.encodeToString(NearbyProfile.serializer(), sender)}"
