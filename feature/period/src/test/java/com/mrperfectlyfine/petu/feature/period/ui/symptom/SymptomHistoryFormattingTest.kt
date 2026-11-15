package com.mrperfectlyfine.petu.feature.period.ui.symptom

import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymptomHistoryFormattingTest {
    private val date = LocalDate.of(2026, 10, 3)

    @Test
    fun `restored day shows both distinct notes with their symptom labels`() {
        val logs = listOf(
            SymptomLog(501, date, SymptomTag.CRAMPS, "Synthetic backup cramps note"),
            SymptomLog(502, date, SymptomTag.FATIGUE, "Synthetic legacy distinct fatigue note"),
        )

        assertEquals(
            "Cramps, Fatigue\nCramps: Synthetic backup cramps note\nFatigue: Synthetic legacy distinct fatigue note",
            formatSymptomHistorySubtitle(logs),
        )
        assertTrue(hasDistinctSymptomNotes(logs))
    }

    @Test
    fun `duplicate tag notes remain visible while repeated shared notes are grouped once`() {
        val logs = listOf(
            SymptomLog(1, date, SymptomTag.FATIGUE, "Tired after lunch"),
            SymptomLog(2, date, SymptomTag.FATIGUE, "Rest helped"),
            SymptomLog(3, date, SymptomTag.CRAMPS, "Tired after lunch"),
            SymptomLog(4, date, SymptomTag.FATIGUE, "Tired after lunch"),
            SymptomLog(5, date, SymptomTag.BLOATING, "  "),
        )

        assertEquals(
            "Fatigue, Cramps, Bloating\nFatigue, Cramps: Tired after lunch\nFatigue: Rest helped",
            formatSymptomHistorySubtitle(logs),
        )
        assertTrue(hasDistinctSymptomNotes(logs))
    }

    @Test
    fun `one common note keeps the compact history appearance and needs no hint`() {
        val logs = listOf(
            SymptomLog(1, date, SymptomTag.CRAMPS, "Rest helped"),
            SymptomLog(2, date, SymptomTag.FATIGUE, "Rest helped"),
            SymptomLog(3, date, SymptomTag.BLOATING, null),
        )

        assertEquals("Cramps, Fatigue, Bloating · Rest helped", formatSymptomHistorySubtitle(logs))
        assertFalse(hasDistinctSymptomNotes(logs))
    }

    @Test
    fun `null and blank notes leave only the symptom list`() {
        val logs = listOf(
            SymptomLog(1, date, SymptomTag.HEADACHE, null),
            SymptomLog(2, date, SymptomTag.FLOW_LIGHT, ""),
            SymptomLog(3, date, SymptomTag.HEADACHE, " \n "),
        )

        assertEquals("Headache, Flow light", formatSymptomHistorySubtitle(logs))
        assertFalse(hasDistinctSymptomNotes(logs))
    }
}
