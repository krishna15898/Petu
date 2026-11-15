package com.mrperfectlyfine.petu.core.ai.provider

import com.mrperfectlyfine.petu.core.common.AppResult

interface LlmProvider {
    val id: ProviderId
    suspend fun generate(request: LlmRequest): AppResult<LlmResponse>
}
