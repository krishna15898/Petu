package com.mrperfectlyfine.petu

import androidx.test.platform.app.InstrumentationRegistry
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.MealDeletionService
import dagger.hilt.android.EntryPointAccessors
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Explicit opt-in against a connected test account. Never runs as part of ordinary local/hosted gates. */
class GoogleHealthLiveIntegrationTest {

    @Test fun authorizedAccountCreatesReplacesAndDeletesATemporaryMeal() = runBlocking {
        assumeTrue("Google Health is deferred in this release", com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED)
        assumeTrue("Connect a test Google Health account and opt in with -e googleHealthLive true",
            InstrumentationRegistry.getArguments().getString("googleHealthLive") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val deps = EntryPointAccessors.fromApplication(context, GoogleHealthDebugAccess::class.java)
        assertTrue("Connect Google Health in Petu Settings first", deps.auth().observeLinked().first())
        val createdNames = mutableSetOf<String>()
        var localId: Long? = null
        try {
            val draft = LoggedMeal(foodName = "Petu Google Health sync check", imageFileName = null,
                timestamp = System.currentTimeMillis(), nutrients = listOf(NutrientDetail("Calories", 1.25, "kcal")))
            val id = deps.meals().logMeal(draft); localId = id
            deps.sync().logMealToGoogleHealthIfConnected(draft.copy(id = id), false)
            val first = deps.meals().getMealById(id)!!
            assertNull("Google Health creation failed; inspect the safe per-meal status", first.fitbitSyncError)
            val firstName = requireNotNull(first.googleHealthLogName); createdNames += firstName
            assertRemote(deps.auth(), firstName, 1.25, draft.foodName)
            deps.meals().updateMeal(first.copy(foodName = "Petu Google Health sync check edited",
                nutrients = listOf(NutrientDetail("Calories", 2.5, "kcal"))))
            deps.sync().logMealToGoogleHealthIfConnected(deps.meals().getMealById(id)!!, false)
            val edited = deps.meals().getMealById(id)!!
            assertNull("Google Health replacement failed", edited.fitbitSyncError)
            val replacement = requireNotNull(edited.googleHealthLogName); createdNames += replacement
            assertNotEquals(firstName, replacement)
            assertEquals(404, read(deps.auth(), firstName).first)
            assertRemote(deps.auth(), replacement, 2.5, edited.foodName)
            deps.deletion().delete(id)
            assertNull(deps.meals().getMealById(id))
            withTimeout(120_000) { deps.dao().pendingGoogleHealthDeletions().first { replacement !in it } }
            assertEquals("Background deletion must remove the remote meal", 404, read(deps.auth(), replacement).first)
        } finally {
            // Remove only this test's records; failed remote cleanup remains in the durable outbox.
            localId?.let { id ->
                val retained = deps.meals().getMealById(id)
                retained?.googleHealthLogName?.let(createdNames::add)
                // Keep an uncertain create available for manual review instead of hiding it.
                if (retained?.googleHealthWriteState == null) deps.deletion().delete(id)
            }
            createdNames.forEach { deps.auth().deleteFoodLog(it) }
        }
    }

    private suspend fun assertRemote(auth: GoogleHealthAuthRepository, name: String, kcal: Double, title: String) {
        val (status, body) = read(auth, name)
        assertEquals("Google Health readback failed", 200, status)
        val log = JSONObject(body).getJSONObject("nutritionLog")
        assertEquals(title, log.getString("foodDisplayName"))
        assertEquals(kcal, log.getJSONObject("energy").getDouble("kcal"), .00001)
    }

    private suspend fun read(auth: GoogleHealthAuthRepository, name: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        HealthFoodResource.owner(name)
        val token = requireNotNull(auth.getAccessToken()) { "Reconnect Google Health before the live test" }
        val connection = URL("https://health.googleapis.com/v4/$name").openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 30_000; connection.readTimeout = 30_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            val status = connection.responseCode
            status to if (status == 200) connection.inputStream.bufferedReader().use { it.readText() } else ""
        } finally { connection.disconnect() }
    }
}
