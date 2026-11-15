package com.mrperfectlyfine.petu.feature.finance.domain.ai

import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import javax.inject.Inject

/**
 * Categorizes an unseen merchant via the LLM. A narrow seam over [LlmService] (rather
 * than [IngestPipeline][com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestPipeline]
 * depending on it directly) so pipeline tests can fake this without touching `:core:ai`
 * at all.
 */
interface FinanceCategorizer {
    /**
     * [messageBody] is the full raw message - passed alongside [merchantRaw] (not
     * instead of it) because the regex-guessed merchant is sometimes just a wallet/
     * account descriptor with zero categorization signal (e.g. "your paytm wallet" for
     * "...debited from your paytm wallet...for irctc train booking") - the actual
     * purpose usually only shows up in the full text. Returns null on any failure (no
     * key, privacy-blocked, unparseable, ...) - callers fall back to [Category.OTHER],
     * never fail the ingest over this.
     */
    suspend fun categorize(merchantRaw: String, messageBody: String): Category?
}

class LlmFinanceCategorizer @Inject constructor(
    private val llmService: LlmService,
) : FinanceCategorizer {

    override suspend fun categorize(merchantRaw: String, messageBody: String): Category? {
        val result = llmService.execute(
            task = FinanceTasks.categorize,
            system = FinancePrompts.categorizeSystem(),
            parts = listOf(
                LlmPart.Text(
                    "Merchant/transaction description (regex-guessed, may be uninformative): \"$merchantRaw\"\n" +
                        "Full original message: \"$messageBody\"",
                ),
            ),
        )
        return when (result) {
            // Trimmed/uppercased match, not exact-only: local structured output is
            // prompt-only/best-effort (no grammar-constrained decoding yet), so a stray
            // "food_delivery" or trailing whitespace shouldn't fall all the way to OTHER.
            is AppResult.Success -> {
                val normalized = result.value.category.trim().uppercase()
                Category.entries.find { it.name == normalized }
            }
            is AppResult.Failure -> null
        }
    }
}
