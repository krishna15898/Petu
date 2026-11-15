package com.mrperfectlyfine.petu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuTheme
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.ui.history.CycleEditDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class PeriodEditorIntegrationTest {
    @get:Rule val compose = createComposeRule()
    private val start = LocalDate.of(2026, 11, 2)

    @Test fun savingAnOngoingPeriodRetainsItsAbsentEnd() {
        var saved = false
        var savedEnd: LocalDate? = start
        compose.setContent {
            PetuTheme {
                CycleEditDialog(
                    existing = CycleEntry(id = 1, startDate = start),
                    defaultPeriodLengthDays = 5,
                    today = start.plusDays(12),
                    onDismiss = {},
                    onSave = { date, end -> assertEquals(start, date); savedEnd = end; saved = true },
                )
            }
        }
        compose.onNodeWithText("Set end date").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertTrue(saved); assertNull(savedEnd) }
    }

    @Test fun explicitlySelectingAnEndCompletesAnOngoingPeriod() {
        var savedEnd: LocalDate? = null
        compose.setContent {
            PetuTheme {
                CycleEditDialog(
                    existing = CycleEntry(id = 1, startDate = start),
                    defaultPeriodLengthDays = 5,
                    today = start.plusDays(12),
                    onDismiss = {},
                    onSave = { _, end -> savedEnd = end },
                )
            }
        }
        compose.onNodeWithText("Set end date").performClick()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(start.plusDays(4), savedEnd) }
    }

    @Test fun newPeriodsKeepTheSuggestedDuration() {
        var savedEnd: LocalDate? = null
        compose.setContent {
            PetuTheme {
                CycleEditDialog(
                    existing = null,
                    initialStartDate = start,
                    defaultPeriodLengthDays = 5,
                    today = start.plusDays(12),
                    onDismiss = {},
                    onSave = { _, end -> savedEnd = end },
                )
            }
        }
        compose.onNodeWithText("5 days").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(start.plusDays(4), savedEnd) }
    }

    @Test fun choosingOngoingSurvivesStateRestoration() {
        val restoration = StateRestorationTester(compose)
        var savedEnd: LocalDate? = start
        restoration.setContent {
            PetuTheme {
                CycleEditDialog(
                    existing = CycleEntry(id = 1, startDate = start, endDate = start.plusDays(4)),
                    defaultPeriodLengthDays = 5,
                    today = start.plusDays(12),
                    onDismiss = {},
                    onSave = { _, end -> savedEnd = end },
                )
            }
        }
        compose.onNodeWithText("Period is ongoing").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Set end date").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertNull(savedEnd) }
    }
}
