package com.example.petu.feature.finance.domain.ai

import com.example.petu.core.ai.task.RoutingPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceTasksTest {
    @Test
    fun `both finance AI tasks follow the selected global model`() {
        assertEquals(RoutingPolicy.DEFAULT, FinanceTasks.extractTitle.routing)
        assertEquals(RoutingPolicy.DEFAULT, FinanceTasks.categorize.routing)
    }
}
