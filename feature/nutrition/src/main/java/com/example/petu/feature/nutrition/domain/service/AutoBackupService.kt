package com.example.petu.feature.nutrition.domain.service

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.example.petu.feature.nutrition.data.model.AppBackup
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.net.toUri

@Singleton
class AutoBackupService @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository,
    @ApplicationContext private val context: Context
) {

    suspend fun triggerAutoBackup() {
        val prefs = userPreferencesRepository.userPreferences.first()

        // Simplified check: only proceed if auto-backup is enabled AND a folder has been chosen.
        if (!prefs.isAutoBackupEnabled || prefs.backupFolderUri == null) {
            return
        }

        try {
            val folderUri = prefs.backupFolderUri.toUri()
            val dir = DocumentFile.fromTreeUri(context, folderUri)

            if (dir == null || !dir.canWrite()) {
                // If we can't write, we simply fail silently for now.
                // The UI will warn the user that no valid folder is selected.
                return
            }

            // ... (rest of the backup logic remains the same)
            val meals = mealLogger.getAllMeals().first()
            val targets = targetRepository.getAllTargets().first()
            val backup = AppBackup(
                backupVersion = 1,
                exportDate = Instant.now().toString(),
                userModelSelection = prefs.selectedModelId,
                meals = meals,
                targets = targets
            )
            val jsonString = Json { prettyPrint = true }.encodeToString(backup)
            val fileName = if (prefs.shouldOverrideBackup) "petu_auto_backup.json" else "petu_backup_${SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())}.json"
            val file = dir.findFile(fileName) ?: dir.createFile("application/json", fileName)
            if (file != null) {
                context.contentResolver.openOutputStream(file.uri)?.use { it.write(jsonString.toByteArray()) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}