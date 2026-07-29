package com.example.petu.feature.investments.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object InvestmentsHomeRoute

/**
 * [prefillType]/[prefillIdentifier]/[prefillAmountMinor]/[prefillCapturedMessageId] are
 * only used when [instrumentId] is null - "add as new, prefilled" from a Pending Matches
 * row. [prefillType] is [com.example.petu.feature.investments.data.model.InstrumentType.name],
 * not the enum itself - navigation route args are kept to primitives only, the same as
 * every other route in this file, rather than relying on kotlinx.serialization's
 * unverified (no local build exists) support for custom enum route arguments.
 */
@Serializable data class InstrumentEditorRoute(
    val instrumentId: Long? = null,
    val prefillType: String? = null,
    val prefillIdentifier: String? = null,
    val prefillAmountMinor: Long? = null,
    val prefillCapturedMessageId: Long? = null,
)

@Serializable data class LiabilityEditorRoute(val liabilityId: Long? = null)

@Serializable object InvestmentsPendingMatchesRoute

@Serializable object InvestmentsSourcesRoute
