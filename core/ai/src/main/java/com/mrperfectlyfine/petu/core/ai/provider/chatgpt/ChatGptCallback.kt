package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import java.net.InetAddress
import com.mrperfectlyfine.petu.core.common.PetuInstallation
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class AuthorizationCode(val code: String, val clientId: String)

/** The authorization code stays on a device-only loopback socket, never an
 * exported Android deep link. Unrelated requests cannot consume the attempt. */
internal class ChatGptCallback(
    private val state: String,
    private val savedClientId: String?,
    private val installation: PetuInstallation,
) : AutoCloseable {
    private val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 1000 }
    val redirectUri = "http://127.0.0.1:${server.localPort}/auth/callback"

    suspend fun await(): AuthorizationCode {
        val deadline = System.nanoTime() + 300_000_000_000L
        while (System.nanoTime() < deadline) {
            currentCoroutineContext().ensureActive()
            val socket = try { server.accept() } catch (_: SocketTimeoutException) { continue }
            socket.use {
                it.soTimeout = 2000
                val input = it.getInputStream().bufferedReader(Charsets.US_ASCII)
                // Bound headers before decoding any attacker-controlled request.
                fun line(): String {
                    val value = StringBuilder()
                    while (true) {
                        val c = input.read()
                        if (c == -1 || c == 10) return value.toString().removeSuffix("\r")
                        require(value.length < 8192)
                        value.append(c.toChar())
                    }
                }
                var callback: AuthorizationCode? = null
                var failure: ChatGptException? = null
                var accepted = false
                try {
                    val request = line().split(' ')
                    val headers = mutableListOf<Pair<String, String>>()
                    var size = 0
                    while (true) {
                        val header = line()
                        if (header.isEmpty()) break
                        size += header.length
                        require(size <= 16_384 && headers.size < 64)
                        val split = header.indexOf(':')
                        require(split > 0)
                        headers += header.substring(0, split).lowercase() to header.substring(split + 1).trim()
                    }
                    val hosts = headers.filter { h -> h.first == "host" }
                    if (request.size == 3 && request[0] == "GET" && hosts.size == 1 && hosts.single().second == "127.0.0.1:${server.localPort}") {
                        val query = validatedQuery(request[1], state)
                        if (query != null) {
                            accepted = true
                            try { callback = code(query, savedClientId) } catch (e: ChatGptException) { failure = e }
                        }
                    }
                } catch (_: Exception) {
                    // Malformed HTTP is unrelated to the browser transaction.
                }
                val page = if (accepted) "<!doctype html><html lang=\"en\"><meta charset=\"utf-8\"><title>Return to Petu</title>" +
                    "<h1>Return to Petu</h1><p>Petu will finish checking your ChatGPT connection.</p>" +
                    "<a href=\"${installation.linkScheme}://settings/ai-models\">Open Petu</a><script>history.replaceState(null, '', '/auth/complete')</script></html>"
                else "Invalid sign-in request. Return to the browser tab that started sign-in."
                val bytes = page.toByteArray(Charsets.UTF_8)
                try {
                    val status = if (accepted) "200 OK" else "400 Bad Request"
                    val scriptHash = java.util.Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
                        .digest("history.replaceState(null, '', '/auth/complete')".toByteArray(Charsets.UTF_8)))
                    val response = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                        "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
                        "Content-Security-Policy: default-src 'none'; script-src 'sha256-$scriptHash'; frame-ancestors 'none'; base-uri 'none'\r\nConnection: close\r\n\r\n"
                    it.getOutputStream().write(response.toByteArray(Charsets.US_ASCII))
                    it.getOutputStream().write(bytes)
                    it.getOutputStream().flush()
                } catch (_: Exception) {
                    // Closing the browser tab cannot invalidate a received callback.
                }
                failure?.let { e -> throw e }
                callback?.let { value -> return value }
            }
        }
        throw ChatGptException("ChatGPT sign-in timed out. Try again.")
    }

    override fun close() = server.close()

    companion object {
        internal fun validatedQuery(target: String, expectedState: String): Map<String, List<String>>? {
            val uri = URI(target)
            if (uri.isAbsolute || uri.rawAuthority != null || uri.rawPath != "/auth/callback" || uri.fragment != null) return null
            val query = uri.rawQuery.orEmpty().split('&').filter(String::isNotEmpty).map {
                val kv = it.split('=', limit = 2)
                URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv.getOrElse(1) { "" }, "UTF-8")
            }.groupBy({ it.first }, { it.second })
            val actual = query["state"]?.singleOrNull() ?: return null
            return query.takeIf { MessageDigest.isEqual(actual.toByteArray(), expectedState.toByteArray()) }
        }

        internal fun code(query: Map<String, List<String>>, savedClientId: String?): AuthorizationCode {
            if (query.containsKey("error")) throw ChatGptException("ChatGPT sign-in was declined or cancelled. Try again when ready.")
            val code = query["code"]?.singleOrNull()?.takeIf(String::isNotBlank)
            val returned = query["client_id"]
            val clientId = returned?.singleOrNull() ?: savedClientId.takeIf { returned == null }
            if (code == null || code.length > 8192 || clientId == null || !clientId.matches(Regex("[a-zA-Z0-9_-]{1,200}")) ||
                clientId == "dynamic_agent_client" || (savedClientId != null && clientId != savedClientId))
                throw ChatGptException("ChatGPT did not complete app registration. Please sign in again.")
            return AuthorizationCode(code, clientId)
        }
    }
}
