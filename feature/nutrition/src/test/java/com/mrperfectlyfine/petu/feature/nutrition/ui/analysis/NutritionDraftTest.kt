package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class NutritionDraftTest {
    @Test fun `manual AI and date drafts require saving against the original meal`() {
        val saved = NutritionDraft("Meal", listOf(NutritionDraftRow("Calories", "200", "kcal")))
        assertFalse(hasUnsavedNutritionChanges(saved, saved, null, 1000L))
        assertFalse(hasUnsavedNutritionChanges(saved, saved, 1000L, 1000L))
        assertTrue(hasUnsavedNutritionChanges(saved, saved, 2000L, 1000L))
        val changed = saved.copy(rows = listOf(saved.rows.single().copy(text = "500")))
        assertTrue(hasUnsavedNutritionChanges(changed, saved, null, 1000L))
        val recreated = Json.decodeFromString(NutritionDraft.serializer(), Json.encodeToString(NutritionDraft.serializer(), changed))
        assertTrue(hasUnsavedNutritionChanges(recreated, saved, null, 1000L))
        // An invalid cleared amount remains a changed draft; validation, rather
        // than the old saved value, controls whether Save is enabled.
        val cleared = saved.copy(rows = listOf(saved.rows.single().copy(text = "")))
        assertTrue(hasUnsavedNutritionChanges(cleared, saved, null, 1000L))
        assertNull(cleared.parsedOrNull())
    }

    @Test fun `decimal editing keeps trailing dot and zeroes until saved`() {
        val draft = NutritionDraft("Buttermilk", listOf(NutritionDraftRow("Protein", "8.50", "g")))
        val restored = Json.decodeFromString(NutritionDraft.serializer(), Json.encodeToString(NutritionDraft.serializer(), draft))
        assertEquals("8.50", restored.rows.single().text)
        assertEquals(8.5, restored.parsedOrNull()!!.nutrients.single().amount, 0.0)
        assertEquals(1.0, parseNutrientAmount("1.")!!, 0.0)
    }
    @Test fun `invalid or empty amount cannot silently save the previous value`() {
        val valid = NutritionDraft("Meal", listOf(NutritionDraftRow("Calories", "97.5", "kcal")))
        for (input in listOf("", "-1", "NaN", "Infinity", "1e30", "1.2.3")) {
            assertNull(valid.copy(rows = listOf(valid.rows.single().copy(text = input))).parsedOrNull())
        }
        assertNull(valid.copy(name = "   ").parsedOrNull())
    }
    @Test fun `canonical units replace verbose model units in detail UI and saves`() {
        val response = ParsedNutritionResponse(
            "Meal",
            listOf(
                NutrientDetail("Vitamin A", 12.0, "u (micro-ug)"),
                NutrientDetail("Protein", 8.0, "grams"),
            ),
        )

        val draft = NutritionDraft.from(response)

        assertEquals(listOf("mcg", "g"), draft.rows.map { it.unit })
        assertEquals(listOf("mcg", "g"), draft.parsedOrNull()!!.nutrients.map { it.unit })
    }

    @Test fun `read and edit formatting use the same values and preserve zero`() {
        val response = ParsedNutritionResponse("Buttermilk", listOf(NutrientDetail("Calories", 97.5, "kcal"), NutrientDetail("Sugar", 0.0, "g")))
        val draft = NutritionDraft.from(response)
        assertEquals(listOf("97.5", "0"), draft.rows.map { it.text })
        assertEquals(response, draft.parsedOrNull())
        assertEquals("", formatNutrientAmount(Double.NaN))
    }
    @Test fun `process reloading source and failed AI keep manual draft while new AI success replaces it once`() {
        val source = ParsedNutritionResponse("Rice bowl", listOf(NutrientDetail("Calories", 420.5, "kcal")))
        val edited = NutritionDraft.from(source).copy(rows = listOf(NutritionDraftRow("Calories", "600", "kcal")))
        val recreated = Json.decodeFromString(NutritionDraft.serializer(), Json.encodeToString(NutritionDraft.serializer(), edited))
        assertEquals(edited, adoptNutritionResult(recreated, source, null, null))
        assertEquals(edited, adoptNutritionResult(recreated, source, null, "previous-ai"))
        // An explicit successful edit may legitimately return identical numeric values.
        val successful = adoptNutritionResult(recreated, source, "new-ai", "previous-ai")
        assertEquals("420.5", successful.rows.single().text)
        val editedAgain = successful.copy(rows = listOf(NutritionDraftRow("Calories", "610", "kcal")))
        assertEquals(editedAgain, adoptNutritionResult(editedAgain, source, "new-ai", "new-ai"))
    }

}
