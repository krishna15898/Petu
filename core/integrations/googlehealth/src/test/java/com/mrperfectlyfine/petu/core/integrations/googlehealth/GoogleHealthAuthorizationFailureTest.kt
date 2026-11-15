package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.content.ActivityNotFoundException
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthAuthorizationFailureTest {
    @Test fun oauthConfigurationFailureIsNotMisreportedAsMissingPlayServices() {
        val result = GoogleHealthAuthorizationFailure.from(
            ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR, "private-account-and-token-details")),
        )
        assertTrue(result.message.contains("isn't configured"))
        assertFalse(result.message.contains("Check Google Play services"))
        assertFalse(result.message.contains("private-account"))
        assertTrue(result.message.contains("GH_AUTH_10"))
    }

    @Test fun networkTimeoutAndMissingServicesGiveDifferentRecoveryActions() {
        val network = GoogleHealthAuthorizationFailure.from(ApiException(Status(CommonStatusCodes.NETWORK_ERROR)))
        val timeout = GoogleHealthAuthorizationFailure.from(ApiException(Status(CommonStatusCodes.TIMEOUT)))
        val missing = GoogleHealthAuthorizationFailure.from(ActivityNotFoundException("private-details"))
        assertTrue(network.message.contains("internet connection"))
        assertTrue(timeout.message.contains("timed out"))
        assertTrue(missing.message.contains("Install or update"))
        assertEquals(3, setOf(network.code, timeout.code, missing.code).size)
        assertFalse(missing.message.contains("private-details"))
    }

    @Test fun unknownSdkErrorsRetainOnlyTheirNumericStatus() {
        val sdk = GoogleHealthAuthorizationFailure.from(ApiException(Status(123456, "secret-grant")))
        val unknown = GoogleHealthAuthorizationFailure.from(IllegalStateException("secret-account"))
        assertEquals("GH_AUTH_123456", sdk.code)
        assertFalse(sdk.message.contains("secret-grant"))
        assertFalse(unknown.message.contains("secret-account"))
        assertEquals("GH_AUTH_UNKNOWN", unknown.code)
    }
}
