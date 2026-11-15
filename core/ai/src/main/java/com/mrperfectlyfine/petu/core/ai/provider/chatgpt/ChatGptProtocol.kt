package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import java.math.BigInteger
import java.net.URI
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal const val ISSUER = "https://auth.openai.com"
internal const val RESOURCE = "https://api.openai.com/v1"
internal const val PLAN_SCOPE = "chatgpt.tokens.use.direct"
internal const val SCOPES = "openid profile email offline_access resource.invoke $PLAN_SCOPE"

internal class ChatGptException(
    val safeMessage: String, val status: Int = 400,
    val retryable: Boolean = status >= 500 || status == 408,
) : Exception(safeMessage)
internal class IdentityUnavailable : Exception()

internal fun randomSecret(): String = base64Url(ByteArray(32).also { SecureRandom().nextBytes(it) })
internal fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
internal fun challenge(verifier: String): String = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
internal fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content

internal data class Discovery(val authorization: String, val token: String, val keys: String, val revocation: String?) {
    companion object {
        fun parse(body: JsonObject): Discovery {
            require(body.string("issuer") == ISSUER) { "Invalid issuer" }
            fun endpoint(name: String): String {
                val value = requireNotNull(body.string(name))
                val uri = URI(value)
                require(uri.scheme == "https" && uri.host == "auth.openai.com" &&
                    uri.userInfo == null && (uri.port == -1 || uri.port == 443) && uri.fragment == null)
                return value
            }
            return Discovery(endpoint("authorization_endpoint"), endpoint("token_endpoint"), endpoint("jwks_uri"),
                if (body.containsKey("revocation_endpoint")) endpoint("revocation_endpoint") else null)
        }
    }
}

@Serializable
internal data class Credentials(
    val accessToken: String, val refreshToken: String?, val expiresAt: Long,
    val earliestRefreshAtEpochMs: Long? = null,
)

@Serializable
internal data class PendingRefresh(val credentials: Credentials, val scopes: List<String>, val idToken: String, val receivedAt: Long)

@Serializable
internal data class AccountSession(
    val subject: String,
    val name: String?,
    val email: String?,
    val credentials: Credentials?,
    val scopes: List<String>,
    val backgroundConsent: Boolean,
    val pending: PendingRefresh? = null,
)

@Serializable
internal data class StoredAccount(
    val hostId: String,
    val clientId: String? = null,
    val session: AccountSession? = null,
)

internal data class TokenFields(val credentials: Credentials?, val scopes: List<String>) {
    companion object {
        fun parse(body: JsonObject, now: Long, previousScopes: List<String>? = null): TokenFields {
            val scope = body.string("scope") ?: previousScopes?.joinToString(" ")
                ?: throw ChatGptException("ChatGPT did not confirm plan permissions. Sign in again.")
            val scopes = scope.split(Regex("\\s+")).filter(String::isNotBlank)
            val access = body.string("access_token")?.takeIf(String::isNotBlank)
            if (access == null) {
                if (PLAN_SCOPE in scopes || "offline_access" in scopes || previousScopes != null)
                    throw ChatGptException("ChatGPT did not return usable account credentials. Sign in again.")
                return TokenFields(null, scopes)
            }
            val seconds = (body["expires_in"] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull
            val refresh = body.string("refresh_token")?.takeIf(String::isNotBlank)
            if (body.string("token_type")?.lowercase() != "bearer" || seconds == null ||
                !seconds.isFinite() || seconds <= 0 || seconds > (Long.MAX_VALUE - now) / 1000.0 ||
                (("offline_access" in scopes || previousScopes != null) && refresh == null))
                throw ChatGptException("ChatGPT returned incomplete account credentials. Sign in again.")
            val earliest = (body["earliest_refresh_at"] as? JsonPrimitive)?.let { value ->
                if (value.isString) runCatching { java.time.Instant.parse(value.content).toEpochMilli() }.getOrNull()
                else value.doubleOrNull?.takeIf { it.isFinite() && it >= 0 && it <= Long.MAX_VALUE / 1000.0 }
                    ?.let { (it * 1000).toLong() }
            }
            return TokenFields(Credentials(access, refresh, now + (seconds * 1000).toLong(), earliest), scopes)
        }
    }
}

internal data class Identity(val subject: String, val name: String?, val email: String?)

/** OIDC verification against issuer-discovered keys only. Tokens never choose a
 * signing URL. Numeric time claims, signature, audience and nonce are all required. */
internal object ChatGptIdentity {
    fun verify(token: String, keys: JsonObject, clientId: String, nonce: String?, now: Long): Identity {
        require(token.length <= 64 * 1024)
        val parts = token.split('.')
        require(parts.size == 3)
        fun objectPart(value: String) = Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)).jsonObject
        val header = objectPart(parts[0])
        require(header.string("alg") == "RS256" && !header.containsKey("crit"))
        val kid = requireNotNull(header.string("kid"))
        val candidates = (keys["keys"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.filter {
            it.string("kid") == kid && it.string("kty") == "RSA" &&
                (it.string("use") == null || it.string("use") == "sig") &&
                (it.string("alg") == null || it.string("alg") == "RS256")
        }.orEmpty()
        if (candidates.size != 1) throw IdentityUnavailable()
        val key = candidates.single()
        val modulus = BigInteger(1, Base64.getUrlDecoder().decode(requireNotNull(key.string("n"))))
        require(modulus.bitLength() >= 2048)
        val exponent = BigInteger(1, Base64.getUrlDecoder().decode(requireNotNull(key.string("e"))))
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, exponent))
        val verifier = Signature.getInstance("SHA256withRSA")
        verifier.initVerify(publicKey)
        verifier.update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII))
        require(verifier.verify(Base64.getUrlDecoder().decode(parts[2])))
        val claims = objectPart(parts[1])
        require(claims.string("iss") == ISSUER)
        val audience = when (val aud = claims["aud"]) {
            is JsonPrimitive -> listOfNotNull(aud.takeIf { it.isString }?.content)
            is JsonArray -> aud.map { requireNotNull((it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content) }
            else -> emptyList()
        }
        require(clientId in audience)
        require((!claims.containsKey("azp") || claims.string("azp") == clientId) &&
            (audience.size <= 1 || claims.string("azp") == clientId))
        fun time(key: String): Double = requireNotNull((claims[key] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull).also { require(it.isFinite()) }
        val seconds = now / 1000.0
        require(time("exp") > seconds - 5 && time("iat") <= seconds + 5)
        if (claims.containsKey("nbf")) require(time("nbf") <= seconds + 5)
        if (nonce != null) require(claims.string("nonce") == nonce)
        val subject = requireNotNull(claims.string("sub")).also { require(it.isNotBlank()) }
        return Identity(subject, claims.string("name"), claims.string("email"))
    }
}
