package com.example.petu.feature.nutrition.data.model

/** Durable lifecycle for text/voice meals analyzed by a slow local model. */
enum class MealAnalysisStatus {
    COMPLETE,
    PENDING,
    FAILED,
}
