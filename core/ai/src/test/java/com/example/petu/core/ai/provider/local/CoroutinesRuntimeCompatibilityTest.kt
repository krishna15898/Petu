package com.example.petu.core.ai.provider.local

import org.junit.Assert.assertNotNull
import org.junit.Test

class CoroutinesRuntimeCompatibilityTest {

    @Test
    fun `coroutines runtime exposes ABI required by LiteRT-LM and Ktor bridges`() {
        val eventLoopKt = Class.forName("kotlinx.coroutines.EventLoopKt")
        val method = eventLoopKt.getDeclaredMethod("processNextEventInCurrentThread")
        assertNotNull(method)
    }
}
