package com.example.petu.core.common.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationNavigationTest {
    @Test
    fun `each notification target round trips including large record ids`() {
        val destinations = listOf(
            NotificationDestination.Transaction(1),
            NotificationDestination.Transaction(Long.MAX_VALUE),
            NotificationDestination.Meal(42),
            NotificationDestination.Task(7),
            NotificationDestination.ModelSettings,
            NotificationDestination.NearbySharing,
        )
        destinations.forEach { destination ->
            assertEquals(destination, NotificationNavigation.parse(NotificationNavigation.uri(destination)))
        }
    }

    @Test
    fun `different records and features have distinct intent identities`() {
        val destinations = listOf(
            NotificationDestination.Transaction(1),
            NotificationDestination.Transaction(2),
            NotificationDestination.Meal(1),
            NotificationDestination.Task(1),
            NotificationDestination.ModelSettings,
            NotificationDestination.NearbySharing,
        )
        assertEquals(destinations.size, destinations.map(NotificationNavigation::uri).toSet().size)
    }

    @Test
    fun `existing todo reminder URI opens its task`() {
        assertEquals(NotificationDestination.Task(73), NotificationNavigation.parse("petu://todo/task/73"))
    }

    @Test
    fun `malformed unsupported and nonpositive targets are ignored`() {
        val invalid = listOf(
            null,
            "",
            "not a URI",
            "https://finance/transaction/1",
            "petu://unknown/transaction/1",
            "petu://finance/transaction/0",
            "petu://finance/transaction/-1",
            "petu://finance/transaction/+1",
            "petu://finance/transaction/9223372036854775808",
            "petu://finance/transaction/1/extra",
            "petu://finance/transaction/1?other=2",
            "petu://nutrition/meal/1#fragment",
            "petu://todo/task/",
            "petu://todo/task/not-a-number",
            "petu://user@todo/task/1",
            "petu://todo:80/task/1",
            "petu://settings/models/extra",
            "petu://finance/sharing/extra",
        )
        invalid.forEach { assertNull(it, NotificationNavigation.parse(it)) }
    }
}
