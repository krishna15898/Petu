package com.mrperfectlyfine.petu.feature.finance.domain.rules

import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTasks
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinancePrompts
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class RuleAnalysisServiceTest {
    @Test fun providerCompatibleScalarResponseIgnoresUnselectedEmptyValues() = runBlocking {
        // Gemini's responseSchema uses scalar type enums rather than JSON Schema unions.
        val properties = FinanceTasks.analyzeRule.jsonSchema!!.getValue("properties").jsonObject
        assertTrue(properties.values.all { it.jsonObject["type"] is JsonPrimitive })
        val response = AnalysisRules.json.decodeFromString(FinanceTasks.analyzeRule.serializer,
            """{"title":"","category":"Office meals","amountMinor":0,"direction":""}""")
        val rule = AnalysisRule(id = "rule", name = "Swiggy", matchText = "example",
            fields = "category", prompt = "Choose a category for each new message.", exampleMessage = "Paid INR 680 to SWIGGY.")
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("model"), eq(FinanceTasks.analyzeRule), eq(FinancePrompts.savedRuleInstructions(rule.prompt)), any()))
            .thenReturn(AppResult.Success(response))
        val raw = rule.exampleRawMessage()
        val result = RuleAnalysisService(llm).analyze(rule, raw, TemplateParser.parse(raw), "model")
        assertEquals(RuleAnalysisResult(category = "Office meals"), (result as AppResult.Success).value)
    }

    @Test fun exactSavedPromptAndPinnedModelAreUsedWithFieldPrecedence() = runBlocking {
        val rule = AnalysisRule(id = "rule", name = "Swiggy", matchText = "example",
            fields = "title,amount", prompt = "Title: Office lunch\nAmount field: 2\nCustom instructions remain visible.\nAccount: Private wallet",
            exampleMessage = "Balance INR 9000. Paid INR 680 to SWIGGY.")
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("chosen-model"), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Success(RuleAnalysisResult("Unexpected title", "OTHER", 900_000, "CREDIT")))
        val raw = rule.exampleRawMessage()
        val result = RuleAnalysisService(llm).analyze(rule, raw, TemplateParser.parse(raw), "chosen-model")
        val value = (result as AppResult.Success).value
        assertEquals("Office lunch", value.title)
        assertEquals(68_000L, value.amountMinor)
        assertNull(value.category)
        assertNull(value.direction)
        val system = argumentCaptor<String>()
        val parts = argumentCaptor<List<LlmPart>>()
        verify(llm).executeWithModelId(eq("chosen-model"), eq(FinanceTasks.analyzeRule), system.capture(), parts.capture())
        assertTrue(FinanceTasks.analyzeRule.prompt!!.outputRules.contains("150.50")) // Base amount-unit instruction accompanies the editable prompt.
        assertTrue(system.firstValue.endsWith(rule.prompt.substringBefore("\nAccount:")))
        assertTrue("Private wallet" !in system.firstValue)
        val request = (parts.firstValue.single() as LlmPart.Text).text
        assertTrue(request.contains("Matching message format:\n${rule.matchText}"))
        assertTrue(request.contains("Original message:\n${raw.body}"))
        Unit
    }

    @Test fun freeTextPromptMustProduceAllSelectedFields() = runBlocking {
        val rule = AnalysisRule(id = "rule", name = "Swiggy", matchText = "example",
            fields = "title,category", prompt = "Extract a title and category.", exampleMessage = "Paid INR 680 to SWIGGY.")
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("model"), eq(FinanceTasks.analyzeRule), eq(FinancePrompts.savedRuleInstructions(rule.prompt)), any()))
            .thenReturn(AppResult.Success(RuleAnalysisResult(title = "Swiggy")))
        val raw = rule.exampleRawMessage()
        assertTrue(RuleAnalysisService(llm).analyze(rule, raw, TemplateParser.parse(raw), "model") is AppResult.Failure)
    }
}
