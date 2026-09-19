package com.example.petu.feature.finance.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object FinanceHomeRoute

@Serializable object FinanceTransactionsRoute

@Serializable data class FinanceTxnEditorRoute(val txnId: Long? = null)

@Serializable object FinanceSourcesRoute

@Serializable object FinancePeopleRoute

@Serializable object FinanceProfileRoute
