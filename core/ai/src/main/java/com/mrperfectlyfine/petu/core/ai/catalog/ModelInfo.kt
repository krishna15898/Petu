package com.mrperfectlyfine.petu.core.ai.catalog

import com.mrperfectlyfine.petu.core.ai.provider.ProviderId

data class LocalModelSpec(
    val downloadUrl: String?,
    val sizeMb: Int?,
    val sha256: String? = null,
)

data class ModelInfo(
    val id: String,
    val provider: ProviderId,
    val displayName: String,
    val supportsVision: Boolean,
    val local: LocalModelSpec? = null,
)
