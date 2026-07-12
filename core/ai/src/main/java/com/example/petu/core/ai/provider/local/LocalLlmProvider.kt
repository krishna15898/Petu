package com.example.petu.core.ai.provider.local

import com.example.petu.core.ai.provider.LlmProvider
import com.example.petu.core.ai.provider.LlmRequest
import com.example.petu.core.ai.provider.LlmResponse
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import javax.inject.Inject

/** Stub until P8 (MediaPipe LLM Inference + ModelManager). Always reports the model as unavailable. */
class LocalLlmProvider @Inject constructor() : LlmProvider {

    override val id: ProviderId = ProviderId.LOCAL

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> =
        AppResult.Failure(AppError.Llm.LocalModelUnavailable)
}
