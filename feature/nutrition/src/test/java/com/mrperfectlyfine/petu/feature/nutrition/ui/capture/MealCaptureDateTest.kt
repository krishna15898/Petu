package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.CaptureRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.TextInputRoute
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class MealCaptureDateTest {
    @Test fun `capture and separate text routes retain the selected absolute day`() {
        val day = LocalDate.of(2026, 10, 8).toEpochDay()
        val capture = Json.decodeFromString<CaptureRoute>(Json.encodeToString(CaptureRoute(day)))
        val text = Json.decodeFromString<TextInputRoute>(Json.encodeToString(TextInputRoute(capture.selectedDateEpochDay)))
        assertEquals(day, capture.selectedDateEpochDay)
        assertEquals(day, text.selectedDateEpochDay)
        assertEquals(CaptureRoute(), Json.decodeFromString<CaptureRoute>("{}"))
        assertEquals(TextInputRoute(), Json.decodeFromString<TextInputRoute>("{}"))
    }

    @Test fun `selected day uses submission local time and milliseconds rather than photo creation day`() {
        val zone = ZoneId.of("America/Los_Angeles")
        val now = Instant.parse("2026-10-10T05:23:45.789Z").toEpochMilli()
        val selected = LocalDate.of(2026, 10, 8)
        val timestamp = mealCaptureTimestamp(selected.toEpochDay(), now, zone)
        assertEquals(selected, Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate())
        assertEquals(Instant.ofEpochMilli(now).atZone(zone).toLocalTime(),
            Instant.ofEpochMilli(timestamp).atZone(zone).toLocalTime())
        assertEquals(now, mealCaptureTimestamp(null, now, zone))
    }

    @Test fun `selected day remains a calendar day across a daylight saving gap`() {
        val zone = ZoneId.of("America/Los_Angeles")
        val now = Instant.parse("2026-10-10T09:30:00.789Z").toEpochMilli()
        val selected = LocalDate.of(2026, 3, 8)
        val timestamp = mealCaptureTimestamp(selected.toEpochDay(), now, zone)
        assertEquals(selected, Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate())
        assertEquals(Instant.parse("2026-03-08T10:30:00.789Z").toEpochMilli(), timestamp)
    }
}
