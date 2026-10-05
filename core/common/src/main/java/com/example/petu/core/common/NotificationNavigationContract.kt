package com.example.petu.core.common

/**
 * Extras used by feature notifications to reopen the exact Petu screen they belong to.
 * Kept in :core:common so feature workers do not depend on the :app module.
 */
object NotificationNavigationContract {
    const val EXTRA_TARGET = "petu.notification.target"
    const val EXTRA_ENTITY_ID = "petu.notification.entity_id"

    const val TARGET_FINANCE_TRANSACTION = "finance_transaction"
    const val TARGET_NUTRITION_MEAL = "nutrition_meal"
}
