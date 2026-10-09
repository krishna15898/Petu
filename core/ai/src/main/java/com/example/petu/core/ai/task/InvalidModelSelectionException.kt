package com.example.petu.core.ai.task

import com.example.petu.core.common.AppError
import com.example.petu.core.common.toUserMessage

/** Stops queueing before an unavailable saved selection can reach another provider. */
class InvalidModelSelectionException : IllegalArgumentException(AppError.Llm.InvalidModelSelection.toUserMessage())
