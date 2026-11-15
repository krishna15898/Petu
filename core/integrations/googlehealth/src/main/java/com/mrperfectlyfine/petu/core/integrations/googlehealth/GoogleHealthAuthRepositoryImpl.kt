package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.content.SharedPreferences
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

class GoogleHealthAuthRepositoryImpl @Inject constructor(
    @GoogleHealthClient private val httpClient: HttpClient,
    @GoogleHealthCredentials private val credentials: dagger.Lazy<SharedPreferences>,
    private val tokens: GoogleHealthTokenProvider,
) : GoogleHealthAuthRepository {
    constructor(httpClient: HttpClient, prefs: SharedPreferences, tokens: GoogleHealthTokenProvider) :
        this(httpClient, dagger.Lazy { prefs }, tokens)

    private val prefs: SharedPreferences get() = credentials.get()
    private val lock = Mutex()
    private val connectionChanges = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 1).apply { tryEmit(Unit) }
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun connect(accountName: String, accessToken: String, grantedScopes: Set<String>): Result<Unit> =
        safeResult {
            require(accountName.isNotBlank() && accessToken.isNotBlank()) { "Google didn't return a complete authorization." }
            if (!grantedScopes.containsAll(GoogleHealthConfig.SCOPES))
                throw GoogleHealthException("Allow nutrition access to connect Google Health.")
            lock.withLock {
                val response = httpClient.get("${GoogleHealthConfig.API_URL}/users/me/identity") { bearerAuth(accessToken) }
                requireSuccess(response, accessToken)
                val identity = parseObject(response)
                val user = identity.string("healthUserId")
                if (user == null || !Regex("[A-Za-z0-9-]{1,63}").matches(user) || user == "me")
                    throw GoogleHealthException("Google Health couldn't verify this account. Connect again.")
                // No authorization code, access token or refresh token is persisted by Petu.
                val previousAccount = prefs.getString(ACCOUNT, null)
                val previousUser = prefs.getString(USER, null)
                if (!prefs.edit().putString(ACCOUNT, accountName).putString(USER, user).commit()) {
                    // SharedPreferences changes memory before commit returns false. Restore the
                    // original binding so a failed connection cannot silently switch accounts.
                    prefs.edit().putString(ACCOUNT, previousAccount).putString(USER, previousUser).commit()
                    throw GoogleHealthException("Couldn't save the Google Health connection. Try again.")
                }
                connectionChanges.tryEmit(Unit)
            }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeUserId() = connectionChanges.flatMapLatest { callbackFlow {
        fun user() = if (prefs.getString(ACCOUNT, null).isNullOrBlank()) null else prefs.getString(USER, null)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == ACCOUNT || key == USER) trySend(user())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(user())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.catch { emit(null) } }.distinctUntilChanged().flowOn(Dispatchers.IO)

    override fun observeLinked() = observeUserId().map { !it.isNullOrBlank() }.distinctUntilChanged()

    override suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) { lock.withLock {
        val account = prefs.getString(ACCOUNT, null) ?: return@withLock null
        try { tokens.token(account) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    } }

    override suspend fun disconnect(): Unit = withContext(Dispatchers.IO) {
        lock.withLock {
            check(prefs.edit().remove(ACCOUNT).remove(USER).commit()) { "Couldn't disconnect Google Health." }
            connectionChanges.tryEmit(Unit)
        }
    }

    override suspend fun logFood(entry: GoogleHealthFoodLogEntry): Result<String> = safeResult {
        val body = try { entry.toDataPoint() } catch (_: IllegalArgumentException) {
            throw GoogleHealthException("Check this meal's nutrient amounts and units before syncing to Google Health.")
        }
        val session = session()
        if (entry.expectedUserId != null && entry.expectedUserId != session.user)
            throw GoogleHealthException("The Google Health account changed. Review this meal before syncing again.")
        var submitted = false
        try {
            submitted = true
            val response = httpClient.post("${GoogleHealthConfig.API_URL}/users/${session.user}/dataTypes/nutrition-log/dataPoints") {
                bearerAuth(session.token)
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            // A server error can occur after committing a write. Do not blindly create another log.
            if (response.status.value >= 500) throw HealthWriteUnconfirmed()
            requireSuccess(response, session.token)
            val operation = try { parseObject(response) } catch (_: Exception) { throw HealthWriteUnconfirmed() }
            val result = completed(operation, session.token)
            val name = result.string("name") ?: throw HealthWriteUnconfirmed(operation.string("name"))
            if (runCatching { HealthFoodResource.owner(name) }.getOrNull() != session.user)
                throw HealthWriteUnconfirmed(operation.string("name"))
            name
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (known: GoogleHealthException) { throw known }
        catch (_: Exception) {
            if (submitted) throw HealthWriteUnconfirmed()
            throw HealthReconnectRequired()
        }
    }

    override suspend fun deleteFoodLog(foodLogName: String): Result<Unit> = safeResult {
        val owner = HealthFoodResource.owner(foodLogName)
        val session = session()
        if (owner != session.user) throw GoogleHealthException("This meal belongs to another Google Health account. Reconnect the original account.")
        val response = httpClient.post("${GoogleHealthConfig.API_URL}/users/$owner/dataTypes/nutrition-log/dataPoints:batchDelete") {
            bearerAuth(session.token)
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { putJsonArray("names") { add(foodLogName) } }.toString())
        }
        if (response.status == HttpStatusCode.NotFound) return@safeResult Unit
        requireSuccess(response, session.token)
        // Deletion is idempotent, but keep its handle until Google confirms completion.
        completed(parseObject(response), session.token, allowMissing = true)
        Unit
    }

    private data class Session(val user: String, val token: String)
    private suspend fun session(): Session = lock.withLock {
        val account = prefs.getString(ACCOUNT, null) ?: throw HealthReconnectRequired()
        val user = prefs.getString(USER, null) ?: throw HealthReconnectRequired()
        val token = try { tokens.token(account) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { throw HealthReconnectRequired() }
        if (token.isBlank()) throw HealthReconnectRequired()
        Session(user, token)
    }

    private suspend fun completed(operation: JsonObject, accessToken: String, allowMissing: Boolean = false): JsonObject {
        if ((operation["done"] as? JsonPrimitive)?.booleanOrNull != true)
            throw HealthWriteUnconfirmed(operation.string("name"))
        (operation["error"] as? JsonObject)?.let {
            val code = (it["code"] as? JsonPrimitive)?.intOrNull
            if (allowMissing && code == 5) return buildJsonObject { }
            if (code == null || code !in 1..16 || code == 13 || code == 14)
                throw HealthWriteUnconfirmed(operation.string("name"))
            throw when (code) {
                7 -> GoogleHealthException("Google Health denied nutrition access. Check your permissions in Settings.")
                16 -> { invalidate(accessToken); HealthReconnectRequired() }
                else -> GoogleHealthException("Google Health couldn't complete the change. Your meal remains saved in Petu.")
            }
        }
        return operation["response"] as? JsonObject ?: throw HealthWriteUnconfirmed(operation.string("name"))
    }

    private suspend fun requireSuccess(response: HttpResponse, accessToken: String) {
        if (response.status.isSuccess()) return
        // Never expose Google's raw messages, which may contain account details or request data.
        val reason = try {
            ((parseObject(response)["error"] as? JsonObject)?.get("details") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.string("reason") }.orEmpty()
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { emptyList() }
        val category = listOf("ACCOUNT_NOT_LINKED", "SERVICE_DISABLED", "ACCESS_NOT_CONFIGURED")
            .firstOrNull { it in reason } ?: "OTHER"
        // Only a numeric status and a fixed allowlisted category: no tokens, URLs or provider messages.
        PetuDiagnostics.status("google_health.api", "http_error.$category", response.status.value)
        throw when {
            "ACCOUNT_NOT_LINKED" in reason -> GoogleHealthException("Link this Google account in the Google Health app, then connect again in Petu.")
            "SERVICE_DISABLED" in reason || "ACCESS_NOT_CONFIGURED" in reason -> GoogleHealthException("Google Health isn't enabled for this Petu build. Contact support.")
            response.status == HttpStatusCode.Unauthorized -> { invalidate(accessToken); HealthReconnectRequired() }
            response.status == HttpStatusCode.Forbidden -> GoogleHealthException("Google Health denied access. Check nutrition permissions and this app's access in your Google account.")
            response.status == HttpStatusCode.TooManyRequests -> GoogleHealthException("Google Health is limiting requests. Try again later.")
            response.status.value >= 500 -> GoogleHealthException("Google Health is temporarily unavailable. Try again later.")
            else -> GoogleHealthException("Google Health couldn't accept the change. Your meal remains saved in Petu.")
        }
    }

    private suspend fun invalidate(accessToken: String) {
        try { tokens.invalidate(accessToken) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* Keep the original safe auth failure; never replay the request. */ }
    }

    private suspend fun parseObject(response: HttpResponse) = json.parseToJsonElement(response.bodyAsText()).jsonObject
    private fun JsonObject.string(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull
    private suspend fun <T> safeResult(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) { try { Result.success(block()) }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (known: GoogleHealthException) { Result.failure(known) }
    catch (_: Exception) { Result.failure(GoogleHealthException("Couldn't connect to Google Health. Check your connection and try again.")) } }

    companion object {
        internal const val ACCOUNT = "google_account"
        internal const val USER = "health_user_id"
    }
}
