package com.mrperfectlyfine.petu.feature.finance.domain.parsing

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
    fun `an OTP authorization request is not relevant even with an amount`() {
        assertFalse(
            RelevanceFilter.isLikelyTransactional(
                "445566 is your OTP to debit Rs.500.00 from your account. Do not share this with anyone.",
            ),
        )
    }

    @Test
    fun `one completed debit or credit remains relevant alongside OTP text`() {
        for (body in listOf(
            "OTP 864219 to authorize INR900 purchase. INR61.83 debited from A/c XX8888 to QA STORE. Never share OTP.",
            "OTP 864219 to debit INR900. Rs. 61.83 has been credited to A/c XX8888 from QA STORE. Do not share OTP.",
            "Never share OTP. Your account has been debited by INR61.83.",
            "INR61.83 credited after refund. Verification code 864219 must remain private.",
            "INR61.83 debited from A/c XX8888, never share OTP if anyone asks.",
        )) assertTrue(body, RelevanceFilter.isLikelyTransactional(body))
    }

    @Test
    fun `OTP requests possible events and negated events remain ignored`() {
        for (body in listOf(
            "Your OTP is 864219. Do not share it.",
            "OTP 864219 for a purchase of INR61.83.",
            "OTP 864219. INR61.83 will be debited after authorization.",
            "OTP 864219. INR61.83 would have been debited if authorized.",
            "OTP 864219. Your account will be debited by INR61.83.",
            "OTP 864219. Your account may at a later time be debited by INR61.83.",
            "OTP 864219. Request received from your bank for INR61.83 debited.",
            "OTP 864219. Your account hasn't been credited with INR61.83.",
            "OTP 864219. INR61.83 has not been credited.",
            "OTP 864219. INR61.83 was never debited.",
            "OTP 864219. Was INR61.83 debited?",
            "OTP 864219. If INR61.83 was credited, contact us.",
            "OTP 864219. INR61.83 credited once you authorize payment.",
            "OTP 864219. INR61.83 debited only after you authorize payment.",
            "OTP 864219. Please check whether INR61.83 was debited before proceeding.",
            "OTP 864219 to authorize INR61.83 debited from your account.",
            "OTP 864219. Payment request received for INR61.83.",
            "OTP 864219. LETTERS61.83 credited as reward points.",
            "OTP 864219. Avl Bal INR9000. Your account was debited; amount unavailable.",
            "OTP 864219. INR0 credited to your account.",
            "OTP 864219. Your account was debited by INR61.834.",
        )) assertFalse(body, RelevanceFilter.isLikelyTransactional(body))
    }

    @Test
    fun `multiple completed OTP events are not guessed as one transaction`() {
        assertFalse(RelevanceFilter.isLikelyTransactional(
            "OTP 864219. INR61.83 debited from A/c XX8888. INR62.84 credited to A/c XX8888.",
        ))
        assertFalse(RelevanceFilter.isLikelyTransactional(
            "OTP 864219. INR61.83 debited from A/c XX8888 and INR62.84 debited from A/c XX8888.",
        ))
        assertFalse(RelevanceFilter.isLikelyTransactional("OTP 864219. INR61.83 and INR62.84 debited from your account."))
        assertFalse(RelevanceFilter.isLikelyTransactional("OTP 864219. INR61.83, INR62.84 credited to your account."))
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
                    "Due By: 28-Sep-26. Bill Summary: Plan Rental Rs. 2176.04 Tax Rs. 391.68.",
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

