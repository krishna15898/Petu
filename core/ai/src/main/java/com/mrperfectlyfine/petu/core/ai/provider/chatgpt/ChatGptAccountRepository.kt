package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mrperfectlyfine.petu.core.common.petuInstallation

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.security.KeyVault
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

data class ChatGptAccountState(
    val connected: Boolean = false,
    val label: String? = null,
    val planAllowed: Boolean = false,
    val busy: Boolean = false,
    val models: List<ModelInfo> = emptyList(),
    val message: String? = null,
)

internal data class AccountLease(val token: String, val generation: Long)

/** All account I/O stays on this device. UI/backup never receives tokens. A
 * single mutex serializes renewable grants; rotated tokens are checkpointed
 * before signing-key retrieval so temporary outages do not lose the session. */
@Singleton
class ChatGptAccountRepository @Inject constructor(
    private val keyVault: KeyVault,
    @param:ChatGptHttpClient private val client: HttpClient,
    @param:ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    @Volatile private var generation = 0L
    private var account: StoredAccount? = null
    private val mutableState = MutableStateFlow(ChatGptAccountState())
    val state = mutableState.asStateFlow()

    init {
        try { read(); publish() } catch (_: Exception) {
            mutableState.value = ChatGptAccountState(message = "Secure ChatGPT storage is unavailable. Try again after unlocking this device.")
        }
    }

    private fun read(): StoredAccount {
        account?.let { return it }
        val value = keyVault.forSensitiveNamespace(NAMESPACE).getString("account", null)
        return (value?.let { json.decodeFromString<StoredAccount>(it) }
            ?: StoredAccount("urn:uuid:${UUID.randomUUID()}"))
            .let { stored -> if (stored.session == null) stored.copy(clientId = null) else stored }
            .also { account = it }
    }

    private fun save(value: StoredAccount) {
        if (!keyVault.forSensitiveNamespace(NAMESPACE).edit().putString("account", json.encodeToString(StoredAccount.serializer(), value)).commit())
            throw ChatGptException("ChatGPT credentials could not be saved securely. Try again.")
        account = value
    }

    private fun publish(message: String? = null, clearModels: Boolean = false) {
        val session = account?.session
        val allowed = session?.let { PLAN_SCOPE in it.scopes && "resource.invoke" in it.scopes && it.backgroundConsent && (it.credentials != null || it.pending != null) } == true
        mutableState.value = mutableState.value.copy(
            connected = session != null,
            label = session?.email ?: session?.name,
            planAllowed = allowed,
            models = if (!allowed || clearModels) emptyList() else mutableState.value.models,
            message = message,
        )
    }

    suspend fun signIn(backgroundConsent: Boolean, openBrowser: suspend (String) -> Unit): AppResult<Unit> = safely {
        require(backgroundConsent)
        withContext(Dispatchers.IO) {
            mutex.withLock {
                mutableState.value = mutableState.value.copy(busy = true, message = null)
                try {
                    val previous = read()
                    save(previous) // Stable device host ID before browser registration.
                    val config = discovery()
                    val state = randomSecret()
                    val nonce = randomSecret()
                    val verifier = randomSecret()
                    ChatGptCallback(state, previous.clientId, context.petuInstallation).use { callback ->
                        val url = URLBuilder(config.authorization).apply {
                            parameters.append("client_id", previous.clientId ?: "dynamic_agent_client")
                            parameters.append("response_type", "code")
                            parameters.append("redirect_uri", callback.redirectUri)
                            parameters.append("scope", SCOPES)
                            parameters.append("resource", RESOURCE)
                            parameters.append("state", state)
                            parameters.append("nonce", nonce)
                            parameters.append("code_challenge_method", "S256")
                            parameters.append("code_challenge", challenge(verifier))
                            parameters.append("ext_agent_host_id", previous.hostId)
                            if (previous.session != null && (!previous.session.backgroundConsent ||
                                PLAN_SCOPE !in previous.session.scopes || "resource.invoke" !in previous.session.scopes))
                                parameters.append("prompt", "consent")
                            if (previous.clientId == null) parameters.append("agent_name_hint", "Petu")
                            previous.session?.email?.let { parameters.append("login_hint", it) }
                        }.buildString()
                        openBrowser(url)
                        val result = callback.await()
                        save(previous.copy(clientId = result.clientId))
                        val body = tokenRequest(config, listOf(
                            "grant_type" to "authorization_code", "client_id" to result.clientId,
                            "code" to result.code, "code_verifier" to verifier,
                            "redirect_uri" to callback.redirectUri, "resource" to RESOURCE,
                        ))
                        val identity = identity(requireNotNull(body.string("id_token")), result.clientId, nonce, System.currentTimeMillis(), config)
                        if (previous.session != null && previous.session.subject != identity.subject)
                            throw ChatGptException("This is a different ChatGPT account. Sign out in Petu before connecting another account.")
                        val tokens = TokenFields.parse(body, System.currentTimeMillis())
                        currentCoroutineContext().ensureActive()
                        save(read().copy(session = AccountSession(identity.subject, identity.name, identity.email, tokens.credentials, tokens.scopes, backgroundConsent)))
                        generation++
                        publish(clearModels = true)
                    }
                } finally {
                    mutableState.value = mutableState.value.copy(busy = false)
                }
            }
        }
        if (state.value.planAllowed) refreshModelsOrThrow()
        else publish("Signed in. ChatGPT plan access is disabled for this connection.")
    }

    suspend fun refreshModels(): AppResult<Unit> = safely { refreshModelsOrThrow() }

    private suspend fun refreshModelsOrThrow() {
        val lease = access()
        val response = client.get("$RESOURCE/models") {
            bearerAuth(lease.token)
            accept(ContentType.Application.Json)
        }
        if (response.status.value !in 200..299) throw remoteError(response)
        val body = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val entries = body["models"] as? JsonArray
            ?: throw ChatGptException("ChatGPT returned an unexpected model list. Refresh models to try again.")
        val models = entries.mapNotNull { element ->
            val model = element as? JsonObject ?: return@mapNotNull null
            if (model.string("visibility") != "list") return@mapNotNull null
            val slug = model.string("slug")
            val name = model.string("display_name")
            if (slug.isNullOrBlank() || name.isNullOrBlank() || name.length > 200)
                throw ChatGptException("ChatGPT returned an incomplete model list. Try again.")
            ModelCatalog.chatGptModel(ModelCatalog.CHATGPT_PREFIX + slug, name)
                ?: throw ChatGptException("ChatGPT returned an invalid model list. Try again.")
        }.distinctBy { it.id }
        mutex.withLock {
            requireCurrent(lease)
            publish(if (models.isEmpty()) "This account has no eligible AI models. Check your plan in ChatGPT." else null)
            mutableState.value = mutableState.value.copy(models = models)
        }
    }

    internal suspend fun access(): AccountLease = withContext(Dispatchers.IO) {
        mutex.withLock {
            var stored = read()
            var session = stored.session ?: throw ChatGptException("Sign in with ChatGPT in AI Model Settings to use this model.", 401)
            if (!session.backgroundConsent || PLAN_SCOPE !in session.scopes || "resource.invoke" !in session.scopes)
                throw ChatGptException("Your account has not granted ChatGPT plan access. Reconnect or check your plan in ChatGPT.", 403)
            if (session.credentials == null && session.pending == null)
                throw ChatGptException("Your ChatGPT connection expired or was revoked. Reconnect in AI Model Settings.", 401)
            currentCoroutineContext().ensureActive()
            try {
                withContext(kotlinx.coroutines.NonCancellable) {
                    kotlinx.coroutines.withTimeout(60_000) {
                        var renewals = 0
                        while (session.pending != null || ((session.credentials?.expiresAt ?: 0) <= System.currentTimeMillis() + (if (renewals == 0) 60_000 else 0) &&
                            (session.credentials?.earliestRefreshAtEpochMs ?: 0) <= System.currentTimeMillis())) {
                            // A long key-service outage may outlast the checkpoint's access
                            // token. Verify it first, then renew once with its rotated grant.
                            if (renewals++ >= 2) throw ChatGptException("ChatGPT could not renew the connection in time. Please retry.", 503)
                            val config = discovery()
                            var pending = session.pending
                            if (pending == null) {
                                val refresh = session.credentials?.refreshToken
                                    ?: throw ChatGptException("Your ChatGPT connection expired. Reconnect in AI Model Settings.", 401)
                                val body = tokenRequest(config, listOf("grant_type" to "refresh_token", "client_id" to requireNotNull(stored.clientId), "refresh_token" to refresh, "resource" to RESOURCE))
                                val fields = TokenFields.parse(body, System.currentTimeMillis(), session.scopes)
                                val idToken = body.string("id_token")
                                if (body.containsKey("id_token") && idToken.isNullOrBlank()) throw ChatGptException("ChatGPT returned an invalid account identity. Reconnect.", 401)
                                if (idToken != null) {
                                    pending = PendingRefresh(requireNotNull(fields.credentials), fields.scopes, idToken, System.currentTimeMillis())
                                    session = session.copy(pending = pending)
                                    save(stored.copy(session = session))
                                } else {
                                    session = session.copy(credentials = fields.credentials, scopes = fields.scopes)
                                }
                            }
                            if (pending != null) {
                                val verified = identity(pending.idToken, requireNotNull(stored.clientId), null, pending.receivedAt, config)
                                if (verified.subject != session.subject) throw ChatGptException("ChatGPT returned a different account. Reconnect to the original account.", 401)
                                session = session.copy(credentials = pending.credentials, scopes = pending.scopes, name = verified.name, email = verified.email, pending = null)
                            }
                            stored = stored.copy(session = session)
                            save(stored)
                            publish()
                        }
                    }
                }
            } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                throw ChatGptException("ChatGPT renewal timed out. Please try again.", 408)
            }
            currentCoroutineContext().ensureActive()
            if ((session.credentials?.expiresAt ?: 0) <= System.currentTimeMillis())
                throw ChatGptException("ChatGPT cannot renew this connection yet. Please try again later.", 408)
            if (PLAN_SCOPE !in session.scopes || "resource.invoke" !in session.scopes)
                throw ChatGptException("ChatGPT plan access is no longer granted. Reconnect or check your plan.", 403)
            AccountLease(session.credentials?.accessToken ?: throw ChatGptException("Reconnect your ChatGPT account.", 401), generation)
        }
    }

    internal fun requireCurrent(lease: AccountLease) {
        if (lease.generation != generation) throw ChatGptException("The ChatGPT account changed. Please retry the analysis.", 401)
    }

    suspend fun disconnect(): AppResult<Unit> = safely {
        val previous = withContext(Dispatchers.IO) {
            mutex.withLock {
                val value = read()
                save(value.copy(session = null, clientId = null))
                generation++
                publish(clearModels = true)
                value
            }
        }
        val token = previous.session?.pending?.credentials?.refreshToken ?: previous.session?.credentials?.refreshToken
        if (previous.session != null) {
            try {
                val endpoint = discovery().revocation ?: throw IllegalStateException()
                if (token == null) throw IllegalStateException()
                val response = client.post(endpoint) {
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(listOf("token" to token, "token_type_hint" to "refresh_token", "client_id" to requireNotNull(previous.clientId)).formUrlEncode())
                }
                if (response.status.value != 200) throw IllegalStateException()
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                throw ChatGptException("Signed out on this device. Remote disconnection could not be confirmed; remove Petu in ChatGPT Settings.")
            }
        }
    }

    private suspend fun discovery(): Discovery {
        try {
            val response = client.get("$ISSUER/.well-known/openid-configuration")
            if (response.status.value != 200) throw IdentityUnavailable()
            return Discovery.parse(json.parseToJsonElement(response.bodyAsText()).jsonObject)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { throw IdentityUnavailable() }
    }

    private suspend fun identity(token: String, clientId: String, nonce: String?, now: Long, config: Discovery): Identity {
        val keys = try {
            val response = client.get(config.keys)
            if (response.status.value != 200) throw IdentityUnavailable()
            json.parseToJsonElement(response.bodyAsText()).jsonObject
        } catch (e: CancellationException) { throw e } catch (_: Exception) { throw IdentityUnavailable() }
        try { return ChatGptIdentity.verify(token, keys, clientId, nonce, now) }
        catch (e: IdentityUnavailable) { throw e }
        catch (_: Exception) { throw ChatGptException("The ChatGPT account identity could not be verified. Reconnect in AI Model Settings.", 401) }
    }

    private suspend fun tokenRequest(config: Discovery, fields: List<Pair<String, String>>): JsonObject {
        val response = client.post(config.token) {
            contentType(ContentType.Application.FormUrlEncoded)
            accept(ContentType.Application.Json)
            setBody(fields.formUrlEncode())
        }
        val body = try { json.parseToJsonElement(response.bodyAsText()).jsonObject }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { throw remoteError(response.status.value) }
        if (response.status.value !in 200..299) {
            // Expired/revoked refresh grants commonly return OAuth HTTP 400,
            // unlike inference's 401. Never tell the user to retry that grant.
            val error = body.string("error") ?: (body["error"] as? JsonObject)?.string("code")
            if (error == "invalid_client") {
                // The issuer rejected this public registration. Retain device
                // host/verified subject, but require a new consented registration.
                val stored = read()
                save(stored.copy(clientId = null, session = stored.session?.copy(
                    credentials = null, pending = null, scopes = emptyList(), backgroundConsent = false,
                )))
                generation++
                publish(clearModels = true)
            }
            val refreshing = fields.any { it.first == "grant_type" && it.second == "refresh_token" }
            if (error == "invalid_grant" && !refreshing)
                throw ChatGptException("This sign-in attempt expired or was rejected. Try connecting again; your previous connection is preserved.")
            if (error == "invalid_grant" && refreshing) {
                val stored = read()
                save(stored.copy(session = stored.session?.copy(credentials = null, pending = null)))
                generation++
                publish(clearModels = true)
            }
            if (error == "invalid_grant" || error == "invalid_client")
                throw ChatGptException("Your ChatGPT connection expired or was revoked. Reconnect in AI Model Settings.", 401)
            throw remoteError(response.status.value, error)
        }
        return body
    }

    private suspend fun safely(block: suspend () -> Unit): AppResult<Unit> = try {
        block()
        AppResult.Success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        val error = safeError(e)
        mutableState.value = mutableState.value.copy(message = (error as? AppError.Llm.AccountAccess)?.message)
        AppResult.Failure(error)
    }

    companion object {
        private const val NAMESPACE = "chatgpt_account"
        const val USAGE_URL = "https://chatgpt.com/settings/usage"

        internal suspend fun remoteError(response: io.ktor.client.statement.HttpResponse): ChatGptException {
            val code = try {
                val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
                body.string("error") ?: (body["error"] as? JsonObject)?.string("code")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { null }
            return remoteError(response.status.value, code)
        }

        internal fun remoteError(status: Int, code: String? = null): ChatGptException {
            if (code == "subscription_sharing_usage_limit_exceeded") return ChatGptException(
                "Your ChatGPT plan limit has been reached. Manage usage in AI Model Settings or try again later.",
                429, retryable = false,
            )
            return ChatGptException(when (status) {
            401 -> "Your ChatGPT connection expired or was revoked. Reconnect in AI Model Settings."
            403 -> "This account cannot use the selected ChatGPT model. Check your plan or reconnect."
            402 -> "Your ChatGPT plan limit has been reached. Manage usage in AI Model Settings or try again later."
            429 -> if (code == "subscription_sharing_usage_limit_exceeded")
                "Your ChatGPT plan limit has been reached. Manage usage in AI Model Settings or try again later."
                else "ChatGPT is receiving too many requests. Please try again later."
            else -> "ChatGPT could not complete the request. Please try again."
        }, status, retryable = status >= 500 || status == 408 ||
            (status == 429 && code != "subscription_sharing_usage_limit_exceeded"))
        }

        internal fun safeError(error: Exception): AppError = when (error) {
            is ChatGptException -> AppError.Llm.AccountAccess(error.safeMessage, retryable = error.retryable)
            is IdentityUnavailable -> AppError.Llm.AccountAccess("ChatGPT identity verification is temporarily unavailable. Your connection is preserved; try again shortly.", retryable = true)
            else -> AppError.Llm.AccountAccess("ChatGPT could not connect securely. Check your connection and try again.", retryable = true)
        }
    }
}
