package com.mrperfectlyfine.petu.feature.finance.ui.navigation

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinanceTransactionsRouteTest {
    @Test fun legacyPositionalCategoryAndJsonKeepAnOmittedMonth() {
        val legacy = FinanceTransactionsRoute("GROCERIES")
        val decoded = Json.decodeFromString(
            FinanceTransactionsRoute.serializer(),
            """{"category":"GROCERIES"}""",
        )

        assertEquals("GROCERIES", legacy.category)
        assertNull(legacy.month)
        assertEquals(legacy, decoded)
    }

    @Test fun defaultAndExplicitNullArgumentsRemainCompatible() {
        val omitted = Json.decodeFromString(FinanceTransactionsRoute.serializer(), "{}")
        val explicitNulls = Json.decodeFromString(
            FinanceTransactionsRoute.serializer(),
            """{"category":null,"month":null}""",
        )

        assertEquals(FinanceTransactionsRoute(), omitted)
        assertEquals(omitted, explicitNulls)
        assertNull(omitted.category)
        assertNull(omitted.month)
    }

    @Test fun explicitMonthAndCustomCategorySurviveSerialization() {
        val route = FinanceTransactionsRoute(category = "Office lunches", month = "2026-09")
        val encoded = Json.encodeToString(FinanceTransactionsRoute.serializer(), route)

        assertEquals(route, Json.decodeFromString(FinanceTransactionsRoute.serializer(), encoded))
    }
}
