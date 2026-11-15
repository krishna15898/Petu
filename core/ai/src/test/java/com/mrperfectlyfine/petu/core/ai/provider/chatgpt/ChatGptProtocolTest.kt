package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

internal class SignedIdentityFixture {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val keys: JsonObject = buildJsonObject {
        putJsonArray("keys") { addJsonObject {
            put("kid", "test-key"); put("kty", "RSA"); put("alg", "RS256"); put("use", "sig")
            val key = pair.public as RSAPublicKey
            put("n", base64Url(key.modulus.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()))
            put("e", base64Url(key.publicExponent.toByteArray()))
        } }
    }
    fun token(now: Long, nonce: String? = "nonce", modify: JsonObjectBuilder.() -> Unit = {}): String {
        val header = base64Url("""{"alg":"RS256","kid":"test-key"}""".toByteArray())
        val claims = buildJsonObject {
            put("iss", ISSUER); put("aud", "registered-client"); put("sub", "test-subject")
            put("iat", now / 1000); put("exp", now / 1000 + 300)
            put("email", "test@example.invalid")
            nonce?.let { put("nonce", it) }
            modify()
        }
        val content = "$header.${base64Url(claims.toString().toByteArray())}"
        val signature = Signature.getInstance("SHA256withRSA").apply { initSign(pair.private); update(content.toByteArray()) }.sign()
        return "$content.${base64Url(signature)}"
    }
}

class ChatGptProtocolTest {
    private val now = 1_800_000_000_000L
    private val fixture = SignedIdentityFixture()
    private fun verify(token: String, clientId: String = "registered-client", nonce: String = "nonce") =
        ChatGptIdentity.verify(token, fixture.keys, clientId, nonce, now)

    private fun rejected(block: () -> Unit) {
        try { block(); fail("Unsafe protocol input accepted") } catch (_: Exception) { }
    }

    @Test fun `PKCE matches the RFC 7636 S256 example`() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
        assertNotEquals(randomSecret(), randomSecret())
    }

    @Test fun `signed identity requires issuer audience signature expiry and nonce`() {
        assertEquals("test-subject", verify(fixture.token(now)).subject)
        rejected { verify(fixture.token(now) { put("iss", "https://attacker.invalid") }) }
        rejected { verify(fixture.token(now), clientId = "other-client") }
        rejected { verify(fixture.token(now), nonce = "other-nonce") }
        rejected { verify(fixture.token(now) { put("exp", now / 1000 - 6) }) }
        rejected { verify(fixture.token(now) { put("iat", now / 1000 + 6) }) }
        rejected { verify(fixture.token(now) { put("sub", "") }) }
        rejected { verify(fixture.token(now) { put("exp", "1800000100") }) }
        rejected { verify(fixture.token(now).dropLast(5) + "AAAAA") }
        rejected { verify(fixture.token(now).replaceBefore('.', base64Url("""{"alg":"none","kid":"test-key"}""".toByteArray()))) }
    }

    @Test fun `multi audience identities require authorized party binding`() {
        rejected { verify(fixture.token(now) { put("aud", JsonArray(listOf(JsonPrimitive("registered-client"), JsonPrimitive("other")))) }) }
        assertEquals("test-subject", verify(fixture.token(now) {
            put("aud", JsonArray(listOf(JsonPrimitive("registered-client"), JsonPrimitive("other"))))
            put("azp", "registered-client")
        }).subject)
        rejected { verify(fixture.token(now) { put("azp", "other") }) }
    }

    @Test fun `discovery accepts only the OpenAI issuer and same origin endpoints`() {
        fun discovery(token: String) = buildJsonObject {
            put("issuer", ISSUER); put("authorization_endpoint", "$ISSUER/authorize")
            put("token_endpoint", token); put("jwks_uri", "$ISSUER/keys")
        }
        assertEquals("$ISSUER/token", Discovery.parse(discovery("$ISSUER/token")).token)
        for (url in listOf("http://auth.openai.com/token", "https://auth.openai.com.attacker.invalid/token", "https://user@auth.openai.com/token", "https://auth.openai.com:444/token"))
            rejected { Discovery.parse(discovery(url)) }
    }

    @Test fun `callback rejects unrelated state duplicates path and issued client substitution`() {
        assertNull(ChatGptCallback.validatedQuery("/auth/callback?state=wrong&code=test&client_id=registered-client", "state"))
        assertNull(ChatGptCallback.validatedQuery("/auth/callback?state=state&state=state", "state"))
        assertNull(ChatGptCallback.validatedQuery("https://attacker.invalid/auth/callback?state=state", "state"))
        assertNull(ChatGptCallback.validatedQuery("/auth/%63allback?state=state", "state"))
        fun query(extra: String) = requireNotNull(ChatGptCallback.validatedQuery("/auth/callback?state=state&$extra", "state"))
        assertEquals("registered-client", ChatGptCallback.code(query("code=test&client_id=registered-client"), null).clientId)
        assertEquals("registered-client", ChatGptCallback.code(query("code=test"), "registered-client").clientId)
        for (extra in listOf("code=test&client_id=dynamic_agent_client", "code=test&client_id=other-client", "code=test&code=again", "code=test&client_id=registered-client&client_id=other", "error=access_denied&code=test"))
            rejected { ChatGptCallback.code(query(extra), "registered-client") }
    }

    @Test fun `initial token permissions are authoritative and refresh may retain unchanged scopes`() {
        fun fields(scope: String? = SCOPES, type: String = "Bearer", expiry: Int = 300, refresh: Boolean = true) = buildJsonObject {
            put("access_token", "synthetic-access"); put("token_type", type); put("expires_in", expiry)
            if (refresh) put("refresh_token", "synthetic-refresh")
            scope?.let { put("scope", it) }
        }
        assertEquals(now + 300_000, TokenFields.parse(fields(), now).credentials?.expiresAt)
        assertFalse(PLAN_SCOPE in TokenFields.parse(fields("openid profile"), now).scopes)
        rejected { TokenFields.parse(fields(scope = null), now) }
        rejected { TokenFields.parse(fields(type = "mac"), now) }
        rejected { TokenFields.parse(fields(expiry = 0), now) }
        rejected { TokenFields.parse(fields(refresh = false), now) }
        assertTrue(PLAN_SCOPE in TokenFields.parse(fields(scope = null), now, SCOPES.split(' ')).scopes)
    }
    @Test fun `earliest refresh timestamp supports server numeric seconds and ISO strings`() {
        fun fields(value: JsonPrimitive) = buildJsonObject {
            put("access_token", "access"); put("refresh_token", "refresh")
            put("token_type", "Bearer"); put("expires_in", 300); put("scope", SCOPES)
            put("earliest_refresh_at", value)
        }
        val earliest = now + 200_000
        assertEquals(earliest, TokenFields.parse(fields(JsonPrimitive(earliest / 1000)), now).credentials?.earliestRefreshAtEpochMs)
        assertEquals(earliest, TokenFields.parse(fields(JsonPrimitive(java.time.Instant.ofEpochMilli(earliest).toString())), now).credentials?.earliestRefreshAtEpochMs)
        val old = Json.decodeFromString<Credentials>("""{"accessToken":"a","refreshToken":"r","expiresAt":1}""")
        assertNull(old.earliestRefreshAtEpochMs)
    }

}
