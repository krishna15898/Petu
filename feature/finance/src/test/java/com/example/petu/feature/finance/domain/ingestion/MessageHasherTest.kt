package com.example.petu.feature.finance.domain.ingestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant

class MessageHasherTest {

    private fun message(
        body: String,
        sender: String = "VM-HDFCBK",
        postedAt: Instant = Instant.parse("2026-07-22T10:00:00Z"),
    ) = RawMessage(sourceId = "sms_inbox", sender = sender, body = body, postedAt = postedAt)

    @Test
    fun `the same message hashes identically`() {
        val a = message("Rs.500.00 debited from A/c XX1234 to swiggy@ybl")
        val b = message("Rs.500.00 debited from A/c XX1234 to swiggy@ybl")
        assertEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }

    @Test
    fun `whitespace-only differences still hash identically`() {
        val a = message("Rs.500.00  debited from A/c XX1234")
        val b = message("Rs.500.00 debited from A/c XX1234")
        assertEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }

    @Test
    fun `case differences still hash identically`() {
        val a = message("rs.500.00 DEBITED from a/c xx1234")
        val b = message("RS.500.00 debited FROM A/C XX1234")
        assertEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }

    @Test
    fun `a different amount hashes differently`() {
        val a = message("Rs.500.00 debited from A/c XX1234")
        val b = message("Rs.600.00 debited from A/c XX1234")
        assertNotEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }

    @Test
    fun `the same message on a different day hashes differently`() {
        val a = message("Rs.500.00 debited", postedAt = Instant.parse("2026-07-22T10:00:00Z"))
        val b = message("Rs.500.00 debited", postedAt = Instant.parse("2026-07-23T10:00:00Z"))
        assertNotEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }

    @Test
    fun `the same message on the same day at a different time hashes identically`() {
        val a = message("Rs.500.00 debited", postedAt = Instant.parse("2026-07-22T01:00:00Z"))
        val b = message("Rs.500.00 debited", postedAt = Instant.parse("2026-07-22T23:00:00Z"))
        assertEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }

    @Test
    fun `a different sender hashes differently`() {
        val a = message("Rs.500.00 debited", sender = "VM-HDFCBK")
        val b = message("Rs.500.00 debited", sender = "VM-ICICIB")
        assertNotEquals(MessageHasher.hash(a), MessageHasher.hash(b))
    }
}
