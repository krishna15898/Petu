package com.example.petu.feature.finance.domain.ai

import com.example.petu.core.ai.task.RoutingPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceTasksTest {
    @Test
    fun `finance AI tasks honor the selected model`() {
        listOf(FinanceTasks.categorize, FinanceTasks.extractTitle, FinanceTasks.analyzeRule).forEach {
            assertEquals(RoutingPolicy.DEFAULT, it.routing)
            assertEquals(com.example.petu.core.ai.settings.AiMiniApp.SPENDS, it.miniApp)
        }
    }
}
