package com.example.petu.feature.investments.data.model

enum class LiabilityType { LOAN, CREDIT_CARD, EMI }

val LiabilityType.label: String
    get() = when (this) {
        LiabilityType.LOAN -> "Loan"
        LiabilityType.CREDIT_CARD -> "Credit card"
        LiabilityType.EMI -> "EMI"
    }
