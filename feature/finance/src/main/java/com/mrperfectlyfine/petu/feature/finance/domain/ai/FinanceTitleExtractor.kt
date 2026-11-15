package com.mrperfectlyfine.petu.feature.finance.domain.ai

import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.common.AppResult
import javax.inject.Inject

/**
 * Extracts a clean, human-readable transaction title (e.g. "Salary", "Uber", "Odyssey
 * Movie Ticket") from a raw message body via the LLM. A narrow seam over [LlmService]
 * (mirroring [FinanceCategorizer]) so pipeline tests can fake this without touching
 * `:core:ai` at all.
 */
interface FinanceTitleExtractor {
    /** Returns null on any failure (no key, unavailable model, unparseable, ...) - callers fall back to the regex-parsed merchant, never fail the ingest over this. */
    suspend fun extractTitle(messageBody: String, merchantHint: String?): String?
}

class LlmFinanceTitleExtractor @Inject constructor(
    private val llmService: LlmService,
) : FinanceTitleExtractor {

    override suspend fun extractTitle(messageBody: String, merchantHint: String?): String? {
        val hintLine = merchantHint?.let {
            "\nA regex pass guessed the merchant/counterparty might be: \"$it\" (could be wrong or just an account descriptor)."
        }.orEmpty()
        val result = llmService.execute(
            task = FinanceTasks.extractTitle,
            system = FinancePrompts.extractTitleSystem(),
            parts = listOf(LlmPart.Text("Transaction message: \"$messageBody\"$hintLine")),
        )
        return when (result) {
            is AppResult.Success -> result.value.title.trim().takeIf { it.isNotBlank() }
            is AppResult.Failure -> null
        }
    }
}
