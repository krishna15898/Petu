package com.example.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import com.example.petu.core.security.DeviceIdentityCrypto
import com.example.petu.core.sharing.data.model.NearbyProfile
import com.example.petu.core.sharing.data.model.SavedPerson
import com.example.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.runBlocking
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

    private fun network(vararg adapters: NearbyDomainAdapter): NearbySharingNetwork =
        NearbySharingNetwork(context, mock(), people, adapters.toSet(), crypto, feedback, NearbyFailureStore(context)).also {
            clearInvocations(*adapters)
        }

    private fun request(type: String) = NearbyRequest(type = type, sender = sender,
        transferId = "transfer", nonceBase64 = "nonce", payloadBase64 = "payload")

    private suspend fun approve() {
        whenever(people.savedPerson(sender.deviceId)).thenReturn(SavedPerson(sender.deviceId, sender.name,
            isSaved = true, publicKey = sender.publicKey))
        whenever(crypto.open(any(), any(), any())).thenReturn("domain JSON".toByteArray())
        whenever(crypto.proof(any(), any())).thenReturn("proof")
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
        assertTrue(reply.waitingForApproval)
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

    @Test fun commonPeopleRetryClearsFailedDeliveriesAcrossBothDomains() = runBlocking {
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
}
