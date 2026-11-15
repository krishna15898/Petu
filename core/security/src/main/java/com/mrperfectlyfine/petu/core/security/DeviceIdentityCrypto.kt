package com.mrperfectlyfine.petu.core.security

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class SealedPayload(
    val nonceBase64: String,
    val ciphertextBase64: String,
)

/**
 * Persistent install identity for local peer-to-peer protocols.
 *
 * The private key is stored in [KeyVault]'s encrypted preferences (ultimately
 * protected by Android Keystore); only the X.509 public key is advertised. Saved
 * peers pin that public key so a device-id/name collision cannot impersonate a
 * previously-approved person.
 */
@Singleton
class DeviceIdentityCrypto @Inject constructor(
    keyVault: KeyVault,
) {
    private val prefs = keyVault.forNamespace(NAMESPACE)
    private val random = SecureRandom()

    @Synchronized
    private fun keyPair(): KeyPair {
        val privateEncoded = prefs.getString(KEY_PRIVATE, null)
        val publicEncoded = prefs.getString(KEY_PUBLIC, null)
        if (privateEncoded != null && publicEncoded != null) {
            runCatching {
                val factory = KeyFactory.getInstance("EC")
                return KeyPair(
                    factory.generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicEncoded))),
                    factory.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateEncoded))),
                )
            }
        }

        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), random)
        val created = generator.generateKeyPair()
        prefs.edit()
            .putString(KEY_PRIVATE, Base64.getEncoder().encodeToString(created.private.encoded))
            .putString(KEY_PUBLIC, Base64.getEncoder().encodeToString(created.public.encoded))
            .commit()
        return created
    }

    fun publicKeyBase64(): String = Base64.getEncoder().encodeToString(keyPair().public.encoded)

    fun seal(peerPublicKeyBase64: String, plaintext: ByteArray, aad: String): SealedPayload {
        val nonce = ByteArray(GCM_NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey(peerPublicKeyBase64), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plaintext)
        return SealedPayload(
            nonceBase64 = Base64.getEncoder().encodeToString(nonce),
            ciphertextBase64 = Base64.getEncoder().encodeToString(encrypted),
        )
    }

    fun open(peerPublicKeyBase64: String, sealed: SealedPayload, aad: String): ByteArray {
        val nonce = Base64.getDecoder().decode(sealed.nonceBase64)
        require(nonce.size == GCM_NONCE_BYTES) { "Invalid nearby-sharing nonce." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey(peerPublicKeyBase64), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(Base64.getDecoder().decode(sealed.ciphertextBase64))
    }

    fun proof(peerPublicKeyBase64: String, value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(deriveSharedKey(peerPublicKeyBase64, "proof"), "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal(value.toByteArray(Charsets.UTF_8)))
    }

    fun verifyProof(peerPublicKeyBase64: String, value: String, proofBase64: String): Boolean =
        runCatching {
            MessageDigest.isEqual(
                Base64.getDecoder().decode(proof(peerPublicKeyBase64, value)),
                Base64.getDecoder().decode(proofBase64),
            )
        }.getOrDefault(false)

    private fun aesKey(peerPublicKeyBase64: String): SecretKeySpec =
        SecretKeySpec(deriveSharedKey(peerPublicKeyBase64, "payload"), "AES")

    private fun deriveSharedKey(peerPublicKeyBase64: String, purpose: String): ByteArray {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(keyPair().private)
        agreement.doPhase(decodePublicKey(peerPublicKeyBase64), true)
        val shared = agreement.generateSecret()
        return MessageDigest.getInstance("SHA-256").digest(
            "petu-nearby-v3|$purpose|".toByteArray(Charsets.UTF_8) + shared,
        )
    }

    private fun decodePublicKey(encoded: String): PublicKey {
        val bytes = Base64.getDecoder().decode(encoded)
        require(bytes.size in 80..160) { "Invalid nearby-sharing public key." }
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    companion object {
        private const val NAMESPACE = "nearby_device_identity"
        private const val KEY_PRIVATE = "ec_private_pkcs8"
        private const val KEY_PUBLIC = "ec_public_x509"
        private const val GCM_NONCE_BYTES = 12
        private const val GCM_TAG_BITS = 128

        fun isPlausiblePublicKey(encoded: String): Boolean = runCatching {
            val bytes = Base64.getDecoder().decode(encoded)
            bytes.size in 80..160
        }.getOrDefault(false)

        /** Short visual code for in-person pairing; not a secret. */
        fun fingerprint(encoded: String?): String {
            if (encoded.isNullOrBlank()) return "Unpaired"
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(encoded.toByteArray(Charsets.UTF_8))
                .take(4)
                .joinToString("") { "%02X".format(it) }
            return digest.chunked(4).joinToString("-")
        }
    }
}
