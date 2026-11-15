package com.mrperfectlyfine.petu.core.ai.provider.local

import org.junit.Assert.assertTrue
import org.junit.Test

class CoroutinesRuntimeCompatibilityTest {

    @Test
    fun `coroutines runtime version matches LiteRT-LM requirement`() {
        val resource = checkNotNull(
            javaClass.classLoader?.getResourceAsStream("META-INF/kotlinx_coroutines_core.version"),
        ) { "kotlinx-coroutines-core version resource is missing" }
        val version = resource.bufferedReader().use { it.readText().trim() }
        val numbers = version.substringBefore('-').split('.').map(String::toInt)
        val minimum = listOf(1, 11, 0)
        assertTrue(
            "LiteRT-LM 0.19.1 requires kotlinx-coroutines >= 1.11.0, but runtime is $version",
            numbers.zip(minimum).firstOrNull { (actual, required) -> actual != required }
                ?.let { (actual, required) -> actual > required }
                ?: true,
        )
    }
}
