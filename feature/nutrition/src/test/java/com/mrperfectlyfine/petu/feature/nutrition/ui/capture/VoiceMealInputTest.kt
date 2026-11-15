package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceMealInputTest {

    @Test
    fun `uses first non-blank speech result`() {
        assertEquals(
            "two eggs and toast",
            firstVoiceMealDescription(listOf("   ", "  two eggs and toast  ", "fallback")),
        )
    }

    @Test
    fun `returns null when recognizer has no usable transcript`() {
        assertNull(firstVoiceMealDescription(emptyList()))
        assertNull(firstVoiceMealDescription(listOf(" ", "\t")))
        assertNull(firstVoiceMealDescription(null))
    }
}
