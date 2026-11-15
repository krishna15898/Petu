package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Exercises real notification bundles on Petu's minimum supported Android version. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NotificationBodyExtractorTest {
    private fun builder() =
        NotificationCompat.Builder(RuntimeEnvironment.getApplication(), "capture-test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)

    @Test fun blankExpandedTextDoesNotHideTheNormalPaymentText() {
        val notification = builder().setContentTitle("Google Pay").setContentText("Paid INR 420 to Cafe").build()
        notification.extras.putCharSequence(Notification.EXTRA_BIG_TEXT, "   ")
        assertEquals(listOf("Google Pay: Paid INR 420 to Cafe"), extractNotificationBodies(notification))
    }

    @Test
    fun `Android 10 captures current and historic messages without duplicating inbox lines`() {
        val sender = Person.Builder().setName("Bank").build()
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Me").build())
            .addMessage(NotificationCompat.MessagingStyle.Message("Current transfer", 2L, sender))
            .addHistoricMessage(NotificationCompat.MessagingStyle.Message("Earlier transfer", 1L, sender))
        val notification = builder().setStyle(style).build()
        notification.extras.putCharSequenceArray(
            Notification.EXTRA_TEXT_LINES,
            arrayOf("Current transfer", "Inbox transfer"),
        )

        assertEquals(
            listOf("Current transfer", "Earlier transfer", "Inbox transfer"),
            extractNotificationBodies(notification),
        )
    }

    @Test
    fun `inbox notifications retain separate message bodies`() {
        val notification = builder()
            .setContentTitle("Bank")
            .setContentText("2 new messages")
            .setStyle(NotificationCompat.InboxStyle().addLine("First transfer").addLine("Second transfer"))
            .build()

        assertEquals(listOf("First transfer", "Second transfer"), extractNotificationBodies(notification))
    }

    @Test
    fun `ordinary notifications retain title and expanded text fallback`() {
        val notification = builder()
            .setContentTitle("Bank")
            .setContentText("Short text")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Expanded transfer body"))
            .build()

        assertEquals(listOf("Bank: Expanded transfer body"), extractNotificationBodies(notification))
    }
}
