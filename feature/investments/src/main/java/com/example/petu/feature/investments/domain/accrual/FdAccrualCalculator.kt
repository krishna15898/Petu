package com.example.petu.feature.investments.domain.accrual

import com.example.petu.feature.investments.data.model.Instrument
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Computes an FD instrument's current value from its principal/rate/compounding,
 * so its value stays accurate day to day without manual updates (decision 4's
 * "FD value is automatic" - only the value, not the defining fields themselves).
 *
 * A = P * (1 + r/n)^(n*t), actual/365 approximation for t (years) - real bank
 * accrual conventions vary by day-count basis and aren't published
 * machine-readably, so this is a reasonable approximation, not a bank-verified
 * exact figure. Value freezes at maturityDate - no rollover/reinvestment modeling.
 */
object FdAccrualCalculator {

    fun computeValueMinor(instrument: Instrument, asOf: LocalDate): Long? {
        val principal = instrument.principalMinor ?: return null
        val rateBp = instrument.interestRateBp ?: return null
        val startDate = instrument.startDate ?: return null
        val compounding = instrument.compounding ?: return null

        val cappedAsOf = instrument.maturityDate?.let { maturity -> minOf(asOf, maturity) } ?: asOf
        if (cappedAsOf.isBefore(startDate)) return principal

        val years = ChronoUnit.DAYS.between(startDate, cappedAsOf) / 365.0
        val n = compounding.periodsPerYear
        val r = rateBp / 10_000.0

        return (principal * (1.0 + r / n).pow(n * years)).roundToLong()
    }
}
