package com.example.petu.feature.finance.domain.parsing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelevanceFilterTest {

    @Test
    fun `a plain debit message is relevant`() {
        assertTrue(
            RelevanceFilter.isLikelyTransactional(
                "Rs.500.00 debited from A/c XX1234 on 22-Jul-26 to swiggy@ybl. Ref No 123456789012 -HDFC Bank",
            ),
        )
    }

    @Test
    fun `an OTP message is never relevant, even if it mentions an amount`() {
        assertFalse(
            RelevanceFilter.isLikelyTransactional(
                "445566 is your OTP to debit Rs.500.00 from your account. Do not share this with anyone.",
            ),
        )
    }

    @Test
    fun `a pure promotional message with no real transaction is not relevant`() {
        assertFalse(
            RelevanceFilter.isLikelyTransactional("Get 50% off on your next Swiggy order! Use code SAVE50 T&C Apply"),
        )
    }

    @Test
    fun `a promotional-sounding message describing a real transaction is still relevant`() {
        assertTrue(
            RelevanceFilter.isLikelyTransactional(
                "Special offer! Cashback of Rs.50 credited instantly on your last purchase",
            ),
        )
    }

    @Test
    fun `a message with none of the transaction keywords is not relevant`() {
        assertFalse(RelevanceFilter.isLikelyTransactional("Your account statement for July is now available."))
    }
    @Test
    fun `a generated telecom bill is not a completed transaction`() {
        assertFalse(
            RelevanceFilter.isLikelyTransactional(
                "AD-AIRBIL-S: Bill for your Airtel Black plan has been generated. " +
                    "Current Month Payable Amount: Rs. 2567.72 (Inclusive of tax). " +
                    "Due By: 28-Sep-26. Bill Summary: Plan Rental Rs. 2176.04 Tax Rs. 391.68. " +
                    "View your bill and get up to 25% cashback on Airtel Black payments with Airtel Axis Bank Credit Card.",
            ),
        )
    }

    @Test
    fun `a real utility payment remains relevant`() {
        assertTrue(
            RelevanceFilter.isLikelyTransactional(
                "Rs.2567.72 paid to Airtel for broadband bill from A/c XX1234.",
            ),
        )
    }

}
