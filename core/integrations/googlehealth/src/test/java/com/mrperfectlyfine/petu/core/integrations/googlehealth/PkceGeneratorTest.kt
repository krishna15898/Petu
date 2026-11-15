package com.mrperfectlyfine.petu.core.integrations.googlehealth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceGeneratorTest {

    // RFC 7636 Appendix B's worked example - a known-answer test for the S256 derivation.
    private val rfcCodeVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
    private val rfcCodeChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"

    @Test
    fun `deriveCodeChallenge matches RFC 7636's worked example`() {
        assertEquals(rfcCodeChallenge, PkceGenerator.deriveCodeChallenge(rfcCodeVerifier))
    }

    @Test
    fun `deriveCodeChallenge is deterministic for the same verifier`() {
        val a = PkceGenerator.deriveCodeChallenge(rfcCodeVerifier)
        val b = PkceGenerator.deriveCodeChallenge(rfcCodeVerifier)

        assertEquals(a, b)
    }

    @Test
    fun `deriveCodeChallenge differs for different verifiers`() {
        assertNotEquals(
            PkceGenerator.deriveCodeChallenge(rfcCodeVerifier),
            PkceGenerator.deriveCodeChallenge("a-different-verifier-value-1234567890"),
        )
    }

    @Test
    fun `generateCodeVerifier produces a URL-safe unpadded string within RFC 7636's 43-128 char range`() {
        val verifier = PkceGenerator.generateCodeVerifier()

        assertTrue("length ${verifier.length} not in [43, 128]", verifier.length in 43..128)
        assertTrue(verifier.matches(Regex("^[A-Za-z0-9\\-_]+$")))
    }

    @Test
    fun `generateCodeVerifier is randomized across calls`() {
        assertNotEquals(PkceGenerator.generateCodeVerifier(), PkceGenerator.generateCodeVerifier())
    }
}
