package com.mrperfectlyfine.petu

import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.MealDeletionService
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
