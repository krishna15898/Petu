package com.mrperfectlyfine.petu.feature.nutrition.di

import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition.NutritionMiniApp
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class NutritionMiniAppModule {

    @Binds
    @IntoSet
    abstract fun bindNutritionMiniApp(impl: NutritionMiniApp): MiniApp
}
