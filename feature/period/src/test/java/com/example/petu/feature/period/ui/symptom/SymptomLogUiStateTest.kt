package com.example.petu.feature.period.ui.symptom

import com.example.petu.feature.period.data.model.SymptomTag
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymptomLogUiStateTest {
    @Test
    fun `save requires at least one selected symptom`() {
        assertFalse(SymptomLogUiState(isEditorOpen = true).canSave)
        assertTrue(
            SymptomLogUiState(
                selectedTags = setOf(SymptomTag.HEADACHE),
                isEditorOpen = true,
            ).canSave,
        )
    }

    @Test
    fun `save is disabled while persistence is running`() {
        assertFalse(
            SymptomLogUiState(
                selectedTags = setOf(SymptomTag.HEADACHE),
                isEditorOpen = true,
                isSaving = true,
            ).canSave,
        )
    }
}
