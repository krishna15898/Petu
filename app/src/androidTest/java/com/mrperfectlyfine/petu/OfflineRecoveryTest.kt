package com.mrperfectlyfine.petu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuTheme
import com.mrperfectlyfine.petu.feature.finance.data.model.AccountType
import com.mrperfectlyfine.petu.feature.finance.ui.components.FinanceAccountDialog
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.MealItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineRecoveryTest {
    @get:Rule val compose = createComposeRule()

    @Test fun accountCreationRetainsDraftWithoutSubmittingOnRestoration() {
        val saved = mutableListOf<Pair<String, AccountType>>()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PetuTheme {
                FinanceAccountDialog(
                    saving = false,
                    error = null,
                    onDismiss = {},
                    onSave = { name, type -> saved.add(name to type) },
                )
            }
        }
        compose.onNodeWithText("Create").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("Travel")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Travel").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, saved.size) }
        compose.onNodeWithText("Create").performClick()
        compose.runOnIdle { assertEquals(listOf("Travel" to AccountType.WALLET), saved) }
    }

    @Test fun failedMealRequiresExplicitRetryAfterRestoration() {
        val meal = LoggedMeal(
            foodName = "Toast",
            imageFileName = null,
            timestamp = 1000L,
            nutrients = emptyList(),
            analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
            analysisError = "No connection",
        )
        val actions = mutableListOf<String>()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PetuTheme {
                MealItem(
                    meal = meal,
                    onClick = { actions.add("open") },
                    onRetry = { actions.add("retry") },
                    onDelete = { actions.add("delete") },
                )
            }
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("No connection").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, actions.size) }
        compose.onNodeWithContentDescription("Retry AI analysis").performClick()
        compose.runOnIdle { assertEquals(listOf("retry"), actions) }
    }
}
