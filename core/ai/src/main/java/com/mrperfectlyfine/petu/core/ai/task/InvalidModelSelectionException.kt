package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.toUserMessage

/** Stops queueing before an unavailable saved selection can reach another provider. */
class InvalidModelSelectionException : IllegalArgumentException(AppError.Llm.InvalidModelSelection.toUserMessage())
