package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NutritionPromptExamplesTest {
    private fun response(field: String = "nutrients") = buildJsonObject {
        if (field == "nutrients") put("foodName", "Two eggs")
        putJsonObject(field) {
            NutritionOutput.namesByKey.keys.forEach { put(it, 0) }
            put("Calories", 150); put("Protein", 12); put("Fat", 10)
        }
    }

    @Test fun `compact meal and target outputs restore canonical names and fixed units`() {
        val tasks = listOf(NutritionTasks.analyzeText, NutritionTasks.analyzeImage, NutritionTasks.editWithAi)
        tasks.forEach { task ->
            val parsed = Json.decodeFromJsonElement(task.serializer, response())
            assertEquals("Two eggs", parsed.foodName)
            assertEquals(Nutrients.allNutrients, parsed.nutrients.map { it.name })
            assertEquals(150.0, parsed.nutrients.first().amount, 0.0)
            assertEquals("mcg", parsed.nutrients.first { it.name == "Vitamin A" }.unit)
            assertEquals(parsed, Json.decodeFromJsonElement(task.serializer,
                Json.encodeToJsonElement(task.serializer, parsed)))
        }
        val targets = Json.decodeFromJsonElement(NutritionTasks.computeTargets.serializer, response("targets"))
        assertEquals(Nutrients.allNutrients, targets.targets.map { it.name })
        assertEquals("mcg", targets.targets.first { it.name == "Folate (Vitamin B9)" }.unit)
    }

    @Test fun `malformed incomplete extra and invalid amounts are terminal decode failures`() {
        val root = response()
        val amounts = root.getValue("nutrients").jsonObject
        val invalid = listOf(
            JsonArray(emptyList()), JsonObject(amounts - "VitaminA"), JsonObject(amounts + ("Unknown" to JsonPrimitive(0))),
            JsonObject(amounts + ("Calories" to JsonPrimitive("150"))),
            JsonObject(amounts + ("Calories" to JsonPrimitive(-1))),
            JsonObject(amounts + ("Calories" to JsonPrimitive(Double.POSITIVE_INFINITY))),
            JsonObject(amounts + ("Calories" to JsonNull)),
        )
        invalid.forEach { bad ->
            assertThrows(SerializationException::class.java) {
                Json.decodeFromJsonElement(NutritionTasks.analyzeText.serializer, JsonObject(root + ("nutrients" to bad)))
            }
        }
    }

    @Test fun `wire schema and prompts use unique safe keys and bounded complete objects`() {
        assertEquals(Nutrients.allNutrients.size, NutritionOutput.namesByKey.size)
        assertTrue(NutritionOutput.namesByKey.keys.all { it.matches(Regex("[A-Za-z0-9]+")) })
        val schema = NutritionTasks.analyzeText.jsonSchema!!.getValue("properties").jsonObject.getValue("nutrients").jsonObject
        assertEquals("object", schema.getValue("type").jsonPrimitive.content)
        assertEquals(NutritionOutput.namesByKey.keys, schema.getValue("properties").jsonObject.keys)
        assertEquals(NutritionOutput.namesByKey.keys, schema.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet())
        assertEquals(JsonPrimitive(false), schema["additionalProperties"])
        listOf(NutritionPrompts.analyzeTextSystem(), NutritionPrompts.analyzeImageSystem(),
            NutritionPrompts.editWithAiSystem(), NutritionPrompts.computeTargetsSystem()).forEach { prompt ->
            assertTrue(NutritionOutput.namesByKey.keys.all { it in prompt })
            assertFalse(prompt.contains("JSON array"))
            assertFalse(prompt.contains("Roti and Dal"))
        }
        assertEquals(1024, NutritionTasks.analyzeText.maxOutputTokens)
    }
    @Test fun allNutritionTasksUseTheNutritionModelIncludingTargetsAndEdits() {
        listOf(NutritionTasks.analyzeText, NutritionTasks.analyzeImage, NutritionTasks.editWithAi, NutritionTasks.computeTargets).forEach {
            assertEquals(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.NUTRITION, it.miniApp)
        }
    }

}
