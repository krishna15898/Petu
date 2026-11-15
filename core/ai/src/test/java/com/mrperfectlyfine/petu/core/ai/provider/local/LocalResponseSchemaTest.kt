package com.mrperfectlyfine.petu.core.ai.provider.local

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LocalResponseSchemaTest {
    @Test fun `local whitespace annotation preserves the task schema and accepts both tokenizer spellings`() {
        val schema = Json.parseToJsonElement("""{"type":"object","properties":{"amount":{"type":"number"}},"required":["amount"],"additionalProperties":false}""").jsonObject
        val local = localResponseSchema(schema)
        assertEquals(schema, JsonObject(local - "x-guidance"))
        assertFalse(schema.containsKey("x-guidance"))
        val pattern = Regex(local.getValue("x-guidance").jsonObject.getValue("whitespace_pattern").jsonPrimitive.content)
        listOf("", " ", "\n\t", "Ġ", "Ċ", "▁").forEach { assertTrue(pattern.matches(it)) }
        assertFalse(pattern.matches("x"))
    }
}
