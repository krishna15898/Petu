package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import java.util.UUID
import org.robolectric.RuntimeEnvironment

internal fun healthName(id: String = "one", user: String = "test-user") = "users/$user/dataTypes/nutrition-log/dataPoints/$id"
internal class HealthFixture(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) : AutoCloseable {
    val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("health-${UUID.randomUUID()}", Context.MODE_PRIVATE)
    val client = HttpClient(MockEngine(handler))
    val accounts = mutableListOf<String>()
    val invalidated = mutableListOf<String>()
    var token = "synthetic-access"
    var tokenFailure: Exception? = null
    val repository = GoogleHealthAuthRepositoryImpl(client, prefs, object : GoogleHealthTokenProvider {
        override suspend fun token(accountName: String): String {
            accounts += accountName
            tokenFailure?.let { throw it }
            return token
        }
        override suspend fun invalidate(accessToken: String) { invalidated += accessToken }
    })
    fun linked(user: String = "test-user", account: String = "synthetic@example.test") {
        prefs.edit().putString(GoogleHealthAuthRepositoryImpl.ACCOUNT, account)
            .putString(GoogleHealthAuthRepositoryImpl.USER, user).commit()
    }
    override fun close() { client.close(); prefs.edit().clear().commit() }
}
