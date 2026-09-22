package com.example.petu.feature.nutrition.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class MealAnalysisStatus {
    /** Nutrition data is ready and contributes to daily totals. */
    COMPLETE,

    /** Text/voice description is persisted and queued for background local AI. */
    PENDING,

    /** Background analysis finished without a usable result; user can retry. */
    FAILED,
}
