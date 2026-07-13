package com.example.petu.ui.nutrition

import com.example.petu.core.miniapp.MiniApp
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
