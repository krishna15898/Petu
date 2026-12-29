package com.mrperfectlyfine.petu.core.sharing.domain

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.common.PetuInstallation
import com.mrperfectlyfine.petu.core.common.petuInstallation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

enum class BluetoothAvailability {
    PAUSED, UNSUPPORTED, PERMISSION_REQUIRED, OFF, LOCATION_OFF, STARTING, READY, FAILED,
}

internal val nearbyBluetoothPermissions: Array<String>
    get() = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

/** BLE advertisements carry only an edition-specific service and a transient LE CoC port. */
@SuppressLint("MissingPermission") // The session starts only with all version-appropriate permissions.
internal class NearbyBluetooth(private val context: Context) {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val service = ParcelUuid.fromString(
        if (context.petuInstallation == PetuInstallation.PREVIEW) "5a4ea717-7cee-476a-9693-39319b340ca0"
        else "3caf19a2-f796-4d5b-9928-ad6a1d51bddf",
    )

    fun availability(): BluetoothAvailability {
        val radio = adapter
        if (radio == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            return BluetoothAvailability.UNSUPPORTED
        }
        if (nearbyBluetoothPermissions.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) {
            return BluetoothAvailability.PERMISSION_REQUIRED
        }
        return try {
            when {
                !radio.isEnabled -> BluetoothAvailability.OFF
                radio.bluetoothLeAdvertiser == null || radio.bluetoothLeScanner == null -> BluetoothAvailability.UNSUPPORTED
                Build.VERSION.SDK_INT < 31 && !context.getSystemService(LocationManager::class.java).isLocationEnabled ->
                    BluetoothAvailability.LOCATION_OFF
                else -> BluetoothAvailability.STARTING
            }
        } catch (_: SecurityException) {
            BluetoothAvailability.PERMISSION_REQUIRED
        }
    }

    fun changes(): Flow<BluetoothAvailability> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { trySend(availability()) }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
            if (Build.VERSION.SDK_INT < 31) addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        trySend(availability())
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged()

    suspend fun run(
        onReady: () -> Unit,
        receive: suspend (BluetoothSocket) -> Unit,
        discovered: suspend (exchange: suspend (NearbyRequest) -> NearbyReply) -> NearbyRoute?,
        onGone: (NearbyRoute) -> Unit,
        canProbe: (String, Int) -> Boolean,
        onProbeFailure: (String, Int) -> Unit,
    ): Unit = coroutineScope {
        val radio = checkNotNull(adapter)
        val advertiser = checkNotNull(radio.bluetoothLeAdvertiser)
        val scanner = checkNotNull(radio.bluetoothLeScanner)
        val server = radio.listenUsingInsecureL2capChannel()
        val advertisements = Channel<Endpoint>(32)
        val advertised = Channel<Boolean>(1)
        val outbound = Semaphore(4)
        val inbound = Semaphore(4)
        val activeSockets = mutableSetOf<BluetoothSocket>()
        var closed = false
        val advertise = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) { advertised.trySend(true) }
            override fun onStartFailure(errorCode: Int) { advertised.trySend(false) }
        }
        val scan = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val port = decodeBluetoothEndpoint(result.scanRecord?.getServiceData(service)) ?: return
                advertisements.trySend(Endpoint(result.device, port))
            }

            override fun onScanFailed(errorCode: Int) {
                advertisements.close(IOException("Bluetooth search failed."))
            }
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setConnectable(true)
            .build()
        try {
            advertiser.startAdvertising(settings, AdvertiseData.Builder()
                .addServiceData(service, encodeBluetoothEndpoint(server.psm))
                .build(), advertise)
            check(withTimeoutOrNull(5_000) { advertised.receive() } == true) { "Couldn't start Bluetooth sharing." }
            scanner.startScan(
                listOf(ScanFilter.Builder().setServiceData(service, byteArrayOf(ADVERTISEMENT_VERSION)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build(),
                scan,
            )
            onReady()
            launch {
                closeOnCancellation(server) {
                    while (isActive) {
                        val socket = server.accept()
                        if (!inbound.tryAcquire()) {
                            socket.closeQuietly()
                            continue
                        }
                        launch {
                            withTimeoutOrNull(EXCHANGE_TIMEOUT_MS) {
                                closeOnCancellation(socket) {
                                    receive(socket)
                                    // Android queues LE writes. Closing immediately can discard
                                    // the reply. The one-request client closes after reading it.
                                    awaitBluetoothReader(socket) { socket.inputStream.read() }
                                }
                            }
                        }.invokeOnCompletion {
                            socket.closeQuietly()
                            inbound.release()
                        }
                    }
                }
            }

            val candidates = linkedMapOf<Endpoint, Observation>()
            // A single bounded probe consumer prevents duplicate hello exchanges from advertising bursts.
            while (isActive) {
                val endpoint = withTimeoutOrNull(10_000) {
                    advertisements.receive()
                }
                val now = SystemClock.elapsedRealtime()
                val expired = candidates.filterValues { now - it.lastSeen > PRESENCE_MS }
                expired.forEach { (oldEndpoint, observation) ->
                    candidates.remove(oldEndpoint)
                    observation.route?.let(onGone)
                }
                if (endpoint == null || !canProbe(endpoint.device.address, endpoint.port)) continue
                if (endpoint !in candidates && candidates.size >= 64) continue
                val observation = candidates.getOrPut(endpoint) { Observation(now) }
                observation.lastSeen = now
                if (now < observation.nextProbe) continue
                observation.nextProbe = now + PROBE_INTERVAL_MS
                try {
                    val previous = observation.route
                    observation.route = discovered { request ->
                        outbound.withPermit {
                            val reply = withTimeoutOrNull(EXCHANGE_TIMEOUT_MS) {
                                val socket = endpoint.device.createInsecureL2capChannel(endpoint.port)
                                try {
                                    synchronized(activeSockets) {
                                        check(!closed) { "Bluetooth sharing stopped." }
                                        activeSockets.add(socket)
                                    }
                                    closeOnCancellation(socket) {
                                        socket.connect()
                                        exchangeFrames(socket.inputStream, socket.outputStream, request)
                                    }
                                } finally {
                                    synchronized(activeSockets) { activeSockets.remove(socket) }
                                    socket.closeQuietly()
                                }
                            }
                            reply ?: throw IOException("Bluetooth exchange timed out.")
                        }
                    }
                    previous?.let(onGone)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: BackupStateException) {
                    // Restore invalidates this probe without making the peer a failed endpoint.
                    observation.route?.let(onGone)
                    candidates.remove(endpoint)
                } catch (error: Exception) {
                    currentCoroutineContext().ensureActive()
                    PetuDiagnostics.failure("nearby", "bluetooth_probe", error)
                    observation.route?.let(onGone)
                    candidates.remove(endpoint)
                    onProbeFailure(endpoint.device.address, endpoint.port)
                }
            }
        } finally {
            val sockets = synchronized(activeSockets) {
                closed = true
                activeSockets.toList()
            }
            sockets.forEach { it.closeQuietly() }
            advertisements.cancel()
            advertised.cancel()
            server.closeQuietly()
            runCatching { scanner.stopScan(scan) }
            runCatching { advertiser.stopAdvertising(advertise) }
        }
    }

    private data class Endpoint(val device: BluetoothDevice, val port: Int)
    private class Observation(var lastSeen: Long) {
        var nextProbe: Long = 0
        var route: NearbyRoute? = null
    }
}

private const val ADVERTISEMENT_VERSION: Byte = 1
private const val EXCHANGE_TIMEOUT_MS = 15_000L
private const val PRESENCE_MS = 60_000L
private const val PROBE_INTERVAL_MS = 20_000L

internal fun encodeBluetoothEndpoint(port: Int): ByteArray {
    require(port in 0x80..0xff)
    return byteArrayOf(ADVERTISEMENT_VERSION, port.toByte())
}

internal fun decodeBluetoothEndpoint(metadata: ByteArray?): Int? {
    if (metadata?.size != 2 || metadata[0] != ADVERTISEMENT_VERSION) return null
    return (metadata[1].toInt() and 0xff).takeIf { it >= 0x80 }
}

// No new wire bytes. Older clients also close after consuming one response.
internal suspend fun awaitBluetoothReader(resource: Closeable, read: () -> Int) {
    withTimeoutOrNull(3_000L) {
        closeOnCancellation(resource) {
            try { read() } catch (_: IOException) {
                // Android reports normal peer shutdown as an IOException.
                currentCoroutineContext().ensureActive()
            }
        }
    }
}

// Android Bluetooth sockets provide no read timeout; close aborts blocking connect/read/accept.
// The watcher must be a child on another IO thread so it can close a blocked socket.
internal suspend fun <T> closeOnCancellation(resource: Closeable, block: suspend () -> T): T = coroutineScope {
    val finished = AtomicBoolean(false)
    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() } finally {
            if (!finished.get()) resource.closeQuietly()
        }
    }
    try { block() } finally {
        // A listener is reused for successive accepts, so leave it open after success.
        if (currentCoroutineContext().isActive) finished.set(true)
        watcher.cancel()
    }
}

private fun Closeable.closeQuietly() { runCatching { close() } }
