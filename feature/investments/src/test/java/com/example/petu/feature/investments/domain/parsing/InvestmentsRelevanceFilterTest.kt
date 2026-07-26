package com.example.petu.feature.investments.domain.parsing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InvestmentsRelevanceFilterTest {

    @Test
    fun `a bank balance message is relevant`() {
        assertTrue(InvestmentsRelevanceFilter.isLikelyInvestmentRelated("Your A/c XX1234 Avl Bal: Rs 45,320.50 as on 22-Jul-26"))
    }

    @Test
    fun `a credit card statement is relevant`() {
        assertTrue(InvestmentsRelevanceFilter.isLikelyInvestmentRelated("HDFC Credit Card XX9012 Total Amount Due: Rs 45,231.00"))
    }

    @Test
    fun `a mutual fund purchase confirmation is relevant`() {
        assertTrue(InvestmentsRelevanceFilter.isLikelyInvestmentRelated("Your purchase in HDFC Flexicap Fund is successful. Units Allotted: 123.456"))
    }

    @Test
    fun `an OTP message is never relevant even if it mentions balance-adjacent words`() {
        assertFalse(InvestmentsRelevanceFilter.isLikelyInvestmentRelated("Your OTP for checking Available Balance is 482913. Do not share."))
    }

    @Test
    fun `a pure promotional message is not relevant`() {
        assertFalse(InvestmentsRelevanceFilter.isLikelyInvestmentRelated("Get 50% off on your next SIP setup fee! Offer valid till Sunday. T&C Apply."))
    }

    @Test
    fun `an unrelated message is not relevant`() {
        assertFalse(InvestmentsRelevanceFilter.isLikelyInvestmentRelated("Your delivery is out for delivery and will arrive today."))
    }
}
