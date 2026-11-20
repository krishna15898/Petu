package com.mrperfectlyfine.petu.feature.finance.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object FinanceHomeRoute

@Serializable object FinanceSettlementsRoute

@Serializable data class FinanceTransactionsRoute(val category: String? = null, val month: String? = null)

@Serializable data class FinanceTxnEditorRoute(val txnId: Long? = null)

@Serializable object FinanceSourcesRoute

@Serializable object FinanceTrackedAppsRoute

@Serializable object FinanceAddTrackedAppsRoute

@Serializable object FinanceCapturedMessagesRoute

@Serializable object FinancePeopleRoute

@Serializable object FinanceCategoriesRoute

@Serializable object FinanceAccountsRoute

@Serializable data class FinanceAnalysisRulesRoute(val ruleId: String? = null, val previewId: String? = null, val appliedTxnId: Long? = null)
