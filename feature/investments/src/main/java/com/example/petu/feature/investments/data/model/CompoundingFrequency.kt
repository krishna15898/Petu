package com.example.petu.feature.investments.data.model

/** Compounding periods per year used by [com.example.petu.feature.investments.domain.accrual.FdAccrualCalculator]. */
enum class CompoundingFrequency(val periodsPerYear: Int) {
    MONTHLY(12),
    QUARTERLY(4),
    SEMI_ANNUALLY(2),
    ANNUALLY(1),
}
