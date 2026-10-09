package com.example.petu.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {
    private val crypto = BackupCrypto()

    @Test
    fun `encrypted backup round trips`() {
        val payload = ByteArray(256 * 1024) { (it % 251).toByte() }
        val output = ByteArrayOutputStream()
        crypto.encryptingStream(output, "correct horse battery staple").use { it.write(payload) }

        val decoded = crypto.decryptingOrPlain(
            ByteArrayInputStream(output.toByteArray()),
            "correct horse battery staple",
        ).use { it.readBytes() }

        assertArrayEquals(payload, decoded)
    }

    @Test
    fun `historical plaintext input passes through unchanged without a password`() {
        val payload = """{"backupVersion":1}""".toByteArray()
        val decoded = crypto.decryptingOrPlain(ByteArrayInputStream(payload), null).use { it.readBytes() }
        assertArrayEquals(payload, decoded)
    }

    @Test
    fun `encrypted backup round trips through unavailable short chunks and occasional zero reads`() {
        val payload = ByteArray(4096) { (it % 251).toByte() }
        val output = ByteArrayOutputStream()
        crypto.encryptingStream(output, "synthetic8").use { it.write(payload) }
        for (zeroBeforeChunk in listOf(false, true)) {
            val decoded = crypto.decryptingOrPlain(
                ChunkedBackupInputStream(output.toByteArray(), zeroBeforeChunk), "synthetic8",
            ).use { it.readBytes() }
            assertArrayEquals(payload, decoded)
        }
    }

    @Test
    fun `short plaintext EOF retains every probed byte including an incomplete magic prefix`() {
        for (payload in listOf(byteArrayOf(), "{}".toByteArray(), "PETUENC".toByteArray())) {
            val decoded = crypto.decryptingOrPlain(ChunkedBackupInputStream(payload, true), null).use { it.readBytes() }
            assertArrayEquals(payload, decoded)
        }
    }

    @Test
    fun `encrypted header truncated after its magic is rejected with short chunks`() {
        val payload = "PETUENC1".toByteArray() + ByteArray(5)
        val failure = runCatching { crypto.decryptingOrPlain(ChunkedBackupInputStream(payload), "synthetic8") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("header is truncated"))
    }

    @Test
    fun `encrypted input without a password is rejected`() {
        val output = ByteArrayOutputStream()
        crypto.encryptingStream(output, "correct horse").use { it.write("secret".toByteArray()) }

        assertTrue(
            runCatching {
                crypto.decryptingOrPlain(ByteArrayInputStream(output.toByteArray()), null).readBytes()
            }.exceptionOrNull() is BackupPasswordRequiredException,
        )
    }

    @Test
    fun `wrong password cannot authenticate encrypted backup`() {
        val output = ByteArrayOutputStream()
        crypto.encryptingStream(output, "correct horse").use { it.write("secret".toByteArray()) }

        assertTrue(
            runCatching {
                crypto.decryptingOrPlain(
                    ByteArrayInputStream(output.toByteArray()),
                    "wrong passphrase",
                ).use { it.readBytes() }
            }.isFailure,
        )
    }
}
