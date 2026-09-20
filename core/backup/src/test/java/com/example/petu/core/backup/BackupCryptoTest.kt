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
