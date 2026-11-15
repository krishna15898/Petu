package com.mrperfectlyfine.petu.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {
    private val crypto = BackupCrypto()

    @Test
    fun `chosen password length and characters round trip without normalization`() {
        val payload = "synthetic backup payload".toByteArray()
        for (password in listOf("x", "1234567", " ", "  x  ", "🔐é", "x".repeat(300))) {
            val output = ByteArrayOutputStream()
            crypto.encryptingStream(output, password).use { it.write(payload) }
            val archive = output.toByteArray()
            assertArrayEquals(payload, crypto.decryptingOrPlain(ByteArrayInputStream(archive), password).use { it.readBytes() })
            assertTrue(runCatching {
                crypto.decryptingOrPlain(ByteArrayInputStream(archive), password + "x").use { it.readBytes() }
            }.isFailure)
        }
    }

    @Test
    fun `empty password is still required for encrypted backups`() {
        assertTrue(runCatching { crypto.encryptingStream(ByteArrayOutputStream(), "") }.isFailure)
        val output = ByteArrayOutputStream()
        crypto.encryptingStream(output, "x").use { it.write(byteArrayOf(1)) }
        assertTrue(runCatching {
            crypto.decryptingOrPlain(ByteArrayInputStream(output.toByteArray()), "")
        }.exceptionOrNull() is BackupPasswordRequiredException)
    }

    @Test
    fun `encryption probe reads at most eight short stream bytes and distinguishes plain EOF`() {
        for (payload in listOf("PETUENC1body", "PK\u0003\u0004zip body", "{\"plain\":true}", "PETUENC", "", "{}")) {
            val bytes = payload.toByteArray()
            val source = object : FilterInputStream(ChunkedBackupInputStream(bytes, true)) {
                var consumed = 0
                override fun read(): Int = super.read().also { if (it >= 0) consumed++ }
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
                    super.read(bytes, offset, length).also { if (it > 0) consumed += it }
            }
            assertEquals(payload.startsWith("PETUENC1"), crypto.isEncryptedBackup(source))
            assertEquals(minOf(8, bytes.size), source.consumed)
            assertEquals(bytes.getOrNull(8)?.toInt() ?: -1, source.read())
        }
    }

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
