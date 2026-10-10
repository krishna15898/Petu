package com.example.petu.feature.nutrition.domain.ai

import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.example.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionPromptExamplesTest {
    @Test fun `meal examples decode with the same strict contract as inference output`() {
        val prompts = listOf(
            NutritionPrompts.analyzeTextSystem(), NutritionPrompts.analyzeImageSystem(),
            NutritionPrompts.editWithAiSystem(),
        )
        prompts.forEach { prompt ->
            val examples = prompt.lineSequence().mapNotNull { line ->
                val start = line.indexOf("{\"foodName\"")
                if (start < 0) null else line.substring(start).trim()
            }.toList()
            assertTrue("Each meal prompt needs an example", examples.isNotEmpty())
            examples.forEach { example ->
                val parsed = Json.decodeFromString(ParsedNutritionResponse.serializer(), example)
                assertTrue(parsed.foodName.isNotBlank())
                assertTrue(parsed.nutrients.isNotEmpty())
                assertTrue(parsed.nutrients.all { it.name in Nutrients.allNutrients && it.amount >= 0 })
            }
        }
    }
}
