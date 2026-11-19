package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp

data class AiPrompt(
    val title: String,
    val version: Int,
    val instructions: String,
    val outputRules: String,
)

data class AiPromptGroup(
    val miniApp: AiMiniApp,
    val tasks: List<LlmTask<*>>,
)
