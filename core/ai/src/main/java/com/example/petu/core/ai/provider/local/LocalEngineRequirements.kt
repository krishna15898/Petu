package com.example.petu.core.ai.provider.local

import com.example.petu.core.ai.provider.LlmPart

/** Artifact capability permits images; only an image-bearing request needs the encoder. */
internal fun needsLocalVision(parts: List<LlmPart>): Boolean = parts.any { it is LlmPart.Image }

/** A loaded vision engine can also serve text, avoiding reloads after a photo. */
internal fun canReuseLocalEngine(
    loadedModelId: String?,
    loadedVision: Boolean,
    requestedModelId: String,
    needsVision: Boolean,
): Boolean = loadedModelId == requestedModelId && (!needsVision || loadedVision)
