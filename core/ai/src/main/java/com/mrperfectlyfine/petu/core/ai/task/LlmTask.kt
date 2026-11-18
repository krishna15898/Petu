package com.mrperfectlyfine.petu.core.ai.task

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

enum class RoutingPolicy {
    DEFAULT,
    LOCAL_ONLY,
    ONLINE_ONLY,
}

enum class LlmCapability {
    VISION,
}

data class LlmTask<T>(
    val id: String,
    val routing: RoutingPolicy = RoutingPolicy.DEFAULT,
    val serializer: KSerializer<T>,
    val jsonSchema: JsonObject? = null,
    val requiredCapabilities: Set<LlmCapability> = emptySet(),
    val maxOutputTokens: Int = 4096,
    val miniApp: com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp? = null,
    val prompt: AiPrompt? = null,
)
