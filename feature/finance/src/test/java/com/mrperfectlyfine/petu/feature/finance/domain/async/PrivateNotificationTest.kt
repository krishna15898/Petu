package com.mrperfectlyfine.petu.feature.finance.domain.async

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import com.mrperfectlyfine.petu.core.common.privatePetuNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PrivateNotificationTest {
    @Test
    fun publicVersionOmitsPrivateNotificationContents() {
        val context = RuntimeEnvironment.getApplication()
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent("petu.synthetic.OPEN").setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val sensitiveDetails = "Synthetic private transaction marker"
        val notification = privatePetuNotification(context, "analysis-test", openApp)
            .setContentTitle("Spends analysis")
            .setContentText(sensitiveDetails)
            .setStyle(Notification.BigTextStyle().bigText(sensitiveDetails))
            .build()

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(sensitiveDetails, notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        val publicVersion = requireNotNull(notification.publicVersion)
        assertEquals("analysis-test", publicVersion.channelId)
        assertEquals(openApp, publicVersion.contentIntent)
        assertFalse(publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank())
        assertFalse(publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank())
        assertFalse(publicVersion.extras.keySet().any { key ->
            publicVersion.extras.getCharSequence(key)?.contains(sensitiveDetails) == true
        })
    }
}
