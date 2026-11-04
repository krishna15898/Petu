package com.example.petu

import com.example.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.example.petu.feature.nutrition.data.db.LoggedMealDao
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.example.petu.feature.nutrition.domain.service.MealDeletionService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Debug-only bridge for the explicit real-account instrumentation check. */
@EntryPoint @InstallIn(SingletonComponent::class)
interface GoogleHealthDebugAccess {
    fun auth(): GoogleHealthAuthRepository
    fun sync(): GoogleHealthLogService
    fun meals(): MealLogger
    fun deletion(): MealDeletionService
    fun dao(): LoggedMealDao
}
