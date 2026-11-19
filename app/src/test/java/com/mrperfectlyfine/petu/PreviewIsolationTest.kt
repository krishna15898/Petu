package com.mrperfectlyfine.petu

import android.app.Application
import android.content.ContextWrapper
import android.net.Uri
import com.mrperfectlyfine.petu.core.common.petuInstallation
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class PreviewIsolationTest {
    @Test fun notificationLinksAndSharedDestinationsAreSpecificToTheInstallation() {
        val stable = contextFor("com.mrperfectlyfine.petu")
        val preview = contextFor("com.mrperfectlyfine.petu.preview")
        val route = Uri.parse("petu://finance/transaction?txnId=7")
        val stableIntent = shadowOf(PetuDeepLinks.notificationPendingIntent(stable, route, 1)).savedIntent
        val previewIntent = shadowOf(PetuDeepLinks.notificationPendingIntent(preview, route, 1)).savedIntent

        assertEquals(stable.packageName, stableIntent.`package`)
        assertEquals(route, stableIntent.data)
        assertEquals(preview.packageName, previewIntent.`package`)
        assertEquals("petu-preview://finance/transaction?txnId=7", previewIntent.dataString)
        assertEquals("petu_auto_backup", stable.petuInstallation.backupFileStem)
        assertNotEquals(stable.petuInstallation.backupFileStem, preview.petuInstallation.backupFileStem)
        assertEquals("_petu-split3._tcp.", stable.petuInstallation.nearbyServiceType)
        assertNotEquals(stable.petuInstallation.nearbyServiceType, preview.petuInstallation.nearbyServiceType)
    }

    private fun contextFor(id: String) = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun getPackageName() = id
    }
}
