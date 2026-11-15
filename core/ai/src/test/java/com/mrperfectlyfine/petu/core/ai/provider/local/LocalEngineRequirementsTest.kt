package com.mrperfectlyfine.petu.core.ai.provider.local

import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import org.junit.Assert.*
import org.junit.Test

class LocalEngineRequirementsTest {
    @Test fun textTargetsAndMealsDoNotNeedVisionButImageOnlyAndMixedInputsDo() {
        assertFalse(needsLocalVision(listOf(LlmPart.Text("Synthetic profile"))))
        assertFalse(needsLocalVision(listOf(LlmPart.Text("Synthetic meal"))))
        val image = LlmPart.Image(byteArrayOf(1, 2, 3))
        assertTrue(needsLocalVision(listOf(image)))
        assertTrue(needsLocalVision(listOf(LlmPart.Text("Synthetic meal"), image)))
    }

    @Test fun cachedEngineMustMatchTheArtifactAndSatisfyTheRequestedCapability() {
        val model = "local-gemma4-e2b"
        assertTrue(canReuseLocalEngine(model, false, model, false))
        assertFalse(canReuseLocalEngine(model, false, model, true))
        assertTrue(canReuseLocalEngine(model, true, model, true))
        assertTrue(canReuseLocalEngine(model, true, model, false))
        assertFalse(canReuseLocalEngine("another-model", true, model, false))
        assertFalse(canReuseLocalEngine(null, false, model, false))
    }
}
