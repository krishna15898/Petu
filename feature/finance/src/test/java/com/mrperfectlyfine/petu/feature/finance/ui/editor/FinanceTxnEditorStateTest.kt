package com.mrperfectlyfine.petu.feature.finance.ui.editor

import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.CategorySource
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class FinanceTxnEditorStateTest {
    private val saved = Txn(id = 1, amountMinor = 15_000, direction = Direction.DEBIT,
        merchant = "SWIGGY", category = Category.OTHER, occurredAt = Instant.EPOCH,
        needsReview = true, aiAnalysisStatus = "RUNNING", aiJobId = "job")
    private val editor = FinanceTxnEditorUiState(txnId = 1, isLoaded = true, amountText = "150",
        merchant = saved.merchant, needsReview = true, aiAnalysisStatus = "RUNNING", aiJobId = "job")

    @Test fun analysisAndReviewWarningsAreMutuallyExclusive() {
        listOf("PENDING", "RUNNING", "FAILED").forEach { status ->
            assertNull(editor.copy(aiAnalysisStatus = status).reviewMessage)
        }
        assertNotNull(editor.copy(aiAnalysisStatus = null).reviewMessage)
    }

    @Test fun runningToFailureStopsSpinnerAndRetainsParsedDetails() {
        val failed = saved.copy(aiAnalysisStatus = "FAILED", aiAnalysisError = "The service is busy.")
        val updated = editor.withAnalysisUpdate(saved, failed)
        assertFalse(updated.isAnalyzing)
        assertEquals("FAILED", updated.aiAnalysisStatus)
        assertEquals(failed.aiAnalysisError, updated.aiAnalysisError)
        assertEquals("150", updated.amountText)
        assertEquals("SWIGGY", updated.merchant)
        assertNull(updated.reviewMessage)
    }

    @Test fun successClearsFailureAndUpdatesUntouchedFields() {
        val failed = saved.copy(aiAnalysisStatus = "FAILED", aiAnalysisError = "Busy")
        val successful = saved.copy(merchant = "Swiggy order", category = Category.FOOD_DELIVERY,
            categorySource = CategorySource.LLM, aiAnalysisStatus = null, aiAnalysisError = null, aiJobId = null)
        val updated = editor.copy(aiAnalysisStatus = "FAILED", aiAnalysisError = "Busy")
            .withAnalysisUpdate(failed, successful)
        assertNull(updated.aiAnalysisStatus)
        assertNull(updated.aiAnalysisError)
        assertEquals(successful.merchant, updated.merchant)
        assertEquals(successful.category, updated.category)
    }

    @Test fun completionKeepsUnsavedUserEdits() {
        val typed = editor.copy(amountText = "125", merchant = "Team lunch", category = Category.SHOPPING,
            categorySource = CategorySource.USER, categoryEdited = true, note = "For colleagues")
        val successful = saved.copy(amountMinor = 20_000, merchant = "Swiggy order", category = Category.FOOD_DELIVERY,
            aiAnalysisStatus = null, aiJobId = null)
        val updated = typed.withAnalysisUpdate(saved, successful)
        assertEquals("125", updated.amountText)
        assertEquals("Team lunch", updated.merchant)
        assertEquals(Category.SHOPPING, updated.category)
        assertEquals(CategorySource.USER, updated.categorySource)
        assertEquals(typed.note, updated.note)
        assertNull(updated.aiAnalysisStatus)
    }

    @Test fun analysisCanReplaceAnUntouchedZeroAmount() {
        val pending = saved.copy(amountMinor = 0)
        val updated = editor.copy(amountText = "0").withAnalysisUpdate(pending, saved.copy(aiAnalysisStatus = null))
        assertEquals("150", updated.amountText)
    }

    @Test fun zeroSharedAmountStillAllowsSavingMetadataButOrdinaryZeroAmountDoesNot() {
        val split = com.mrperfectlyfine.petu.feature.finance.domain.split.SplitInfo(
            groupId = "00000000-0000-0000-0000-000000000003", originalAmountMinor = 100,
            senderDeviceId = "00000000-0000-0000-0000-000000000001", senderName = "You",
            participants = listOf(
                com.mrperfectlyfine.petu.feature.finance.domain.split.SplitPerson("00000000-0000-0000-0000-000000000001", "You", amountMinor = 0),
                com.mrperfectlyfine.petu.feature.finance.domain.split.SplitPerson("00000000-0000-0000-0000-000000000002", "Other", amountMinor = 100)),
        )
        assertTrue(editor.copy(amountText = "0", splitInfo = split).canSave)
        assertFalse(editor.copy(amountText = "0").canSave)
    }
}
