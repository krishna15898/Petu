package com.mrperfectlyfine.petu.feature.finance.domain.parsing

import com.mrperfectlyfine.petu.feature.finance.data.model.Direction

enum class MerchantPreposition { TO, FROM, AT }

/**
 * A "shape" of transactional message (notification/SMS) text: fires when every one of
 * [requiredKeywords] is present (case-insensitively) in the message body. Amount/
 * account-tail/balance extraction is handled by shared regexes in [TemplateParser]
 * rather than per-template - that phrasing barely varies across banks; only the
 * surrounding keywords and which preposition introduces the merchant do.
 */
data class MessageTemplate(
    val id: String,
    val direction: Direction,
    val requiredKeywords: List<String>,
    val merchantPreposition: MerchantPreposition,
)
