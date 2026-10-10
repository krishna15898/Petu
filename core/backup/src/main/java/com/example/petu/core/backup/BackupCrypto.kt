package com.example.petu.core.backup

import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

class BackupPasswordRequiredException : IllegalArgumentException(
    "This backup is encrypted. Enter its backup password.",
)

/**
 * Streaming password encryption for user-held backup archives.
 *
 * Format v1: ASCII magic "PETUENC1" + 16-byte salt + 12-byte GCM nonce +
 * AES-256-GCM ciphertext/tag.
 */
@Singleton
class BackupCrypto @Inject constructor() {
    private val random = SecureRandom()

    /** Reads at most eight bytes; callers close this probe and reopen for import. */
    fun isEncryptedBackup(source: InputStream): Boolean = source.readBackupPrefix(MAGIC.size).contentEquals(MAGIC)

    fun encryptingStream(destination: OutputStream, passphrase: String): OutputStream {
        validatePassphrase(passphrase)
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        destination.write(MAGIC)
        destination.write(salt)
        destination.write(nonce)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(MAGIC)
        return CipherOutputStream(destination, cipher)
    }

    fun decryptingOrPlain(source: InputStream, passphrase: String?): InputStream {
        val input = PushbackInputStream(source.bufferedForBackup(), MAGIC.size)
        val prefix = input.readBackupPrefix(MAGIC.size)
        if (!prefix.contentEquals(MAGIC)) {
            if (prefix.isNotEmpty()) input.unread(prefix)
            return input
        }

        val password = passphrase?.takeIf { it.isNotBlank() } ?: throw BackupPasswordRequiredException()
        val salt = readExactly(input, SALT_BYTES)
        val nonce = readExactly(input, NONCE_BYTES)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(MAGIC)
        return CipherInputStream(input, cipher)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        validatePassphrase(passphrase)
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            SecretKeySpec(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                "AES",
            )
        } finally {
            spec.clearPassword()
        }
    }

    private fun readExactly(input: InputStream, size: Int): ByteArray {
        val bytes = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(bytes, offset, size - offset)
            require(read >= 0) { "Encrypted backup header is truncated." }
            offset += read
        }
        return bytes
    }

    companion object {
        const val MIN_PASSWORD_LENGTH = 8
        private val MAGIC = "PETUENC1".toByteArray(Charsets.US_ASCII)
        private const val SALT_BYTES = 16
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val PBKDF2_ITERATIONS = 210_000

        fun validatePassphrase(passphrase: String) {
            require(passphrase.length in MIN_PASSWORD_LENGTH..256) {
                "Backup password must be at least $MIN_PASSWORD_LENGTH characters."
            }
        }
    }
}
