package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import org.junit.Assert.*
import org.junit.Test

class NotificationAppTrackingTest {
    @Test fun financeAndDefaultSmsStartEnabledWhileOtherAppsStayLocalOnly() {
        assertTrue(NotificationAppTracking.enabled("com.google.android.apps.nbu.paisa.user", "Google Pay", null, emptyList()))
        assertTrue(NotificationAppTracking.enabled("dev.new.bank", "A new bank", null, emptyList()))
        assertTrue(NotificationAppTracking.enabled("dev.messages", "Messages", "dev.messages", emptyList()))
        assertFalse(NotificationAppTracking.enabled("dev.chat", "Chat", null, emptyList()))
    }
    @Test fun explicitChoicesOverrideFinanceDefaultsAndEnableOrdinaryApps() {
        val saved = listOf(TrackedNotificationApp("com.phonepe.app", "PhonePe", false), TrackedNotificationApp("dev.chat", "Chat", true))
        assertFalse(NotificationAppTracking.enabled("com.phonepe.app", "PhonePe", null, saved))
        assertTrue(NotificationAppTracking.enabled("dev.chat", "Chat", null, saved))
    }
    @Test fun untrustedBackupEntriesAreValidatedBeforeApplyingThem() {
        assertThrows(IllegalArgumentException::class.java) { NotificationAppTracking.validate(listOf(TrackedNotificationApp("bad/package", "Bank"))) }
        assertThrows(IllegalArgumentException::class.java) { NotificationAppTracking.validate(listOf(TrackedNotificationApp("dev.chat", ""))) }
    }
}
