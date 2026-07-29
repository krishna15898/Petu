package com.example.petu.feature.nutrition.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.petu.core.integrations.fitbit.FitbitConnectLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class NutritionSettingsViewModel @Inject constructor(
    private val fitbitConnectLauncher: FitbitConnectLauncher,
) : ViewModel() {

    fun connectFitbit(context: Context) {
        fitbitConnectLauncher.launch(context)
    }
}
