package com.mrperfectlyfine.petu.feature.period.ui.symptom

import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymptomLogUiStateTest {

    @Test
    fun `new note cannot save without a selected symptom`() {
        assertFalse(SymptomLogUiState(editorOpen = true, editorLoaded = true, note = "head hurts").canSave)
    }

    @Test
    fun `new symptom selection is saveable without a note`() {
        assertTrue(
            SymptomLogUiState(
                editorOpen = true,
                editorLoaded = true,
                selectedTags = setOf(SymptomTag.HEADACHE),
            ).canSave,
        )
    }

    @Test
    fun `clearing all previously saved symptoms is an explicit saveable change`() {
        assertTrue(
            SymptomLogUiState(
                editorOpen = true,
                editorLoaded = true,
                savedTags = setOf(SymptomTag.HEADACHE),
            ).canSave,
        )
    }

    @Test
    fun `save is disabled until loaded and during submission`() {
        val draft = SymptomLogUiState(editorOpen = true, selectedTags = setOf(SymptomTag.HEADACHE))
        assertFalse(draft.canSave)
        assertFalse(draft.copy(editorLoaded = true, isSaving = true).canSave)
        assertFalse(draft.copy(editorOpen = false, editorLoaded = true).canSave)
    }
}
