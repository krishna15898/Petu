package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.app.Activity
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthConsentResultTest {
    @Test fun aNonOkResultContainingAnSdkFailureMustNotBeSilentlyDiscarded() {
        val client = mock<AuthorizationClient>()
        val data = Intent("synthetic.authorization.error")
        whenever(client.getAuthorizationResultFromIntent(data))
            .thenThrow(ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR, "private-grant-details")))
        val error = runCatching { googleHealthConsentResult(Activity.RESULT_CANCELED, data, client) }.exceptionOrNull()
        assertTrue("Google's configuration error must reach the safe error presentation", error is ApiException)
        assertEquals(CommonStatusCodes.DEVELOPER_ERROR, (error as ApiException).statusCode)
        assertFalse(GoogleHealthAuthorizationFailure.from(error).message.contains("private-grant-details"))
    }

    @Test fun explicitCancellationDoesNotConnectOrReportAnError() {
        val client = mock<AuthorizationClient>()
        assertNull(googleHealthConsentResult(Activity.RESULT_CANCELED, null, client))
        verifyNoInteractions(client)
        val data = Intent("synthetic.authorization.cancel")
        whenever(client.getAuthorizationResultFromIntent(data))
            .thenThrow(ApiException(Status(CommonStatusCodes.CANCELED)))
        assertNull(googleHealthConsentResult(Activity.RESULT_CANCELED, data, client))
    }

    @Test fun onlySuccessfulActivityResultsCanProduceAConnection() {
        val client = mock<AuthorizationClient>()
        val data = Intent("synthetic.authorization.success")
        val authorization = mock<AuthorizationResult>()
        whenever(client.getAuthorizationResultFromIntent(data)).thenReturn(authorization)
        assertSame(authorization, googleHealthConsentResult(Activity.RESULT_OK, data, client))
        assertNull(googleHealthConsentResult(Activity.RESULT_CANCELED, data, client))
    }

    @Test fun aSuccessWithoutAuthorizationDataIsAnErrorRatherThanASilentClose() {
        val client = mock<AuthorizationClient>()
        assertTrue(runCatching { googleHealthConsentResult(Activity.RESULT_OK, null, client) }.isFailure)
        verifyNoInteractions(client)
    }
}
