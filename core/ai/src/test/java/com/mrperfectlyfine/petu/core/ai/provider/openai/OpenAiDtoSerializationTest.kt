package com.mrperfectlyfine.petu.core.ai.provider.openai

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test for a request-serialization bug (not a routing/logic bug): with
 * kotlinx.serialization's encodeDefaults=false default, [OpenAiResponseFormat]'s
 * defaulted-but-API-required fields (type/name/strict) were silently dropped from
 * the request body, producing OpenAI's 400 "Missing required parameter:
 * 'text.format.type'" - see AiNetworkModule's encodeDefaults=true fix.
 */
class OpenAiDtoSerializationTest {

    private val json = Json { encodeDefaults = true }

    @Test
    fun `OpenAiResponseFormat serializes its defaulted fields instead of omitting them`() {
        val format = OpenAiResponseFormat(schema = buildJsonObject { put("type", "object") })

        val encoded = json.encodeToString(format)

        assertTrue(encoded.contains("\"type\":\"json_schema\""))
        assertTrue(encoded.contains("\"name\":\"response\""))
        assertTrue(encoded.contains("\"strict\":false"))
    }
}
