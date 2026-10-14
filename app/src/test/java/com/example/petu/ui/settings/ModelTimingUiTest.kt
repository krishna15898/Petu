package com.example.petu.ui.settings

import com.example.petu.core.ai.timing.ModelRunTiming
import com.example.petu.core.ai.timing.RunTimingAverage
import org.junit.Assert.*
import org.junit.Test

class ModelTimingUiTest {
    @Test fun deviceSamplesTakePriorityOverDesktopReferenceAndExposeFailures() {
        val text = modelTimingLabel("local-gemma4-e2b", listOf(ModelRunTiming("local-gemma4-e2b", "nutrition.analyze_text", 2500, false)))
        assertTrue(text.contains("on this device"))
        assertTrue(text.contains("1 failed"))
        assertFalse(text.contains("Test CPU"))
    }
    @Test fun shortFailuresAreLabelledWithoutPretendingToBeInstantSuccessfulInference() {
        val text = timingAverageLabel(RunTimingAverage(2, 25.0, 2))
        assertTrue(text.contains("<1 s"))
        assertTrue(text.contains("2 failed"))
    }
}
