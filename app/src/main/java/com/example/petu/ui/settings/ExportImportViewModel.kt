package com.example.petu.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.data.local.model.AppBackup
import com.example.petu.domain.repository.MealLogger
import com.example.petu.domain.repository.NutritionTargetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class ExportImportViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    // NOTE: In the next phase, we'll add a StateFlow here to provide UI feedback
    // like "Export successful" or "Error during import".

    /**
     * Fetches all data, serializes it to JSON, and writes it to the user-selected URI.
     */
    fun exportData(uri: Uri) {
        viewModelScope.launch {
            // In a real app, show a loading indicator here.
            try {
                val meals = mealLogger.getAllMeals().first()
                val targets = targetRepository.getAllTargets().first()

                val backup = AppBackup(
                    backupVersion = 1,
                    exportDate = Instant.now().toString(),
                    meals = meals,
                    targets = targets
                )

                // Using a properly configured Json instance
                val json = Json { prettyPrint = true }
                val jsonString = json.encodeToString(backup)

                context.contentResolver.openFileDescriptor(uri, "w")?.use {
                    FileOutputStream(it.fileDescriptor).use { fos ->
                        fos.write(jsonString.toByteArray())
                    }
                }
                // TODO: Update UI with success message
            } catch (e: Exception) {
                e.printStackTrace()
                // TODO: Update UI with error message
            }
        }
    }

    /**
     * Reads a JSON backup file from a URI, and replaces the database content with the file's content.
     */
    fun importData(uri: Uri) {
        viewModelScope.launch {
            // In a real app, show a loading indicator here.
            try {
                val jsonString = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).use { reader ->
                        reader.readText()
                    }
                }

                if (jsonString != null) {
                    val backup = Json.decodeFromString<AppBackup>(jsonString)

                    // TODO: In the next phase, we will implement the logic to clear
                    // existing data and insert the new data within a database transaction.

                    // placeholder for logic to be added
                    // mealRepository.replaceAllMeals(backup.meals)
                    // targetRepository.replaceAllTargets(backup.targets)

                    // TODO: Update UI with success message
                }
            } catch (e: Exception) {
                e.printStackTrace()
                // TODO: Update UI with error message
            }
        }
    }
}