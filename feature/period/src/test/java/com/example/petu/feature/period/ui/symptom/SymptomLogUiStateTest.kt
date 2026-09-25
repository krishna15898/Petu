package com.example.petu.feature.period.ui.symptom

import com.example.petu.feature.period.data.model.SymptomTag
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymptomLogUiStateTest {

    @Test
    fun `note cannot save without a selected symptom`() {
        assertFalse(SymptomLogUiState(note = "head hurts").canSaveNote)
    }

    @Test
    fun `note can save only when draft differs from committed note`() {
        val selected = setOf(SymptomTag.HEADACHE)

        assertFalse(
            SymptomLogUiState(
                selectedTags = selected,
                note = "same",
                savedNote = "same",
            ).canSaveNote,
        )
        assertTrue(
            SymptomLogUiState(
                selectedTags = selected,
                note = "updated",
                savedNote = "same",
            ).canSaveNote,
        )
    }

    @Test
    fun `clearing a previously saved note is an explicit saveable change`() {
        assertTrue(
            SymptomLogUiState(
                selectedTags = setOf(SymptomTag.HEADACHE),
                note = "",
                savedNote = "old note",
            ).canSaveNote,
        )
    }
}
