package com.example.petu.core.integrations.fitbit

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * RFC 7636 PKCE code_verifier/code_challenge generation for the Fitbit OAuth flow.
 * Fitbit's OAuth apps must be registered as "Public" clients to use PKCE (no client_secret).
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

    private fun base64UrlEncode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}
