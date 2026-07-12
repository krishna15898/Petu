package com.example.petu.core.ai.provider

import com.example.petu.core.common.AppResult

interface LlmProvider {
    val id: ProviderId
    suspend fun generate(request: LlmRequest): AppResult<LlmResponse>
}
