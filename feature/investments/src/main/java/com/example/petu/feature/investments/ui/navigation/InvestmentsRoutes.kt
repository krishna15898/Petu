package com.example.petu.feature.investments.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object InvestmentsHomeRoute

@Serializable data class InstrumentEditorRoute(val instrumentId: Long? = null)

@Serializable data class LiabilityEditorRoute(val liabilityId: Long? = null)
