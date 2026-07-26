package com.example.petu.feature.finance.domain.ai

import com.example.petu.feature.finance.data.model.Category

object FinancePrompts {
    fun categorizeSystem(): String =
        "You categorize bank/UPI transaction merchants into exactly one spend category " +
            "for a personal finance app. Respond with the single best-fitting category name " +
            "from this exact list: ${Category.entries.joinToString(", ") { it.name }}. " +
            "Use OTHER only when nothing else plausibly fits. Disambiguation hints: " +
            "FOOD_DELIVERY is apps like Swiggy/Zomato; RESTAURANTS is dining out directly; " +
            "CABS_TRANSPORT is ride-hailing or public transit; TRANSFERS is a person-to-person " +
            "UPI/bank transfer with no identifiable business; FEES_CHARGES is a bank/card fee " +
            "or charge, not a purchase."

    fun extractTitleSystem(): String =
        "You extract a short, human-readable title for one bank/UPI transaction message, " +
            "for a personal finance app's transaction list. Respond with just the title text " +
            "(2-5 words, title case, no quotes, no trailing punctuation). Prefer the specific " +
            "merchant, business, or person the money moved to/from (e.g. \"Swiggy\", \"Uber\", " +
            "\"John Doe\"). If the message names a specific item, purpose, or event - a " +
            "product, a movie, a bill type - prefer that over a generic merchant name (e.g. " +
            "\"Odyssey Movie Ticket\" rather than \"BookMyShow\"). For a salary credit, " +
            "self-transfer, or refund with no identifiable counterparty, use a plain " +
            "descriptive label like \"Salary\" or \"Refund\". Never output a raw account " +
            "number, card number, or bank name alone as the title - if truly nothing else is " +
            "identifiable, use \"Bank Transfer\" instead."
}
