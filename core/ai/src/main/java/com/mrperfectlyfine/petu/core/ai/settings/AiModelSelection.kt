package com.mrperfectlyfine.petu.core.ai.settings

/** Stable mini-app IDs shared with task declarations and portable settings. */
enum class AiMiniApp(val id: String, val displayName: String) {
    NUTRITION("nutrition", "Nutrition"),
    SPENDS("finance", "Spends"),
    PERIOD("period", "Period"),
}

data class AiModelSelection(
    val defaultModelId: String,
    val useSameModelForAll: Boolean = true,
    val miniAppModelIds: Map<AiMiniApp, String> = emptyMap(),
) {
    fun modelIdFor(miniApp: AiMiniApp): String =
        if (useSameModelForAll) defaultModelId else miniAppModelIds[miniApp] ?: defaultModelId
}
