package com.mrperfectlyfine.petu.core.integrations.googlehealth

import com.mrperfectlyfine.petu.core.integrations.googlehealth.di.GoogleHealthProvidesModule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthDisabledDebugTest {
    @Test fun disabledBindingNeverConstructsTheCredentialOrHttpRepository() = runTest {
        assertFalse(GoogleHealthConfig.ENABLED)
        val repository = GoogleHealthProvidesModule.provideRepository(dagger.Lazy {
            error("Disabled Debug must not initialize Google credentials or HTTP")
        })
        assertTrue(repository.isSyncDisabled)
        assertFalse(repository.observeLinked().first())
        assertNull(repository.observeUserId().first())
        assertNull(repository.getAccessToken())
        assertTrue(repository.connect("synthetic@example.test", "synthetic", GoogleHealthConfig.SCOPES).isFailure)
        assertTrue(repository.logFood(GoogleHealthFoodLogEntry("Synthetic meal", 0, emptyList())).isFailure)
        assertTrue(repository.deleteFoodLog("users/synthetic/dataTypes/nutrition-log/dataPoints/1").isFailure)
        repository.disconnect()
    }

    @Test fun connectionLauncherCannotOpenGoogleAuthorization() {
        val context = RuntimeEnvironment.getApplication()
        GoogleHealthConnectLauncher().launch(context)
        assertNull(shadowOf(context).nextStartedActivity)
    }
}
