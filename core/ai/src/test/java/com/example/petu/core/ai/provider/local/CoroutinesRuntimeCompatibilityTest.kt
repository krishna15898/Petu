package com.example.petu.core.ai.provider.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CoroutinesRuntimeCompatibilityTest {

    @Test
    fun `coroutines runtime matches LiteRT LM declared version`() {
        val versionStream = javaClass.classLoader
            ?.getResourceAsStream("META-INF/kotlinx_coroutines_core.version")
        assertNotNull("kotlinx-coroutines runtime version marker is missing", versionStream)

        val version = versionStream!!.bufferedReader().use { it.readText().trim() }
        assertEquals("1.11.0", version)
    }
}
