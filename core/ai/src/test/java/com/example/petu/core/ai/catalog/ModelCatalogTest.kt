package com.example.petu.core.ai.catalog

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {

    @Test
    fun `local model downloads pin immutable upstream revisions`() {
        val localSpecs = ModelCatalog.models.mapNotNull { it.local }
        assertTrue(localSpecs.isNotEmpty())

        localSpecs.forEach { spec ->
            assertTrue(spec.downloadUrl.startsWith("https://huggingface.co/"))
            assertFalse(
                "A fixed SHA must not be paired with mutable Hugging Face main: ${spec.downloadUrl}",
                spec.downloadUrl.contains("/resolve/main/"),
            )
            assertTrue(
                "Expected a full immutable Hugging Face commit in ${spec.downloadUrl}",
                Regex("/resolve/[0-9a-f]{40}/").containsMatchIn(spec.downloadUrl),
            )
            assertTrue(
                "Expected a full SHA-256 checksum",
                Regex("[0-9a-f]{64}").matches(spec.sha256.orEmpty()),
            )
            assertTrue(spec.sizeMb > 0)
        }
    }
}
