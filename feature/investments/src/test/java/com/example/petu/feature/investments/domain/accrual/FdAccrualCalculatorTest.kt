package com.example.petu.feature.investments.domain.accrual

import com.example.petu.feature.investments.data.model.CompoundingFrequency
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class FdAccrualCalculatorTest {

    private val start = LocalDate.of(2025, 1, 1)

    private fun fd(
        principalMinor: Long? = 1_000_000,
        interestRateBp: Int? = 1000,
        startDate: LocalDate? = start,
        maturityDate: LocalDate? = null,
        compounding: CompoundingFrequency? = CompoundingFrequency.ANNUALLY,
    ) = Instrument(
        type = InstrumentType.FD,
        name = "Test FD",
        lastUpdatedAt = Instant.EPOCH,
        principalMinor = principalMinor,
        interestRateBp = interestRateBp,
        startDate = startDate,
        maturityDate = maturityDate,
        compounding = compounding,
    )

    @Test
    fun `annual compounding - 10 percent for exactly one year`() {
        // A = P(1+r)^1 = 1,000,000 * 1.10 = 1,100,000, exact.
        val instrument = fd(interestRateBp = 1000, compounding = CompoundingFrequency.ANNUALLY)
        assertEquals(1_100_000L, FdAccrualCalculator.computeValueMinor(instrument, start.plusDays(365)))
    }

    @Test
    fun `quarterly compounding - 8 percent for exactly one year`() {
        // A = P(1+0.08/4)^4 = 1,000,000 * 1.02^4 = 1,000,000 * 1.08243216 = 1,082,432.16 -> 1,082,432.
        val instrument = fd(interestRateBp = 800, compounding = CompoundingFrequency.QUARTERLY)
        assertEquals(1_082_432L, FdAccrualCalculator.computeValueMinor(instrument, start.plusDays(365)))
    }

    @Test
    fun `semi-annual compounding - 6 percent for exactly one year`() {
        // A = P(1+0.06/2)^2 = 1,000,000 * 1.03^2 = 1,000,000 * 1.0609 = 1,060,900, exact.
        val instrument = fd(interestRateBp = 600, compounding = CompoundingFrequency.SEMI_ANNUALLY)
        assertEquals(1_060_900L, FdAccrualCalculator.computeValueMinor(instrument, start.plusDays(365)))
    }

    @Test
    fun `zero interest rate leaves the principal unchanged regardless of elapsed time`() {
        val instrument = fd(principalMinor = 500_000, interestRateBp = 0, compounding = CompoundingFrequency.MONTHLY)
        assertEquals(500_000L, FdAccrualCalculator.computeValueMinor(instrument, start.plusDays(1000)))
    }

    @Test
    fun `value freezes at maturity date instead of continuing to compound`() {
        val maturity = start.plusDays(365)
        val instrument = fd(interestRateBp = 1000, compounding = CompoundingFrequency.ANNUALLY, maturityDate = maturity)

        val atMaturity = FdAccrualCalculator.computeValueMinor(instrument, maturity)
        val wellAfterMaturity = FdAccrualCalculator.computeValueMinor(instrument, maturity.plusDays(365))

        assertEquals(atMaturity, wellAfterMaturity)
    }

    @Test
    fun `asOf before the start date returns the principal, not a negative-time result`() {
        val instrument = fd(principalMinor = 750_000, interestRateBp = 1000)
        assertEquals(750_000L, FdAccrualCalculator.computeValueMinor(instrument, start.minusDays(10)))
    }

    @Test
    fun `missing principal returns null - an incomplete FD entry isn't computable yet`() {
        val instrument = fd(principalMinor = null)
        assertNull(FdAccrualCalculator.computeValueMinor(instrument, start.plusDays(30)))
    }

    @Test
    fun `missing compounding returns null`() {
        val instrument = fd(compounding = null)
        assertNull(FdAccrualCalculator.computeValueMinor(instrument, start.plusDays(30)))
    }
}
