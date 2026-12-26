package com.mrperfectlyfine.petu

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import com.mrperfectlyfine.petu.core.common.petuInstallation
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    @Test fun incomingLinkNormalizesEditionAndForwardsOnlyItsUrl() {
        val incoming = Intent(Intent.ACTION_VIEW, Uri.parse("petu-preview://finance/transaction?txnId=7"))
            .putExtra("caller_metadata", "synthetic")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val normalized = requireNotNull(incoming.asPetuDeepLink("petu-preview"))
        assertEquals(Intent.ACTION_VIEW, normalized.action)
        assertEquals("petu://finance/transaction?txnId=7", normalized.dataString)
        assertEquals(0, normalized.flags)
        assertNull(normalized.extras)
    }

    @Test fun externalMealLinksOnlyOpenOneStoredRecord() {
        fun normalize(path: String) = Intent(Intent.ACTION_VIEW, Uri.parse("petu-preview://NuTrItIoN/meal?$path"))
            .asPetuDeepLink("petu-preview")?.dataString

        assertEquals("petu://nutrition/meal?mealId=17", normalize("mealId=17"))
        assertEquals("petu://nutrition/meal?savedMealId=2", normalize("savedMealId=2"))
        listOf(
            "imageUri=synthetic", "textResultJson=synthetic", "mealId=2&imageUri=synthetic",
            "mealId=2&mealId=3", "mealId=0", "mealId=-1", "mealId=9223372036854775808",
            "mealId=2#fragment", "savedMealId=2147483648", "mealId=2%26textResultJson%3Dsynthetic",
        ).forEach { assertNull(it, normalize(it)) }
    }

    @Test fun unsupportedIncomingLinksAreIgnored() {
        assertNull(Intent(Intent.ACTION_MAIN, Uri.parse("petu://settings/people")).asPetuDeepLink("petu"))
        assertNull(Intent(Intent.ACTION_VIEW).asPetuDeepLink("petu"))
        assertNull(Intent(Intent.ACTION_VIEW, Uri.parse("petu-preview://settings/people")).asPetuDeepLink("petu"))
        assertNull(Intent(Intent.ACTION_VIEW, Uri.parse("petu:/settings/people")).asPetuDeepLink("petu"))
    }

    private fun contextFor(id: String) = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun getPackageName() = id
    }
}
