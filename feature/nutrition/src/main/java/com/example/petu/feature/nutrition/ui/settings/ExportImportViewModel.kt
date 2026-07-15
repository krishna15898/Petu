package com.example.petu.feature.nutrition.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.nutrition.data.model.AppBackup
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.time.Instant
import javax.inject.Inject
import kotlinx.serialization.SerializationException

sealed interface ExportImportUiState {
    data object Idle : ExportImportUiState
    data object InProgress : ExportImportUiState
    data class Success(val message: String) : ExportImportUiState
    data class Error(val message: String) : ExportImportUiState
}

@HiltViewModel
class ExportImportViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<ExportImportUiState>(ExportImportUiState.Idle)
    val uiState = _uiState.asStateFlow()

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    val userPreferences = userPreferencesRepository.userPreferences

    fun exportData(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = ExportImportUiState.InProgress
            try {
                // Fetch all data, including the model preference
                val meals = mealLogger.getAllMeals().first()
                val targets = targetRepository.getAllTargets().first()
                val prefs = userPreferencesRepository.userPreferences.first()

                val backup = AppBackup(
                    backupVersion = 1,
                    exportDate = Instant.now().toString(),
                    userModelSelection = prefs.selectedModelId, // Include preference in backup
                    meals = meals,
                    targets = targets
                )

                val jsonString = json.encodeToString(backup)

                context.contentResolver.openFileDescriptor(uri, "w")?.use {
                    FileOutputStream(it.fileDescriptor).use { fos ->
                        fos.write(jsonString.toByteArray())
                    }
                }
                _uiState.value = ExportImportUiState.Success("Export successful!")
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.value = ExportImportUiState.Error("Export failed: ${e.message}")
            }
        }
    }

    fun importData(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = ExportImportUiState.InProgress
            try {
                val jsonString = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).use { reader ->
                        reader.readText()
                    }
                }

                if (jsonString != null) {
                    val backup = json.decodeFromString<AppBackup>(jsonString)

                    // Restore all data, including the model preference
                    userPreferencesRepository.updateSelectedModel(backup.userModelSelection)
                    mealLogger.replaceAll(backup.meals)
                    targetRepository.replaceAll(backup.targets)

                    _uiState.value = ExportImportUiState.Success("Import successful! All data has been replaced.")
                } else {
                    _uiState.value = ExportImportUiState.Error("Could not read from the selected file.")
                }
            } catch (e: SerializationException) {
                e.printStackTrace()
                _uiState.value = ExportImportUiState.Error("Import failed: The file format is invalid or corrupted.")
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.value = ExportImportUiState.Error("Import failed: An unexpected error occurred.")
            }
        }
    }

    fun resetState() {
        _uiState.value = ExportImportUiState.Idle
    }

    // Add methods to update settings from the UI
    fun onAutoBackupToggled(isEnabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.updateAutoBackupEnabled(isEnabled)
        }
    }

    fun onOverrideToggled(shouldOverride: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.updateShouldOverrideBackup(shouldOverride)
        }
    }

    fun onFolderSelected(uri: Uri) {
        val contentResolver = context.contentResolver
        val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        contentResolver.takePersistableUriPermission(uri, takeFlags)

        viewModelScope.launch {
            userPreferencesRepository.updateBackupFolderUri(uri.toString())
        }
    }
}