package com.mrperfectlyfine.petu.core.integrations.googlehealth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * RFC 7636 PKCE code_verifier/code_challenge generation for the GoogleHealth OAuth flow.
 * GoogleHealth's OAuth apps must be registered as "Public" clients to use PKCE (no client_secret).
 */
internal object PkceGenerator {

    private val secureRandom = SecureRandom()

    /** 43-128 char unreserved-charset string per RFC 7636 section 4.1. */
    fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        secureRandom.nextBytes(bytes)
        return base64UrlEncode(bytes)
    }

    /** S256 code_challenge derived from [codeVerifier] per RFC 7636 section 4.2. */
    fun deriveCodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return base64UrlEncode(digest)
    }

    // Byte-for-byte equivalent to android.util.Base64.encodeToString(bytes, URL_SAFE
    // or NO_WRAP or NO_PADDING) - both are RFC 4648 URL-safe base64 without padding -
    // but android.util.Base64 throws on the JVM unit-test classpath (unmocked
    // android.jar stub), so this uses the JDK's own encoder instead.
    private fun base64UrlEncode(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
