package com.example.petu.feature.finance.domain.ai

import com.example.petu.feature.finance.data.model.Category

object FinancePrompts {
    fun enrichTransactionSystem(): String =
        "You improve one already-captured financial transaction entirely on-device. " +
            "Return JSON with exactly two fields: title and category. " +
            "The title must be short and human-readable (2-5 words), prefer the actual " +
            "merchant/person/purpose over a bank/account descriptor, and never expose " +
            "a full card/account number. The category must be exactly one name from: " +
            "${Category.entries.joinToString(", ") { it.name }}. " +
            "Use the full original message as the strongest evidence. The provided " +
            "regex title/category are fallbacks and may be wrong. Use OTHER only when " +
            "nothing else plausibly fits. FOOD_DELIVERY covers Swiggy/Zomato; " +
            "RESTAURANTS is direct dining; CABS_TRANSPORT includes cabs/public transit/" +
            "train/flight/bus bookings; UTILITIES includes electricity/water/gas/" +
            "broadband/mobile/DTH; TRANSFERS is person-to-person money movement without " +
            "a business; FEES_CHARGES is a bank/card fee, not a purchase."

    fun categorizeSystem(): String =
        "You categorize bank/UPI transactions into exactly one spend category for a " +
            "personal finance app. Respond with the single best-fitting category name " +
            "from this exact list: ${Category.entries.joinToString(", ") { it.name }}. " +
            "You'll be given a regex-guessed merchant/description plus the full original " +
            "message - the guessed merchant is sometimes just a wallet or account " +
            "descriptor with no real signal (e.g. \"your paytm wallet\", \"hdfc account " +
            "1234\"), so whenever it looks uninformative, categorize from the full " +
            "message's actual purpose instead (what was bought, booked, or paid for). " +
            "Use OTHER only when nothing else plausibly fits. Disambiguation hints: " +
            "FOOD_DELIVERY is apps like Swiggy/Zomato; RESTAURANTS is dining out directly; " +
            "CABS_TRANSPORT is ride-hailing, public transit, or a travel booking (cabs, " +
            "buses, trains, flights); UTILITIES is electricity, water, gas, broadband, " +
            "Wi-Fi, mobile/postpaid, landline, DTH, or similar household/phone bill " +
            "payments (including providers such as Airtel and Jio); TRANSFERS is a " +
            "person-to-person UPI/bank transfer " +
            "with no identifiable business; FEES_CHARGES is a bank/card fee or charge, " +
            "not a purchase."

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
