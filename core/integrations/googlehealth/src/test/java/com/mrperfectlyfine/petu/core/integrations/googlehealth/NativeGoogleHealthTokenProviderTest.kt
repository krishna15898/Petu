package com.mrperfectlyfine.petu.core.integrations.googlehealth

import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NativeGoogleHealthTokenProviderTest {
    @Test fun silentRenewalPinsTheSelectedAccountAndRequiresBothScopes() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val client = mock<AuthorizationClient>()
        val result = mock<AuthorizationResult>()
        whenever(result.grantedScopes).thenReturn(GoogleHealthConfig.SCOPES.toList())
        whenever(result.accessToken).thenReturn("synthetic-access")
        whenever(client.authorize(any())).thenReturn(Tasks.forResult(result))
        mockStatic(Identity::class.java).use { identity ->
            identity.`when`<AuthorizationClient> { Identity.getAuthorizationClient(context) }.thenReturn(client)
            assertEquals("synthetic-access", NativeGoogleHealthTokenProvider(context).token("chosen@example.test"))
            val request = argumentCaptor<AuthorizationRequest>()
            verify(client).authorize(request.capture())
            assertEquals("chosen@example.test", request.firstValue.account?.name)
            assertEquals(GoogleHealthConfig.SCOPES, request.firstValue.requestedScopes.map { it.scopeUri }.toSet())
        }
    }

    @Test fun backgroundRenewalNeverLaunchesConsentOrUsesPartialAuthorization() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val client = mock<AuthorizationClient>()
        mockStatic(Identity::class.java).use { identity ->
            identity.`when`<AuthorizationClient> { Identity.getAuthorizationClient(context) }.thenReturn(client)
            for ((resolution, scopes) in listOf(true to GoogleHealthConfig.SCOPES.toList(), false to listOf(GoogleHealthConfig.NUTRITION_WRITE))) {
                val result = mock<AuthorizationResult>()
                whenever(result.hasResolution()).thenReturn(resolution)
                whenever(result.grantedScopes).thenReturn(scopes)
                whenever(result.accessToken).thenReturn("synthetic-access")
                whenever(client.authorize(any())).thenReturn(Tasks.forResult(result))
                try { NativeGoogleHealthTokenProvider(context).token("chosen@example.test"); fail("Reconnect must be required") }
                catch (_: HealthReconnectRequired) { }
                verify(result, never()).pendingIntent
            }
        }
    }

    @Test fun aHungGoogleServicesTaskFailsWithinTheBoundWithoutCreatingAnotherAuthorization() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val client = mock<AuthorizationClient>()
        whenever(client.authorize(any())).thenReturn(TaskCompletionSource<AuthorizationResult>().task)
        mockStatic(Identity::class.java).use { identity ->
            identity.`when`<AuthorizationClient> { Identity.getAuthorizationClient(context) }.thenReturn(client)
            try { NativeGoogleHealthTokenProvider(context).token("chosen@example.test"); fail("Expected bounded failure") }
            catch (_: HealthReconnectRequired) { }
            assertEquals(30_000, testScheduler.currentTime)
            verify(client, times(1)).authorize(any())
        }
    }

    @Test fun rejectedTokenInvalidationIsBoundedAndDoesNotAuthorizeOrReplay() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val client = mock<AuthorizationClient>()
        whenever(client.clearToken(any())).thenReturn(TaskCompletionSource<Void>().task)
        mockStatic(Identity::class.java).use { identity ->
            identity.`when`<AuthorizationClient> { Identity.getAuthorizationClient(context) }.thenReturn(client)
            NativeGoogleHealthTokenProvider(context).invalidate("synthetic-rejected-token")
            assertEquals(10_000, testScheduler.currentTime)
            val request = argumentCaptor<ClearTokenRequest>()
            verify(client).clearToken(request.capture())
            assertEquals("synthetic-rejected-token", request.firstValue.token)
            verify(client, never()).authorize(any())
        }
    }
}
