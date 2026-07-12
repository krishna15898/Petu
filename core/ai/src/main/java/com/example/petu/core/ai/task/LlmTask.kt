package com.example.petu.core.ai.task

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

enum class RoutingPolicy {
    DEFAULT,
    LOCAL_FIRST,
    LOCAL_ONLY,
    ONLINE_ONLY,
}

data class LlmTask<T>(
    val id: String,
    val routing: RoutingPolicy = RoutingPolicy.DEFAULT,
    val sensitiveData: Boolean = false,
    val serializer: KSerializer<T>,
    val jsonSchema: JsonObject? = null,
    val outputLabels: List<String>? = null,
)
