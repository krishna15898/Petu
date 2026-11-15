package com.mrperfectlyfine.petu.core.ai.provider.local

import kotlinx.serialization.json.*

/** Match the pinned SDK's raw SP/BPE whitespace spellings; decoded output is ordinary JSON. */
internal fun localResponseSchema(schema: JsonObject): JsonObject = JsonObject(schema + (
    "x-guidance" to buildJsonObject {
        put("whitespace_pattern", "[ \\n\\r\\tĠĊ▁]*")
    }
))
