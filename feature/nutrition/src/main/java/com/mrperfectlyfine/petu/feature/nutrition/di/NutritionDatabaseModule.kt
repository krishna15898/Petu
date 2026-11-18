package com.mrperfectlyfine.petu.feature.nutrition.di

import android.content.Context
import com.mrperfectlyfine.petu.core.database.buildPetuDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_1_2
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_2_3
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_3_4
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_4_5
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_5_6
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_6_7
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_7_8
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_10_11
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_11_12
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_9_10
import com.mrperfectlyfine.petu.feature.nutrition.data.db.MIGRATION_8_9
import com.mrperfectlyfine.petu.feature.nutrition.data.db.NutritionTargetDao
import com.mrperfectlyfine.petu.feature.nutrition.data.db.SavedMealDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NutritionDatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        context.buildPetuDatabase(
            "petu_database",
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
        )

    @Provides
    @Singleton
    fun provideLoggedMealDao(appDatabase: AppDatabase): LoggedMealDao = appDatabase.loggedMealDao()

    @Provides
    @Singleton
    fun provideSavedMealDao(appDatabase: AppDatabase): SavedMealDao = appDatabase.savedMealDao()

    @Provides
    @Singleton
    fun provideNutritionTargetDao(appDatabase: AppDatabase): NutritionTargetDao = appDatabase.nutritionTargetDao()
}
