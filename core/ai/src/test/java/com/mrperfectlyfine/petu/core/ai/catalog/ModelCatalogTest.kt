package com.mrperfectlyfine.petu.core.ai.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {

    @Test fun offeredTextVariantsAreCuratedAndRetiredSelectionsAreUnavailable() {
        val offered = ModelCatalog.offeredModels.filter { it.local != null }
        assertEquals(setOf("local-qwen3-0.6b-direct", "local-qwen2.5-1.5b"),
            offered.filter { it.id.startsWith("local-qwen") && !it.supportsVision }.map { it.id }.toSet())
        setOf("local-qwen3-0.6b", "local-qwen3.5-0.8b", "local-phi4-mini").forEach { id ->
            org.junit.Assert.assertNull(ModelCatalog.find(id))
            assertFalse(offered.any { it.id == id })
        }
        assertEquals("local-gemma4-e2b", offered.first().id)
        listOf(false, true).forEach { vision ->
            val names = offered.filter { it.supportsVision == vision }.map { it.displayName }
            assertEquals(names.sortedBy { it.lowercase() }, names)
        }
    }

    @Test
    fun `local vision capability matches the supported native artifact`() {
        assertEquals(ModelCatalog.models.size, ModelCatalog.models.map { it.id }.toSet().size)
        listOf("local-gemma4-e2b", "local-smollm2-360m").forEach { id ->
            val model = checkNotNull(ModelCatalog.find(id))
            assertEquals(com.mrperfectlyfine.petu.core.ai.provider.ProviderId.LOCAL, model.provider)
            assertEquals(id in setOf("local-gemma4-e2b"), model.supportsVision)
            assertTrue(checkNotNull(model.local).downloadUrl.orEmpty().endsWith(".litertlm"))
        }
        assertTrue(ModelCatalog.models.filter { it.local != null && it.id !in setOf("local-gemma4-e2b") }.none { it.supportsVision })
    }

    @Test
    fun `local model downloads pin immutable upstream revisions`() {
        val localSpecs = ModelCatalog.models.mapNotNull { it.local }
        assertTrue(localSpecs.isNotEmpty())

        localSpecs.forEach { spec ->
            val url = spec.downloadUrl.orEmpty()
            assertTrue(url.startsWith("https://huggingface.co/"))
            assertFalse(
                "A fixed SHA must not be paired with mutable Hugging Face main: $url",
                url.contains("/resolve/main/"),
            )
            assertTrue(
                "Expected a full immutable Hugging Face commit in $url",
                Regex("/resolve/[0-9a-f]{40}/").containsMatchIn(url),
            )
            assertTrue(
                "Expected a full SHA-256 checksum",
                Regex("[0-9a-f]{64}").matches(spec.sha256.orEmpty()),
            )
            assertTrue((spec.sizeMb ?: 0) > 0)
        }
    }
}
