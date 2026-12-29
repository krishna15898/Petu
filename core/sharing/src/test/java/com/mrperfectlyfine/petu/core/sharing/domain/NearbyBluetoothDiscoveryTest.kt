package com.mrperfectlyfine.petu.core.sharing.domain

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.pm.PackageManager
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.Closeable

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = Application::class)
class NearbyBluetoothDiscoveryTest {
    @Test fun idleRoutesWaitForFreshHelloAndLateLossCannotRemoveReplacement() {
        val peer = NearbyProfile(java.util.UUID.randomUUID().toString(), "Friend", publicKey = "pin")
        var now = 0L
        val routes = NearbyRoutes { now }
        val old = NearbyRoute(peer, NearbyTransport.WIFI, now) { error("stale") }
        routes.put(old)
        assertSame(old, routes.select(peer.deviceId, "pin"))
        now += 90_000
        assertNull(routes.select(peer.deviceId, "pin"))
        assertTrue(routes.people().isEmpty())
        val replacement = NearbyRoute(peer, NearbyTransport.WIFI, now) { error("discovery only") }
        routes.put(replacement)
        routes.remove(old)
        assertSame(replacement, routes.select(peer.deviceId, "pin"))
        assertNull(routes.select(peer.deviceId, "wrong pin"))
        val service = wifiInstanceName(peer.deviceId)
        assertTrue(service.startsWith("Petu-${peer.deviceId}"))
        assertTrue(service.length <= 63)
        assertNotEquals(service, wifiInstanceName(peer.deviceId))
    }

    @Test fun bluetoothReplyWaitsForReaderAndPreservesTheFrame() = runBlocking {
        var closed = false
        val socket = Closeable { closed = true }
        val buffer = java.io.ByteArrayOutputStream()
        writeNearbyFrame(buffer, "hello")
        awaitBluetoothReader(socket) {
            assertFalse(closed)
            assertEquals("hello", readNearbyFrame(buffer.toByteArray().inputStream()))
            throw java.io.IOException("peer closed")
        }
        assertFalse(closed)
    }

    @Test fun missingHardwarePermissionAndRadioPowerAreIndependentOfWifiSelection() {
        val context = RuntimeEnvironment.getApplication()
        val bluetooth = NearbyBluetooth(context)
        val peer = NearbyProfile("peer", "Friend", publicKey = "pin")
        val route = NearbyRoute(peer, NearbyTransport.WIFI) { error("Discovery only") }
        val routes = NearbyRoutes()
        assertNull(routes.select(peer.deviceId, peer.publicKey))
        routes.put(route)

        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, false)
        assertEquals(BluetoothAvailability.UNSUPPORTED, bluetooth.availability())
        assertSame(route, routes.select(peer.deviceId, peer.publicKey))

        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        val app = shadowOf(context)
        app.denyPermissions(Manifest.permission.BLUETOOTH_SCAN)
        assertEquals(BluetoothAvailability.PERMISSION_REQUIRED, bluetooth.availability())
        assertSame(route, routes.select(peer.deviceId, peer.publicKey))

        app.grantPermissions(*nearbyBluetoothPermissions)
        @Suppress("DEPRECATION")
        shadowOf(BluetoothAdapter.getDefaultAdapter()).setState(BluetoothAdapter.STATE_OFF)
        assertEquals(BluetoothAvailability.OFF, bluetooth.availability())
        assertSame(route, routes.select(peer.deviceId, peer.publicKey))
        assertNull(routes.select(peer.deviceId, "other key"))
    }

    @Test fun advertisementEncodesOnlyTheVersionAndDynamicPortAndRejectsMalformedInput() {
        assertArrayEquals(byteArrayOf(1, 0x80.toByte()), encodeBluetoothEndpoint(0x80))
        assertEquals(0xff, decodeBluetoothEndpoint(encodeBluetoothEndpoint(0xff)))
        assertNull(decodeBluetoothEndpoint(null))
        assertNull(decodeBluetoothEndpoint(byteArrayOf(1, 0x7f)))
        assertNull(decodeBluetoothEndpoint(byteArrayOf(0, 0x80.toByte())))
        assertNull(decodeBluetoothEndpoint(byteArrayOf(1, 0x80.toByte(), 0)))
    }

    @Test fun closingAnOwnerCancelsTheExchangeAndClosesItsSocket() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val closed = CompletableDeferred<Unit>()
        val socket = Closeable { closed.complete(Unit) }
        val worker = launch {
            closeOnCancellation(socket) { entered.complete(Unit); awaitCancellation() }
        }
        entered.await()
        worker.cancelAndJoin()
        assertTrue(closed.isCompleted)
    }
}
