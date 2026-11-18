package com.mrperfectlyfine.petu.feature.nutrition.di

import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import com.mrperfectlyfine.petu.core.ai.task.AiPromptGroup
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition.NutritionMiniApp
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class NutritionMiniAppModule {

    @Binds
    @IntoSet
    abstract fun bindNutritionMiniApp(impl: NutritionMiniApp): MiniApp

    companion object {
        @Provides
        @IntoSet
        fun prompts(): AiPromptGroup = AiPromptGroup(AiMiniApp.NUTRITION, NutritionTasks.all)
    }
}
