package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import android.content.Context
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.core.miniapp.LegacyV1BackupImporter
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.data.model.validate
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class NutritionBackupPayload(
    val meals: List<LoggedMeal>,
    val savedMeals: List<SavedMeal>,
    val targets: List<NutritionTarget>,
    val profile: NutritionProfilePayload,
    val targetCalculation: com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTargetJob? = null,
)

@Serializable
internal data class NutritionProfilePayload(
    val weight: String,
    val height: String,
    val age: String,
    val gender: String,
    val activityLevel: String,
    val goal: String,
)

/**
 * Nutrition's participation in `:core:backup` (see docs/super-app/02-data-and-backup.md).
 * Domain payload v1 covers what v1's ad hoc `AppBackup` JSON was missing: saved
 * meals, meal images, and the profile prefs used for AI target computation.
 */
@Singleton
class NutritionBackupContributor @Inject constructor(
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val localAnalysisScheduler: NutritionLocalAnalysisScheduler,
    private val targetJobs: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetJobs,
    private val targetScheduler: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetScheduler,
    @param:ApplicationContext private val context: Context,
) : BackupContributor, LegacyV1BackupImporter {

    override val domain: String = "nutrition"
    override val version: Int = 7

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val meals = mealLogger.getAllMeals().first()
        val savedMeals = mealLogger.getAllSavedMeals().first()
        val targets = targetRepository.getAllTargets().first()
        val prefs = userPreferencesRepository.userPreferences.first()

        writeImages(meals.mapNotNull { it.imageFileName } + savedMeals.mapNotNull { it.imageUrl }, ctx)

        val payload = NutritionBackupPayload(
            meals = meals,
            savedMeals = savedMeals,
            targets = targets,
            targetCalculation = targetJobs.snapshot(),
            profile = NutritionProfilePayload(
                weight = prefs.weight,
                height = prefs.height,
                age = prefs.age,
                gender = prefs.gender,
                activityLevel = prefs.activityLevel,
                goal = prefs.goal,
            ),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        require(payloadVersion in 1..version)
        val decoded = json.decodeFromJsonElement<NutritionBackupPayload>(payload)
        decoded.targetCalculation?.validate()
        // Validate all remote resource references before any mutation. They remain account-bound
        // in portable archives; credentials and device cleanup intents never enter this payload.
        decoded.meals.forEach { meal ->
            meal.googleHealthLogName?.let(com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource::owner)
            require(meal.googleHealthWriteState == null || meal.googleHealthWriteState.isNotBlank())
        }
        restoreImages(decoded.meals.mapNotNull { it.imageFileName } + decoded.savedMeals.mapNotNull { it.imageUrl }, ctx)
        mealLogger.replaceAll(decoded.meals.map { saved ->
            val meal = saved.copy(fitbitSyncAttemptId = saved.fitbitSyncError?.let { java.util.UUID.randomUUID().toString() })
            if (meal.analysisStatus in setOf(NutritionLocalAnalysisScheduler.STATUS_PENDING,
                    NutritionLocalAnalysisScheduler.STATUS_RUNNING, NutritionLocalAnalysisScheduler.STATUS_FAILED))
                meal.copy(analysisJobId = java.util.UUID.randomUUID().toString(),
                    analysisStatus = if (meal.analysisStatus == NutritionLocalAnalysisScheduler.STATUS_FAILED)
                        NutritionLocalAnalysisScheduler.STATUS_FAILED else NutritionLocalAnalysisScheduler.STATUS_PENDING)
            else meal
        })
        mealLogger.replaceAllSavedMeals(decoded.savedMeals)
        targetRepository.replaceAll(decoded.targets)
        userPreferencesRepository.updateTargetSettingInfo(
            weight = decoded.profile.weight,
            height = decoded.profile.height,
            age = decoded.profile.age,
            gender = decoded.profile.gender,
            activityLevel = decoded.profile.activityLevel,
            goal = decoded.profile.goal,
        )
        targetJobs.restore(decoded.targetCalculation)
        targetScheduler.resumeRestoredPending()
        localAnalysisScheduler.resumeRestoredPending()
    }

    /** Recognizes v1's bare `AppBackup` JSON: `{backupVersion, exportDate, userModelSelection, meals, targets}`. */
    override suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean {
        if ("backupVersion" !in root || "meals" !in root || "targets" !in root) return false
        val meals = json.decodeFromJsonElement<List<LoggedMeal>>(root.getValue("meals"))
        meals.forEach { it.googleHealthLogName?.let(com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource::owner) }
        val targets = json.decodeFromJsonElement<List<NutritionTarget>>(root.getValue("targets"))
        mealLogger.replaceAll(meals)
        targetRepository.replaceAll(targets)
        targetJobs.restore(null)
        // v1 never carried saved meals, images, or profile prefs. Its
        // userModelSelection field belongs to :core:ai, not nutrition - picking
        // that up is :core:ai's own LegacyV1BackupImporter, once P5.3 adds one.
        return true
    }

    private suspend fun writeImages(filenames: List<String>, ctx: BackupWriteContext) {
        filenames.distinct().forEach { filename ->
            val file = File(context.filesDir, "images/$filename")
            if (file.exists()) ctx.putFile("images/$filename", file)
        }
    }

    private suspend fun restoreImages(filenames: List<String>, ctx: BackupReadContext) {
        val imagesDir = File(context.filesDir, "images").apply { mkdirs() }
        filenames.distinct().forEach { filename ->
            val source = ctx.getFile("images/$filename") ?: return@forEach
            source.copyTo(File(imagesDir, filename), overwrite = true)
        }
    }
}
