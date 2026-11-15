package com.mrperfectlyfine.petu.feature.finance.domain.parsing

import com.mrperfectlyfine.petu.feature.finance.data.model.Direction

/**
 * Compiled-in template bank (v1 scope decision: not DB-backed - see the message-ingestion
 * plan's reasoning). These cover common shapes of Indian bank/UPI debit-credit
 * phrasing, not verified against any one bank's exact current wording. Refine against
 * real (redacted) messages once available - TemplateParserTest's fixture corpus is
 * where new shapes/edge cases should be added as they're found, per
 * docs/super-app/04-feature-specs/finance.md ("every review-queue resolution that
 * creates a template also appends its message to the fixture corpus").
 *
 * Order matters: the first template whose [MessageTemplate.requiredKeywords] all match
 * wins, so more specific shapes should be listed before more generic ones if they'd
 * otherwise both match the same message.
 */
object BankMessageTemplates {
    val templates: List<MessageTemplate> = listOf(
        MessageTemplate(
            id = "upi_debited_to",
            direction = Direction.DEBIT,
            requiredKeywords = listOf("debited"),
            merchantPreposition = MerchantPreposition.TO,
        ),
        MessageTemplate(
            id = "upi_credited_from",
            direction = Direction.CREDIT,
            requiredKeywords = listOf("credited"),
            merchantPreposition = MerchantPreposition.FROM,
        ),
        MessageTemplate(
            id = "card_spent_at",
            direction = Direction.DEBIT,
            requiredKeywords = listOf("spent"),
            merchantPreposition = MerchantPreposition.AT,
        ),
        MessageTemplate(
            id = "withdrawn_at",
            direction = Direction.DEBIT,
            requiredKeywords = listOf("withdrawn"),
            merchantPreposition = MerchantPreposition.AT,
        ),
        MessageTemplate(
            id = "paid_to",
            direction = Direction.DEBIT,
            requiredKeywords = listOf("paid"),
            merchantPreposition = MerchantPreposition.TO,
        ),
        MessageTemplate(
            id = "received_from",
            direction = Direction.CREDIT,
            requiredKeywords = listOf("received"),
            merchantPreposition = MerchantPreposition.FROM,
        ),
    )
}
