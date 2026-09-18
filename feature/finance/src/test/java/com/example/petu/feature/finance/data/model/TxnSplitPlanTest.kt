package com.example.petu.feature.finance.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TxnSplitPlanTest {

    @Test
    fun `one nearby peer defaults to fifty fifty`() {
        val plan = equalSplitPlan(listOf("peer-1" to "Petu on Pixel"))

        assertEquals(50, plan.selfPercent)
        assertEquals(1, plan.peers.size)
        assertEquals(50, plan.peers.single().percent)
    }

    @Test
    fun `integer remainder stays with payer`() {
        val plan = equalSplitPlan(
            listOf(
                "peer-1" to "Petu on Pixel",
                "peer-2" to "Petu on Galaxy",
            ),
        )

        assertEquals(34, plan.selfPercent)
        assertEquals(listOf(33, 33), plan.peers.map { it.percent })
        assertEquals(100, plan.selfPercent + plan.peers.sumOf { it.percent })
    }

    @Test
    fun `split plan codec round trips`() {
        val plan = equalSplitPlan(listOf("peer-1" to "Petu on Pixel"))
        val decoded = TxnSplitCodec.decode(TxnSplitCodec.encode(plan))

        assertEquals(plan, decoded)
    }
}
