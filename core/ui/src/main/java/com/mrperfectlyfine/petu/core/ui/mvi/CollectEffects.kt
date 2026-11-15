package com.mrperfectlyfine.petu.core.ui.mvi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
fun <S : Any, E : Any> CollectEffects(viewModel: PetuViewModel<S, E>, onEffect: (E) -> Unit) {
    LaunchedEffect(viewModel) {
        viewModel.effects.collect(onEffect)
    }
}
