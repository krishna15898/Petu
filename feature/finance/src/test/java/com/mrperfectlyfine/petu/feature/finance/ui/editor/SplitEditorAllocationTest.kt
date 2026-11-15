package com.mrperfectlyfine.petu.feature.finance.ui.editor

import org.junit.Assert.*
import org.junit.Test

class SplitEditorAllocationTest {
    @Test fun `zero entered and auto filled amounts are valid`() {
        assertEquals(listOf(256_772L, 0L), splitEditorAmounts(256_772, listOf(true, true), listOf("2567.72", "513.54")))
        assertEquals(listOf(0L, 256_772L), splitEditorAmounts(256_772, listOf(true, true), listOf("0", "")))
    }

    @Test fun `removing the last person makes the remaining share the full total`() {
        assertEquals(listOf(256_772L, 0L), splitEditorAmounts(256_772, listOf(true, false), listOf("2054.18", "513.54")))
        assertEquals(listOf(0L, 256_772L), splitEditorAmounts(256_772, listOf(false, true), listOf("2054.18", "513.54")))
        assertNull(splitEditorAmounts(256_772, listOf(false, false), listOf("2054.18", "513.54")))
    }

    @Test fun `last included person fills the remainder without consuming removed fields`() {
        assertEquals(listOf(100L, 200L, 0L), splitEditorAmounts(300, listOf(true, true, false), listOf("1", "", "99")))
        assertNull(splitEditorAmounts(300, listOf(true, true), listOf("3.01", "0")))
        assertNull(splitEditorAmounts(300, listOf(true, true), listOf("", "0")))
        assertNull(splitEditorAmounts(Long.MAX_VALUE, listOf(true, true, true), listOf("92233720368547758.07", "1", "0")))
    }

    @Test fun `percentages allow explicit zero but reject blanks negative and wrong totals`() {
        assertEquals(listOf(100, 0), splitEditorPercents(listOf(true, true), listOf("100", "0")))
        assertEquals(listOf(0, 100), splitEditorPercents(listOf(false, true), listOf("50", "100")))
        assertNull(splitEditorPercents(listOf(true, true), listOf("100", "")))
        assertNull(splitEditorPercents(listOf(true, true), listOf("101", "-1")))
        assertNull(splitEditorPercents(listOf(true, true), listOf("0", "0")))
        assertNull(splitEditorPercents(listOf(false, false), listOf("0", "100")))
        assertEquals(listOf(0, 50, 50), splitEditorInitialPercents(listOf(0, 1, 1), 2))
    }
}
