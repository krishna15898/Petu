package com.mrperfectlyfine.petu.feature.finance.data.model

/**
 * Provenance of a [Txn.category] assignment. [USER] is never overwritten by [RULE]/[LLM].
 * [LLM] is unused until a future slice (see docs/super-app/PROGRESS.md, P9b notes) - kept
 * now so it isn't a second migration later.
 */
enum class CategorySource { RULE, LLM, USER }
