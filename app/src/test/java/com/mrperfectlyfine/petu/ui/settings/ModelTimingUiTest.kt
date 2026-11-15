package com.mrperfectlyfine.petu.ui.settings

import com.mrperfectlyfine.petu.core.ai.timing.ModelRunTiming
import com.mrperfectlyfine.petu.core.ai.timing.RunTimingAverage
import org.junit.Assert.*
import org.junit.Test

class ModelTimingUiTest {
    @Test fun oneDeviceSampleIsEnoughAndExposesFailures() {
        listOf("local-gemma4-e2b", "openai-gpt-4o-mini").forEach { model ->
            val text = requireNotNull(modelTimingLabel(model, listOf(ModelRunTiming(model, "nutrition.analyze_text", 2500, false))))
            assertTrue(text.contains("on this device"))
            assertTrue(text.contains("1 failed"))
            assertFalse(text.contains("Test CPU"))
        }
    }
    @Test fun unmeasuredModelsHaveNoTimingEvenWhenOtherModelsHaveDeviceRuns() {
        val runs = listOf(ModelRunTiming("local-gemma4-e2b", "nutrition.analyze_text", 2500, true))
        assertNull(modelTimingLabel("local-gemma4-e2b", emptyList()))
        assertNull(modelTimingLabel("local-phi4-mini", runs))
        assertNull(modelTimingLabel("openai-unmeasured", runs))
    }
    @Test fun shortFailuresAreLabelledWithoutPretendingToBeInstantSuccessfulInference() {
        val text = timingAverageLabel(RunTimingAverage(2, 25.0, 2))
        assertTrue(text.contains("<1 s"))
        assertTrue(text.contains("2 failed"))
    }
}
