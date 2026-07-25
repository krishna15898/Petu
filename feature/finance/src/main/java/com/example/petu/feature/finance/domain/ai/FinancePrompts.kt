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
}
