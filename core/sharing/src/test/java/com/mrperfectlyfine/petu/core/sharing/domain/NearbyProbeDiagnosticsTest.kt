package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.security.DeviceIdentityCrypto
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class NearbyProbeDiagnosticsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val pin = Base64.getEncoder().encodeToString(ByteArray(91) { it.toByte() })
    private val sender = NearbyProfile("00000000-0000-0000-0000-000000000001", "private peer name", "private peer photo", pin)
    private val local = NearbyProfile("00000000-0000-0000-0000-000000000002", "private local name", "private local photo", pin)
    private val localProfile = LocalProfile(local.deviceId, local.name, local.photoBase64, true)
    private val sensitive = listOf(sender.deviceId, local.deviceId, sender.name, local.name,
        sender.photoBase64!!, local.photoBase64!!, pin, "private transfer", "private nonce",
        "private ciphertext", "private health data", "private digest", "private proof", "private nested cause")

    private data class Fixture(
        val network: NearbySharingNetwork,
        val profiles: ProfileStore,
        val people: PeopleRepository,
        val crypto: DeviceIdentityCrypto,
        val feedback: ActionFeedback,
    )

    private suspend fun fixture(debuggable: Boolean, vararg adapters: NearbyDomainAdapter): Fixture {
        context.applicationInfo.flags = if (debuggable)
            context.applicationInfo.flags or ApplicationInfo.FLAG_DEBUGGABLE
        else context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE.inv()
        val profiles = mock<ProfileStore>()
        val people = mock<PeopleRepository>()
        val crypto = mock<DeviceIdentityCrypto>()
        val feedback = mock<ActionFeedback>()
        whenever(profiles.snapshot()).thenReturn(localProfile)
        val network = NearbySharingNetwork(context, profiles, people, adapters.toSet(), crypto, feedback,
            NearbyFailureStore(context), BackupStateGate(context))
        ShadowLog.clear()
        return Fixture(network, profiles, people, crypto, feedback)
    }

    private fun request(type: String = "hello") = NearbyRequest(type = type, sender = sender,
        transferId = "private transfer", nonceBase64 = "private nonce", payloadBase64 = "private ciphertext")

    private fun frame(value: String): ByteArray = ByteArrayOutputStream().apply {
        val bytes = value.toByteArray(Charsets.UTF_8)
        DataOutputStream(this).apply { writeInt(bytes.size); write(bytes) }
    }.toByteArray()

    private fun socket(value: NearbyRequest = request()) = FramedSocket(ByteArrayInputStream(
        frame(nearbyJson.encodeToString(NearbyRequest.serializer(), value))))

    private class FramedSocket(private val source: InputStream) : Socket() {
        val written = ByteArrayOutputStream()
        var closeCount = 0
        var readTimeout = 0
        override fun getInputStream(): InputStream = source
        override fun getOutputStream(): OutputStream = written
        override fun setSoTimeout(timeout: Int) { readTimeout = timeout }
        override fun close() { closeCount++ }
        fun reply(): NearbyReply {
            val input = DataInputStream(ByteArrayInputStream(written.toByteArray()))
            val bytes = ByteArray(input.readInt()).also(input::readFully)
            check(input.available() == 0)
            return nearbyJson.decodeFromString(NearbyReply.serializer(), String(bytes, Charsets.UTF_8))
        }
    }

    private fun assertPrivateLogs(vararg extra: String) {
        val entries = ShadowLog.getLogsForTag("Petu")
        (sensitive + extra).forEach { value -> assertFalse(entries.any { value in it.msg }) }
        entries.forEach { assertNull(it.throwable) }
    }

    @Test fun probeFailureLogsStageAndClassWithoutSensitiveMessageOrStackTrace() {
        ShadowLog.clear()
        val error = SocketTimeoutException("private profile, peer address, payload and token")
        error.initCause(IllegalStateException("private nested cause"))

        PetuDiagnostics.failure("nearby", "probe_read", error)

        val entry = ShadowLog.getLogsForTag("Petu").single()
        assertEquals("nearby|probe_read|errorType=SocketTimeoutException", entry.msg)
        assertNull(entry.throwable)
    }

    @Test fun debugFramedHelloReportsStagesWithoutLoggingItsPrivateFields() = runBlocking {
        val fixture = fixture(debuggable = true)
        val socket = socket()

        fixture.network.handleIncoming(socket, local)

        assertEquals(NearbyReply(ok = true, profile = local), socket.reply())
        assertEquals(6_000, socket.readTimeout)
        assertEquals(1, socket.closeCount)
        verify(fixture.people).remember(sender)
        verifyNoInteractions(fixture.crypto, fixture.feedback)
        val expected = listOf("incoming_handler_start", "incoming_read_header", "incoming_read_body",
            "incoming_decode", "incoming_stable_admission", "incoming_profile", "incoming_validate",
            "incoming_remember", "incoming_dispatch", "incoming_reply_encode", "incoming_reply_write", "incoming_complete")
        assertEquals(expected.map { "nearby|$it|status=1" }, ShadowLog.getLogsForTag("Petu").map { it.msg })
        assertPrivateLogs()
    }

    @Test fun debugFramedDomainRequestKeepsHealthPayloadAndAckOutOfDiagnostics() = runBlocking {
        val domain = mock<NearbyDomainAdapter>()
        whenever(domain.type).thenReturn("period")
        val fixture = fixture(true, domain)
        whenever(fixture.people.savedPerson(sender.deviceId)).thenReturn(SavedPerson(sender.deviceId, sender.name,
            isSaved = true, publicKey = pin))
        whenever(fixture.crypto.open(any(), any(), any())).thenReturn("private health data".toByteArray())
        whenever(domain.receive(sender, "private transfer", "private health data"))
            .thenReturn(NearbyReceiveResult("private transfer", "private digest", true))
        whenever(fixture.crypto.proof(any(), any())).thenReturn("private proof")
        val socket = socket(request("period"))

        fixture.network.handleIncoming(socket, local)

        assertEquals(NearbyReply(ok = true, profile = local, transferId = "private transfer",
            digest = "private digest", proof = "private proof"), socket.reply())
        verify(domain).receive(sender, "private transfer", "private health data")
        assertEquals("nearby|incoming_complete|status=1", ShadowLog.getLogsForTag("Petu").last().msg)
        assertPrivateLogs()
    }

    @Test fun releaseFramedHelloHasNoSuccessfulStageChatter() = runBlocking {
        val fixture = fixture(debuggable = false)
        val socket = socket()

        fixture.network.handleIncoming(socket, local)

        assertTrue(socket.reply().ok)
        verify(fixture.people).remember(sender)
        assertTrue(ShadowLog.getLogsForTag("Petu").isEmpty())
    }

    @Test fun releaseReadAndDecodeFailuresArePrivateAndCannotStopTheNextHandler() = runBlocking {
        val fixture = fixture(debuggable = false)
        val error = SocketTimeoutException("private exception content")
        error.initCause(IllegalStateException("private nested cause"))
        fun timeout(afterHeader: Boolean) = FramedSocket(object : InputStream() {
            private val header = byteArrayOf(0, 0, 0, 10)
            private var offset = 0
            override fun read(): Int = if (afterHeader && offset < header.size) header[offset++].toInt() and 0xff
                else throw error
        })
        val header = timeout(afterHeader = false)
        val body = timeout(afterHeader = true)
        val malformed = FramedSocket(ByteArrayInputStream(frame("not JSON: private malformed payload")))
        val healthy = socket()

        fixture.network.handleIncoming(header, local)
        fixture.network.handleIncoming(body, local)
        fixture.network.handleIncoming(malformed, local)
        fixture.network.handleIncoming(healthy, local)

        assertTrue(healthy.reply().ok)
        verify(fixture.people).remember(sender)
        listOf(header, body, malformed, healthy).forEach { assertEquals(1, it.closeCount) }
        val logs = ShadowLog.getLogsForTag("Petu").map { it.msg }
        assertEquals(3, logs.size)
        assertEquals("nearby|incoming_read_header_1|errorType=SocketTimeoutException", logs[0])
        assertEquals("nearby|incoming_read_body_2|errorType=SocketTimeoutException", logs[1])
        assertTrue(logs[2].startsWith("nearby|incoming_decode_3|errorType="))
        assertPrivateLogs("private exception content", "private malformed payload")
    }

    @Test fun debugStagePrecedesSuspendedProfileReadAndDoesNotPretendReplyCompleted() = runBlocking {
        val fixture = fixture(debuggable = true)
        val release = CompletableDeferred<Unit>()
        whenever(fixture.profiles.snapshot()) doSuspendableAnswer { release.await(); localProfile }
        val socket = socket()
        val handler = launch(start = CoroutineStart.UNDISPATCHED) { fixture.network.handleIncoming(socket, local) }
        try {
            assertFalse(handler.isCompleted)
            assertEquals("nearby|incoming_profile|status=1", ShadowLog.getLogsForTag("Petu").last().msg)
            assertEquals(0, socket.written.size())
            assertEquals(0, socket.closeCount)
            verify(fixture.people, never()).remember(any())
        } finally {
            release.complete(Unit)
            withTimeout(3_000) { handler.join() }
        }
        assertTrue(socket.reply().ok)
        assertEquals("nearby|incoming_complete|status=1", ShadowLog.getLogsForTag("Petu").last().msg)
        assertPrivateLogs()
    }

    @Test fun cancelledIncomingHandlerClosesItsSocketAndPreservesCancellation() = runBlocking {
        val fixture = fixture(debuggable = true)
        val cancelled = CancellationException("private cancellation content")
        whenever(fixture.profiles.snapshot()).thenThrow(cancelled)
        val socket = socket()

        val thrown = runCatching { fixture.network.handleIncoming(socket, local) }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
        assertEquals(cancelled.message, thrown?.message)

        assertEquals(1, socket.closeCount)
        assertEquals(0, socket.written.size())
        verify(fixture.people, never()).remember(any())
        assertEquals("nearby|incoming_cancelled|status=1", ShadowLog.getLogsForTag("Petu").last().msg)
        assertFalse(ShadowLog.getLogsForTag("Petu").any { "errorType=" in it.msg })
        assertPrivateLogs("private cancellation content")
    }

    @Test fun cancelledSocketReadDoesNotLogFailureButTheSameActiveRemoteErrorDoes() = runBlocking {
        val fixture = fixture(debuggable = false)
        val owner = Job()
        val error = SocketException("private closed socket content")
        lateinit var localShutdown: FramedSocket
        localShutdown = FramedSocket(object : InputStream() {
            override fun read(): Int {
                // Session cancellation closes a blocking socket before Java reports its read error.
                owner.cancel()
                localShutdown.close()
                throw error
            }
        })
        val cancelled = launch(owner, start = CoroutineStart.UNDISPATCHED) {
            fixture.network.handleIncoming(localShutdown, local)
        }
        withTimeout(3_000) { cancelled.join() }
        assertTrue(cancelled.isCancelled)
        assertEquals(2, localShutdown.closeCount) // Session close plus handler-owned use cleanup.
        assertTrue(ShadowLog.getLogsForTag("Petu").isEmpty())

        val remoteShutdown = FramedSocket(object : InputStream() {
            override fun read(): Int = throw error
        })
        fixture.network.handleIncoming(remoteShutdown, local)
        assertEquals(1, remoteShutdown.closeCount)
        assertEquals("nearby|incoming_read_header_2|errorType=SocketException",
            ShadowLog.getLogsForTag("Petu").single().msg)
        verify(fixture.people, never()).remember(any())
        assertPrivateLogs("private closed socket content")
    }
}
