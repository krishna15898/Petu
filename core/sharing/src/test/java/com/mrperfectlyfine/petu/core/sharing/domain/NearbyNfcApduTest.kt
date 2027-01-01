package com.mrperfectlyfine.petu.core.sharing.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NearbyNfcApduTest {
    private val select = NearbyNfcApdu.select("F0504554550001")

    @Test fun chunkedExchangePreservesAllBytesInBothDirections() {
        val mailbox = NearbyNfcMailbox(select)
        val request = ByteArray(MAX_FRAME_BYTES) { (it * 47).toByte() }
        val reply = ByteArray(530) { (it * 19).toByte() }
        fun transceive(bytes: ByteArray): ByteArray = when (val step = mailbox.accept(bytes)) {
            is NearbyNfcMailbox.Result.Response -> step.bytes
            is NearbyNfcMailbox.Result.Request -> {
                assertArrayEquals(request, step.bytes)
                mailbox.complete(reply)
            }
        }
        assertArrayEquals(NearbyNfcApdu.OK, transceive(select))
        repeat(2) {
            assertArrayEquals(reply, NearbyNfcApdu.exchange(request, ::transceive))
        }
    }

    @Test fun wrongEditionAndMalformedCommandsNeverCommitData() {
        val mailbox = NearbyNfcMailbox(select)
        fun rejected(command: ByteArray) {
            assertArrayEquals(NearbyNfcApdu.ERROR, (mailbox.accept(command) as NearbyNfcMailbox.Result.Response).bytes)
        }
        rejected(NearbyNfcApdu.select("F0504554550002"))
        rejected(NearbyNfcApdu.command(NearbyNfcApdu.COMMIT))
        mailbox.accept(select)
        rejected(NearbyNfcApdu.command(NearbyNfcApdu.APPEND, byteArrayOf(1)).also { it[4] = 2 })
        rejected(NearbyNfcApdu.command(NearbyNfcApdu.COMMIT))
    }

    @Test fun aPeerCannotReadUntilCommitOrStreamAnUnboundedReply() {
        val mailbox = NearbyNfcMailbox(select)
        mailbox.accept(select)
        val rejected = mailbox.accept(NearbyNfcApdu.command(NearbyNfcApdu.READ)) as NearbyNfcMailbox.Result.Response
        assertArrayEquals(NearbyNfcApdu.ERROR, rejected.bytes)
        val chunk = ByteArray(NearbyNfcApdu.CHUNK) + NearbyNfcApdu.MORE
        assertThrows(IllegalArgumentException::class.java) {
            NearbyNfcApdu.exchange(byteArrayOf(1)) { command ->
                if (command[1].toInt() == NearbyNfcApdu.READ) chunk else NearbyNfcApdu.OK
            }
        }
    }
}
