package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

/** AI updates replace that nutrient's draft; edits to other nutrients survive returning. */
internal fun mergeNutritionTargetsDraft(
    draft: Map<String, String>,
    previousSource: Map<String, String>?,
    incoming: Map<String, String>,
): Map<String, String> {
    if (previousSource == null) return incoming
    return (draft.keys + previousSource.keys + incoming.keys).associateWith { name ->
        val savedBefore = previousSource[name].orEmpty()
        val savedNow = incoming[name].orEmpty()
        if (savedNow != savedBefore) savedNow else draft[name] ?: savedNow
    }
}

internal fun applyReturnedTargetsDraft(
    draft: Map<String, String>,
    returned: Map<String, String>,
): Map<String, String> = draft + returned
