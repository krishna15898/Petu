package com.example.petu.core.ai.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {

    @Test
    fun `new local choices have unique IDs and remain text-only`() {
        assertEquals(ModelCatalog.models.size, ModelCatalog.models.map { it.id }.toSet().size)
        listOf("local-gemma4-e2b", "local-phi4-mini", "local-smollm2-360m").forEach { id ->
            val model = checkNotNull(ModelCatalog.find(id))
            assertEquals(com.example.petu.core.ai.provider.ProviderId.LOCAL, model.provider)
            assertFalse(model.supportsVision)
            assertTrue(checkNotNull(model.local).downloadUrl.orEmpty().endsWith(".litertlm"))
        }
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
