package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.*
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.security.DeviceIdentityCrypto
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class NearbyDomainDispatchTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val pin = java.util.Base64.getEncoder().encodeToString(ByteArray(91) { it.toByte() })
    private val sender = NearbyProfile("00000000-0000-0000-0000-000000000001", "Alice", publicKey = pin)
    private val local = NearbyProfile("00000000-0000-0000-0000-000000000002", "Bob", publicKey = pin)
    private val people = mock<PeopleRepository>()
    private val crypto = mock<DeviceIdentityCrypto>()
    private val feedback = mock<ActionFeedback>()

    private fun adapter(type: String): NearbyDomainAdapter = mock<NearbyDomainAdapter>().also {
        whenever(it.type).thenReturn(type)
    }

    private val gate by lazy { BackupStateGate(context) }
    private suspend fun network(vararg adapters: NearbyDomainAdapter): NearbySharingNetwork {
        val profiles = mock<ProfileStore>()
        whenever(profiles.snapshot()).thenReturn(LocalProfile(local.deviceId, local.name, null, true))
        return NearbySharingNetwork(context, profiles, people, adapters.toSet(), crypto, feedback, NearbyFailureStore(context), gate).also {
            clearInvocations(*adapters)
        }
    }

    private fun request(type: String) = NearbyRequest(type = type, sender = sender,
        transferId = "transfer", nonceBase64 = "nonce", payloadBase64 = "payload")

    private suspend fun approve() {
        whenever(people.savedPerson(sender.deviceId)).thenReturn(SavedPerson(sender.deviceId, sender.name,
            isSaved = true, publicKey = sender.publicKey))
        whenever(crypto.open(any(), any(), any())).thenReturn("domain JSON".toByteArray())
        whenever(crypto.proof(any(), any())).thenReturn("proof")
    }

    @Test fun helloApprovalProofRequiresExplicitApprovalAndEchoesOnlyAFreshValidChallenge() = runBlocking {
        val period = adapter("period"); val transport = network(period)
        val challenge = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
        val hello = NearbyRequest(type = "hello", sender = sender, transferId = challenge)
        assertNull(transport.receiveRequest(hello, local).proof)
        approve()
        val reply = transport.receiveRequest(hello, local)
        assertEquals(challenge, reply.transferId)
        assertEquals("proof", reply.proof)
        verify(crypto).proof(pin, approvalValue(sender.deviceId, local.deviceId, challenge))
        assertNull(transport.receiveRequest(hello.copy(transferId = null), local).proof) // Legacy hello stays compatible.
        assertNull(transport.receiveRequest(hello.copy(transferId = "invalid"), local).proof)
        verifyNoInteractions(period)
    }

    @Test fun onlyPinnedAuthenticatedApprovalCanResumeSetupAndNeverCallsDeliveryRetry() = runBlocking {
        approve()
        val period = adapter("period"); val split = adapter("split"); val transport = network(period, split)
        val challenge = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
        val reply = NearbyReply(ok = true, profile = sender, transferId = challenge, proof = "approval proof")
        assertFalse(transport.applyHelloApproval(reply.copy(transferId = "old challenge"), challenge, local))
        assertFalse(transport.applyHelloApproval(reply.copy(proof = null), challenge, local))
        assertFalse(transport.applyHelloApproval(reply.copy(profile = sender.copy(publicKey = "changed key")), challenge, local))
        assertFalse(transport.applyHelloApproval(reply, challenge, local)) // Bad cryptographic proof.
        verifyNoInteractions(period, split)
        whenever(crypto.verifyProof(pin, approvalValue(local.deviceId, sender.deviceId, challenge), "approval proof")).thenReturn(true)
        assertTrue(transport.applyHelloApproval(reply, challenge, local))
        verify(period).peerApproved(sender.deviceId)
        verify(period, never()).retryFailed()
        verify(split, never()).retryFailed()
        Unit
    }

    @Test fun unsupportedDomainIsRefusedWithoutDecryptingOrInvokingAnAdapter() = runBlocking {
        val split = adapter("split")
        val reply = network(split).receiveRequest(request("unsupported"), local)
        assertFalse(reply.ok)
        verifyNoInteractions(crypto, split, feedback)
        verify(people).remember(sender)
    }

    @Test fun changedPinnedKeyRequiresDeviceApprovalBeforeDomainDataCanBeOpened() = runBlocking {
        val period = adapter("period")
        whenever(people.savedPerson(sender.deviceId)).thenReturn(SavedPerson(sender.deviceId, sender.name,
            isSaved = true, publicKey = "previous key"))
        val reply = network(period).receiveRequest(request("period"), local)
        assertFalse(reply.ok)
        assertTrue(reply.waitingForApproval)
        verifyNoInteractions(crypto, period, feedback)
    }

    @Test fun acknowledgedMessageGoesOnlyToItsDomainAndGetsDomainBoundProof() = runBlocking {
        approve()
        val split = adapter("split")
        val period = adapter("period")
        whenever(period.receive(sender, "transfer", "domain JSON"))
            .thenReturn(NearbyReceiveResult("transfer", "digest", true))
        val reply = network(split, period).receiveRequest(request("period"), local)
        assertTrue(reply.ok)
        assertEquals("digest", reply.digest)
        assertEquals("proof", reply.proof)
        verify(period).receive(sender, "transfer", "domain JSON")
        verifyNoInteractions(split)
        verify(crypto).open(eq(pin), any(), eq(payloadAad("period", sender.deviceId, local.deviceId, "transfer")))
        verify(crypto).proof(pin, ackValue("period", "transfer", "digest"))
        Unit
    }

    @Test fun domainRefusalCannotBecomeAProofOrSuccessMessage() = runBlocking {
        approve()
        val period = adapter("period")
        whenever(period.receive(sender, "transfer", "domain JSON"))
            .thenReturn(NearbyReceiveResult("transfer", "digest", false, "not a success"))
        val reply = network(period).receiveRequest(request("period"), local)
        assertFalse(reply.ok)
        assertFalse(reply.waitingForApproval)
        assertNull(reply.proof)
        verify(crypto, never()).proof(any(), any())
        verifyNoInteractions(feedback)
    }

    @Test fun oneDomainFailureDoesNotPreventAnUnrelatedDomainMessage() = runBlocking {
        approve()
        val split = adapter("split")
        val period = adapter("period")
        whenever(period.receive(sender, "transfer", "domain JSON")).thenThrow(IllegalArgumentException("invalid period payload"))
        whenever(split.receive(sender, "transfer", "domain JSON"))
            .thenReturn(NearbyReceiveResult("transfer", "split digest", true))
        val transport = network(period, split)
        assertTrue(runCatching { transport.receiveRequest(request("period"), local) }.isFailure)
        assertTrue(transport.receiveRequest(request("split"), local).ok)
    }

    @Test fun preDecryptionApprovalRefusalWithoutDigestPausesOnlyTheOwningDelivery() = runBlocking {
        val split = adapter("split")
        val period = adapter("period")
        val item = NearbyTransfer("transfer", local.deviceId, sender.deviceId, "payload", "expected digest")
        val peer = NearbyPeer(sender.deviceId, sender.name, sender.photoBase64, sender.publicKey,
            "127.0.0.1", 4321)
        network(split, period).applyReply(period, item, peer,
            NearbyReply(ok = false, profile = sender, transferId = item.transferId, waitingForApproval = true))
        verify(period).markFailed("transfer", true)
        verify(period, never()).markDelivered(any())
        verifyNoInteractions(split, crypto)
    }

    @Test fun anIncomingMessageCannotReadOrMutateIntermediateImportedHealthData() = runBlocking {
        approve()
        val period = adapter("period")
        var health = "incoming-health"
        var other = "incoming-other"
        val changed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        fun store(name: String, read: () -> String, write: (String) -> Unit) = object : BackupContributor {
            override val domain = name
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): JsonElement = JsonPrimitive(read())
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                val value = payload.jsonPrimitive.content
                write(value)
                if (!ctx.isRollback && name == "health") { changed.complete(Unit); release.await() }
                if (!ctx.isRollback && name == "other") error("later-domain import failed")
            }
        }
        val contributors = listOf(store("health", { health }, { health = it }), store("other", { other }, { other = it }))
        val engine = BackupEngine(context, gate)
        val output = ByteArrayOutputStream()
        assertTrue(engine.export(output, contributors, 1) is AppResult.Success)
        health = "original-health"
        other = "original-other"
        whenever(period.receive(sender, "transfer", "domain JSON")).thenAnswer {
            assertEquals("original-health", health)
            assertEquals("original-other", other)
            NearbyReceiveResult("transfer", "digest", true)
        }
        val transport = network(period)
        val restore = async { engine.import(ByteArrayInputStream(output.toByteArray()), contributors) }
        changed.await()
        val incoming = async(start = CoroutineStart.UNDISPATCHED) { transport.receiveRequest(request("period"), local) }
        assertFalse(incoming.isCompleted)
        verify(period, never()).receive(any(), any(), any())
        release.complete(Unit)
        assertTrue(restore.await() is AppResult.Failure)
        assertTrue(incoming.await().ok)
        assertEquals("original-health", health)
    }

    @Test fun featureRetryClearsOnlyItsOwnFailedDeliveries() = runBlocking {
        val split = adapter("split")
        val period = adapter("period")
        var splitFailed = true
        var periodFailed = true
        whenever(split.retryFailed()).thenAnswer { splitFailed = false; Unit }
        whenever(period.retryFailed()).thenAnswer { periodFailed = false; Unit }
        network(split, period).retryFailedDomains("split")
        assertFalse(splitFailed)
        assertTrue(periodFailed)
        verify(split).retryFailed()
        verifyNoInteractions(period)
    }

    @Test fun explicitAllDomainRetryClearsFailedDeliveriesAcrossBothDomains() = runBlocking {
        val split = adapter("split")
        val period = adapter("period")
        var splitFailed = true
        var periodFailed = true
        whenever(split.retryFailed()).thenAnswer { splitFailed = false; Unit }
        whenever(period.retryFailed()).thenAnswer { periodFailed = false; Unit }
        network(split, period).retryFailedDomains(null)
        assertFalse(splitFailed)
        assertFalse(periodFailed)
    }

    @Test fun discoveryRefreshClearsProbeGatesButKeepsBothDomainsFailed() = runBlocking {
        val split = adapter("split")
        val period = adapter("period")
        val network = network(split, period)
        val failures = NearbyFailureStore(context)
        failures.markSessionFailed()
        failures.markServiceFailed("synthetic-peer")

        requireNotNull(network.refreshDiscovery()).join()

        assertFalse(failures.sessionFailed)
        assertEquals(0, failures.failedServiceCount)
        verifyNoInteractions(split, period)
    }
}
