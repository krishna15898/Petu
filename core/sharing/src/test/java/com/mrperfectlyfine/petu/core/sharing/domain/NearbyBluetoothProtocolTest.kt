package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupStaleCommandException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.security.DeviceIdentityCrypto
import com.mrperfectlyfine.petu.core.security.KeyVault
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class NearbyBluetoothProtocolTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val databases = mutableListOf<PeopleTestDatabase>()

    private data class Device(
        val profile: NearbyProfile,
        val store: ProfileStore,
        val profileChanges: MutableStateFlow<LocalProfile>,
        val people: PeopleRepository,
        val gate: BackupStateGate,
        val network: NearbySharingNetwork,
    ) {
        val generation get() = gate.captureCommandGeneration()
    }

    private suspend fun device(
        name: String,
        vararg domains: Journal,
        id: String = UUID.randomUUID().toString(),
    ): Device {
        val local = LocalProfile(name = name, deviceId = id, nearbyEnabled = true)
        val store = mock<ProfileStore>()
        val profileChanges = MutableStateFlow(local)
        whenever(store.profile).thenReturn(profileChanges)
        whenever(store.ensureDeviceId()).thenReturn(id)
        whenever(store.snapshot()).thenReturn(local)
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace(any())).thenReturn(context.getSharedPreferences(name, Context.MODE_PRIVATE))
        val crypto = DeviceIdentityCrypto(vault)
        val db = Room.inMemoryDatabaseBuilder(context, PeopleTestDatabase::class.java).build()
        databases.add(db)
        val gate = BackupStateGate(context)
        val people = PeopleRepository(db.peopleDao(), store, mock(), gate)
        val net = NearbySharingNetwork(context, store, people, domains.toSet(), crypto, mock(), NearbyFailureStore(context), gate)
        return Device(NearbyProfile(id, name, publicKey = crypto.publicKeyBase64()), store, profileChanges, people, gate, net)
    }

    private suspend fun approve(owner: Device, peer: Device) {
        owner.people.remember(peer.profile)
        owner.people.savePerson(peer.profile.deviceId, "Friend")
    }

    private suspend fun hello(sender: Device, receiver: Device, challenge: String): NearbyReply =
        receiver.network.receiveRequest(NearbyRequest(type = "hello", sender = sender.profile, transferId = challenge),
            receiver.profile, transport = NearbyTransport.BLUETOOTH, generation = receiver.generation)

    private suspend fun deliver(receiver: Device, request: NearbyRequest, transport: NearbyTransport): NearbyReply {
        val encoded = ByteArrayOutputStream()
        writeNearbyFrame(encoded, nearbyJson.encodeToString(NearbyRequest.serializer(), request))
        val decoded = nearbyJson.decodeFromString(NearbyRequest.serializer(),
            readNearbyFrame(ByteArrayInputStream(encoded.toByteArray())))
        val reply = receiver.network.receiveRequest(decoded, receiver.profile, transport = transport, generation = receiver.generation)
        val response = ByteArrayOutputStream()
        writeNearbyFrame(response, nearbyJson.encodeToString(NearbyReply.serializer(), reply))
        return exchangeFrames(ByteArrayInputStream(response.toByteArray()), ByteArrayOutputStream(), request)
    }

    @After fun close() { databases.forEach { it.close() } }

    @Test fun bluetoothProofAdmitsOneIdentityAlongsideLegacyWifiAndBindsApprovalAndProfile() = runBlocking {
        val spends = Journal("split")
        val period = Journal("period")
        val alice = device("Alice", spends, period)
        val bob = device("Bob")
        val challenge = UUID.randomUUID().toString()
        val reply = hello(alice, bob, challenge)
        assertNull(bob.people.person(alice.profile.deviceId)) // A request alone does not authenticate the caller.
        assertTrue(reply.waitingForApproval)
        assertFalse(alice.network.admitAuthenticatedHello(reply.copy(proof = null), alice.profile, challenge, alice.generation))
        assertFalse(alice.network.admitAuthenticatedHello(reply, alice.profile, UUID.randomUUID().toString(), alice.generation))
        assertFalse(alice.network.admitAuthenticatedHello(reply.copy(waitingForApproval = false), alice.profile, challenge, alice.generation))
        assertFalse(alice.network.admitAuthenticatedHello(reply.copy(profile = reply.profile.copy(name = "Spoofed")), alice.profile,
            challenge, alice.generation))
        assertNull(alice.people.person(bob.profile.deviceId))
        assertTrue(alice.network.admitAuthenticatedHello(reply, alice.profile, challenge, alice.generation))
        assertNull(alice.people.savedPerson(bob.profile.deviceId))

        approve(alice, bob)
        approve(bob, alice)
        assertTrue(alice.network.admitAuthenticatedHello(hello(alice, bob, challenge), alice.profile, challenge, alice.generation))
        assertEquals(1, spends.approvals)
        assertEquals(1, period.approvals)

        val routes = NearbyRoutes()
        val wifi = NearbyRoute(bob.profile, NearbyTransport.WIFI) { error("Discovery only") }
        val radio = NearbyRoute(bob.profile, NearbyTransport.BLUETOOTH) { error("Discovery only") }
        routes.put(wifi)
        routes.put(radio)
        val person = routes.people().single()
        assertEquals(bob.profile.deviceId, person.id)
        assertEquals(setOf(NearbyTransport.WIFI, NearbyTransport.BLUETOOTH), person.transports)
        assertSame(wifi, routes.select(person.id, bob.profile.publicKey))
        assertEquals("Friend", alice.people.savedPerson(person.id)?.nickname)
    }

    @Test fun nfcTapFindsPeopleWithoutSavingAndDeliversBothDomainsAfterApproval() = runBlocking {
        val sendSplit = Journal("split")
        val sendPeriod = Journal("period")
        val receivedSplit = Journal("split")
        val receivedPeriod = Journal("period")
        val alice = device("Alice", sendSplit, sendPeriod)
        val bob = device("Bob", receivedSplit, receivedPeriod)
        fun transfer(id: String, payload: String) =
            NearbyTransfer(id, alice.profile.deviceId, bob.profile.deviceId, payload, "receipt:$payload")
        sendSplit.pending = transfer("split-1", "lunch")
        sendPeriod.pending = transfer("period-1", "history")

        val first = bob.network.openNfcContact(bob.generation) { _, _ -> }
        assertEquals(NfcSendResult(0, ready = false), alice.network.sendByNfc(alice.generation, first))
        assertNotNull(alice.people.person(bob.profile.deviceId))
        assertNotNull(bob.people.person(alice.profile.deviceId))
        assertEquals(bob.profile.deviceId, alice.network.recentNfcPeer.value?.peer?.id)
        assertEquals(alice.profile.deviceId, bob.network.recentNfcPeer.value?.peer?.id)
        assertNull(alice.people.savedPerson(bob.profile.deviceId))
        assertNull(bob.people.savedPerson(alice.profile.deviceId))
        assertTrue(receivedSplit.receipts.isEmpty())
        assertTrue(receivedPeriod.receipts.isEmpty())

        alice.people.savePerson(bob.profile.deviceId, "Bob")
        bob.people.savePerson(alice.profile.deviceId, "Alice")
        val approved = bob.network.openNfcContact(bob.generation) { _, _ -> }
        assertEquals(NfcSendResult(2, ready = true), alice.network.sendByNfc(alice.generation, approved))
        assertNull(sendSplit.pending)
        assertNull(sendPeriod.pending)
        assertEquals(mapOf("split-1" to "lunch"), receivedSplit.receipts)
        assertEquals(mapOf("period-1" to "history"), receivedPeriod.receipts)
    }

    @Test fun nfcHelloAndReplayedConfirmationCannotRegisterAReader() = runBlocking {
        val alice = device("Alice")
        val bob = device("Bob")
        val first = bob.network.openNfcContact(bob.generation) { _, _ -> }
        var proof: NearbyRequest? = null
        alice.network.sendByNfc(alice.generation) { request ->
            if (request.type == "hello") assertNull(bob.people.person(alice.profile.deviceId))
            if (request.type == "nfc_confirm") proof = request
            first(request)
        }
        bob.people.forgetPerson(alice.profile.deviceId)
        val second = bob.network.openNfcContact(bob.generation) { _, _ -> }
        second(NearbyRequest(type = "hello", sender = alice.profile, transferId = UUID.randomUUID().toString()))
        assertTrue(runCatching { second(checkNotNull(proof)) }.isFailure)
        assertNull(bob.people.savedPerson(alice.profile.deviceId))
    }

    @Test fun reapprovingAForgottenDeviceReusesThePeerIdForNewSplits() = runBlocking {
        val send = Journal("split")
        val received = Journal("split")
        val alice = device("Alice", send)
        val bob = device("Bob", received)
        approve(alice, bob)
        approve(bob, alice)
        val original = checkNotNull(alice.people.savedPerson(bob.profile.deviceId))
        suspend fun tap() = alice.network.sendByNfc(
            alice.generation, bob.network.openNfcContact(bob.generation) { _, _ -> },
        )
        send.pending = NearbyTransfer("first", alice.profile.deviceId, original.deviceId, "lunch", "receipt:lunch")
        assertEquals(NfcSendResult(1, ready = true), tap())

        alice.people.forgetPerson(original.deviceId)
        assertNull(alice.people.savedPerson(original.deviceId))
        assertEquals(original.publicKey, alice.people.person(original.deviceId)?.publicKey)
        send.pending = NearbyTransfer("second", alice.profile.deviceId, original.deviceId, "travel", "receipt:travel")
        assertEquals(NfcSendResult(0, ready = false), tap())
        assertEquals(mapOf("first" to "lunch"), received.receipts)

        alice.people.savePerson(original.deviceId, "Work")
        val saved = checkNotNull(alice.people.savedPerson(original.deviceId))
        assertEquals(original.deviceId, saved.deviceId)
        assertEquals(original.publicKey, saved.publicKey)
        assertEquals("Work", saved.nickname)
        assertEquals(1, alice.people.backupSnapshot().size)
        assertEquals(NfcSendResult(1, ready = true), tap())
        assertEquals(mapOf("first" to "lunch", "second" to "travel"), received.receipts)
    }

    @Test fun renamingALegacySavedPersonKeepsTheirApprovalAndIdentity() = runBlocking {
        val alice = device("Alice")
        val legacy = SavedPerson(UUID.randomUUID().toString(), "Bob", isSaved = true)
        alice.people.restorePeople(listOf(legacy))

        alice.people.renameSavedPerson(legacy.deviceId, "Family")
        assertEquals(legacy.copy(nickname = "Family"), alice.people.savedPerson(legacy.deviceId))

        alice.people.forgetPerson(legacy.deviceId)
        assertTrue(runCatching { alice.people.renameSavedPerson(legacy.deviceId, "Work") }.isFailure)
        assertNull(alice.people.savedPerson(legacy.deviceId))
    }

    @Test fun aValidProofForADifferentKeyCannotReplaceAPinnedPerson() = runBlocking {
        val alice = device("Alice")
        val bob = device("Bob")
        val other = device("Other", id = bob.profile.deviceId)
        approve(alice, bob)
        val challenge = UUID.randomUUID().toString()
        assertFalse(alice.network.admitAuthenticatedHello(hello(alice, other, challenge), alice.profile, challenge, alice.generation))
        assertEquals(bob.profile.publicKey, alice.people.savedPerson(bob.profile.deviceId)?.publicKey)
        alice.people.forgetPerson(bob.profile.deviceId)
        assertTrue(alice.network.admitAuthenticatedHello(hello(alice, other, challenge), alice.profile, challenge, alice.generation))
        assertNull(alice.people.savedPerson(bob.profile.deviceId))
    }

    @Test fun lostWifiAckDoesNotFallOverToBluetoothUntilExplicitRetryAndReplayIsIdempotent() = runBlocking {
        val sendSplit = Journal("split")
        val sendPeriod = Journal("period")
        val receivedSplit = Journal("split")
        val receivedPeriod = Journal("period")
        val alice = device("Alice", sendSplit, sendPeriod)
        val bob = device("Bob", receivedSplit, receivedPeriod)
        approve(alice, bob)
        approve(bob, alice)
        val routes = NearbyRoutes()
        val peerId = bob.profile.deviceId
        val split = NearbyTransfer("split-1", alice.profile.deviceId, peerId, "split payload", "receipt:split payload")
        val invite = NearbyTransfer("period-1", alice.profile.deviceId, peerId, "partner invitation", "receipt:partner invitation")
        sendSplit.pending = split
        sendPeriod.pending = invite
        var wifiAttempts = 0
        var bluetoothAttempts = 0

        routes.put(NearbyRoute(bob.profile, NearbyTransport.WIFI) {
            wifiAttempts++
            assertTrue(deliver(bob, it, NearbyTransport.WIFI).ok)
            throw IOException("Lost the reply after commit")
        })
        routes.put(NearbyRoute(bob.profile, NearbyTransport.BLUETOOTH) {
            bluetoothAttempts++
            deliver(bob, it, NearbyTransport.BLUETOOTH)
        })

        assertFalse(alice.network.deliverNext(routes, peerId, sendSplit, alice.profile, alice.generation))
        assertTrue(sendSplit.failed)
        val challenge = UUID.randomUUID().toString()
        assertTrue(alice.network.admitAuthenticatedHello(hello(alice, bob, challenge), alice.profile, challenge, alice.generation))
        requireNotNull(alice.network.refreshDiscovery()).join()
        assertFalse(alice.network.deliverNext(routes, peerId, sendSplit, alice.profile, alice.generation))
        assertEquals(1, wifiAttempts)
        assertEquals(0, bluetoothAttempts)

        assertTrue(alice.network.deliverNext(routes, peerId, sendPeriod, alice.profile, alice.generation))
        assertEquals(mapOf(invite.transferId to invite.payloadJson), receivedPeriod.receipts)
        assertTrue(sendSplit.failed) // The Period delivery was independent.

        alice.network.retryFailedDomains("split")
        assertTrue(alice.network.deliverNext(routes, peerId, sendSplit, alice.profile, alice.generation))
        assertEquals(2, bluetoothAttempts)
        assertEquals(mapOf(split.transferId to split.payloadJson), receivedSplit.receipts)
        assertNull(sendSplit.pending)
        assertNull(sendPeriod.pending)
    }

    @Test fun bluetoothApprovalWaitIsAuthenticatedAndCannotBeReplayedOnRetry() = runBlocking {
        val send = Journal("period")
        val receive = Journal("period")
        val alice = device("Alice", send)
        val bob = device("Bob", receive)
        approve(alice, bob)
        val peerId = bob.profile.deviceId
        send.pending = NearbyTransfer("invite", alice.profile.deviceId, peerId, "invitation", "receipt:invitation")
        val routes = NearbyRoutes()
        var previousReply: NearbyReply? = null
        routes.put(NearbyRoute(bob.profile, NearbyTransport.BLUETOOTH) { request ->
            previousReply ?: deliver(bob, request, NearbyTransport.BLUETOOTH).also { previousReply = it }
        })

        assertTrue(alice.network.deliverNext(routes, peerId, send, alice.profile, alice.generation))
        assertTrue(send.failed)
        assertTrue(send.awaitingApproval)
        assertTrue(receive.receipts.isEmpty())

        alice.network.retryFailedDomains("period")
        assertFalse(alice.network.deliverNext(routes, peerId, send, alice.profile, alice.generation))
        assertTrue(send.failed)
        assertFalse(send.awaitingApproval)
        assertTrue(receive.receipts.isEmpty())
    }

    @Test fun simultaneousBluetoothAndWifiFramesShareOneReceiptAndKeepTheTwoDomainsIndependent() = runBlocking {
        val spend = Journal("split")
        val period = Journal("period")
        val alice = device("Alice")
        val bob = device("Bob", spend, period)
        approve(bob, alice)
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace(any())).thenReturn(context.getSharedPreferences("Alice", Context.MODE_PRIVATE))
        val crypto = DeviceIdentityCrypto(vault)
        fun request(type: String): NearbyRequest {
            val payload = crypto.seal(bob.profile.publicKey, type.toByteArray(),
                payloadAad(type, alice.profile.deviceId, bob.profile.deviceId, "duplicate"))
            return NearbyRequest(type = type, sender = alice.profile, transferId = "duplicate",
                nonceBase64 = payload.nonceBase64, payloadBase64 = payload.ciphertextBase64)
        }
        val start = CompletableDeferred<Unit>()
        val consumers = listOf(NearbyTransport.WIFI, NearbyTransport.BLUETOOTH).flatMap { transport ->
            listOf("split", "period").map { domain ->
                async { start.await(); deliver(bob, request(domain), transport) }
            }
        }
        start.complete(Unit)
        assertTrue(consumers.awaitAll().all { it.ok })
        assertEquals(mapOf("duplicate" to "split"), spend.receipts)
        assertEquals(mapOf("duplicate" to "period"), period.receipts)
    }

    @Test fun noRouteOrCancelledSessionLeavesWorkPendingAndRestoreRejectsOldRouteWork() = runBlocking {
        val spend = Journal("split")
        val alice = device("Alice", spend)
        val bob = device("Bob")
        approve(alice, bob)
        val peerId = bob.profile.deviceId
        spend.pending = NearbyTransfer("split-1", alice.profile.deviceId, peerId, "payload", "receipt:payload")
        val routes = NearbyRoutes()
        val generation = alice.generation
        assertFalse(alice.network.deliverNext(routes, peerId, spend, alice.profile, generation))
        assertFalse(spend.failed)

        val entered = CompletableDeferred<Unit>()
        routes.put(NearbyRoute(bob.profile, NearbyTransport.BLUETOOTH) { entered.complete(Unit); awaitCancellation() })
        val attempt = async { alice.network.deliverNext(routes, peerId, spend, alice.profile, generation) }
        entered.await()
        attempt.cancelAndJoin()
        assertFalse(spend.failed)
        assertNotNull(spend.pending)

        val engine = BackupEngine(context, alice.gate)
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(archive, emptyList(), 1) is AppResult.Success)
        assertTrue(engine.import(ByteArrayInputStream(archive.toByteArray()), emptyList()) is AppResult.Success)
        assertTrue(runCatching {
            alice.network.deliverNext(routes, peerId, spend, alice.profile, generation)
        }.exceptionOrNull() is BackupStaleCommandException)
        whenever(alice.store.snapshot()).thenReturn(LocalProfile(name = "Alice", deviceId = alice.profile.deviceId))
        assertFalse(alice.network.deliverNext(routes, peerId, spend, alice.profile, alice.generation))
        assertFalse(spend.failed)
    }

    @Test fun recreatedNetworkDoesNotRestartAFailedSession() = runBlocking {
        NearbyFailureStore(context).markSessionFailed()
        val network = device("Alice").network
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, false)
        network.acquire("periodic-worker")
        try {
            withTimeout(10_000) {
                network.wifiStatus.first { it == "Wi-Fi search failed" }
                network.wakePending()
                network.release("periodic-worker")
                network.start()
                // A Wi-Fi failure must still allow an independent Bluetooth check.
                network.bluetoothStatus.first { it == BluetoothAvailability.UNSUPPORTED }
                network.wifiStatus.first { it == "Wi-Fi search failed" }
                network.status.first { it.contains("Tap refresh") }
                assertTrue(NearbyFailureStore(context).sessionFailed)
            }
        } finally {
            network.release("periodic-worker")
            network.stop()
        }
    }

    @Test fun restartingWithAFailedBluetoothSessionKeepsWifiIndependentUntilRefresh() = runBlocking {
        NearbyFailureStore(context).markBluetoothSessionFailed()
        val network = device("Alice").network
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, false)
        network.start()
        try {
            withTimeout(10_000) {
                network.bluetoothStatus.first { it == BluetoothAvailability.FAILED }
                network.wifiStatus.first { it != "Wi-Fi paused" }
                network.recheckBluetooth()
                network.wakePending()
                assertTrue(NearbyFailureStore(context).bluetoothSessionFailed)
                checkNotNull(network.refreshDiscovery()).join()
                network.bluetoothStatus.first { it == BluetoothAvailability.UNSUPPORTED }
                assertFalse(NearbyFailureStore(context).bluetoothSessionFailed)
            }
        } finally {
            network.stop()
        }
    }

    @Test fun foregroundOwnershipAndTheGlobalSwitchControlTheBluetoothSession() = runBlocking {
        val alice = device("Alice")
        val network = alice.network
        val enabled = alice.profileChanges.value
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, false)
        network.acquire("synthetic periodic worker")
        try {
            withTimeout(10_000) {
                network.wifiStatus.first { it != "Wi-Fi paused" }
                assertEquals(BluetoothAvailability.PAUSED, network.bluetoothStatus.value)
                network.start()
                network.bluetoothStatus.first { it == BluetoothAvailability.UNSUPPORTED }

                alice.profileChanges.value = enabled.copy(nearbyEnabled = false)
                network.status.first { it == "Nearby sharing is off" }
                network.bluetoothStatus.first { it == BluetoothAvailability.PAUSED }

                alice.profileChanges.value = enabled
                network.bluetoothStatus.first { it == BluetoothAvailability.UNSUPPORTED }
                network.stop()
                network.bluetoothStatus.first { it == BluetoothAvailability.PAUSED }
                assertTrue(network.nearbyPeers.value.isEmpty())
            }
        } finally {
            network.stop()
            network.release("synthetic periodic worker")
        }
    }

    private class Journal(override val type: String) : NearbyDomainAdapter {
        override val changes = emptyFlow<Unit>()
        val receipts = mutableMapOf<String, String>()
        private val transaction = Mutex()
        var pending: NearbyTransfer? = null
        var failed = false
        var awaitingApproval = false
        var approvals = 0

        override suspend fun dueFor(peerId: String) = listOfNotNull(pending?.takeIf { !failed && it.recipientDeviceId == peerId })
        override suspend fun receive(sender: NearbyProfile, transferId: String, payloadJson: String) = transaction.withLock {
            val applied = receipts.getOrPut(transferId) { payloadJson }
            NearbyReceiveResult(transferId, "receipt:$applied", acknowledged = applied == payloadJson)
        }
        override suspend fun markDelivered(transferId: String) { check(pending?.transferId == transferId); pending = null }
        override suspend fun markFailed(transferId: String, waitingForApproval: Boolean) {
            failed = true
            awaitingApproval = waitingForApproval
        }
        override suspend fun blockForeignDelivery(transferId: String) = error("Unexpected foreign delivery")
        override suspend fun peerApproved(peerId: String) { approvals++ }
        override suspend fun retryFailed() { failed = false }
    }
}
