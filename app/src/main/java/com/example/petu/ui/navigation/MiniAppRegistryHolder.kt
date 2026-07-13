package com.example.petu.ui.navigation

import androidx.lifecycle.ViewModel
import com.example.petu.core.miniapp.MiniAppRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Thin Hilt entry point so the top-level NavHost composable can read the mini-app registry. */
@HiltViewModel
class MiniAppRegistryHolder @Inject constructor(
    val registry: MiniAppRegistry,
) : ViewModel()
