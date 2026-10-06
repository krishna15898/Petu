package com.example.petu.core.common.notification

/** Notification targets contain identifiers only; user content stays in its owning feature. */
sealed interface NotificationDestination {
    data class Transaction(val id: Long) : NotificationDestination {
        init { require(id > 0) }
    }

    data class Meal(val id: Long) : NotificationDestination {
        init { require(id > 0) }
    }

    data class Task(val id: Long) : NotificationDestination {
        init { require(id > 0) }
    }

    data object ModelSettings : NotificationDestination
    data object NearbySharing : NotificationDestination
}
