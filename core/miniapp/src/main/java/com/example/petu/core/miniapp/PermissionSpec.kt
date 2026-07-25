package com.example.petu.core.miniapp

/** A special (non-manifest-permission) access grant a mini-app can request. */
enum class SpecialAccess {
    /** Exact alarm scheduling (`AlarmManager.setExactAndAllowWhileIdle`) on API 31+. */
    SCHEDULE_EXACT_ALARM,

    /**
     * Notification access (`NotificationListenerService`), granted via a system
     * settings screen rather than an in-app dialog - see
     * docs/super-app/adr/ADR-005-transaction-ingestion.md.
     */
    NOTIFICATION_LISTENER,
}

/**
 * A runtime permission or special access a mini-app uses (see
 * [MiniApp.requiredPermissions]). Requested lazily by the shared permission UI, on
 * first entry into the owning app - never all at startup.
 */
data class PermissionSpec(
    val permission: String?,                  // manifest permission, or null for special access
    val specialAccess: SpecialAccess? = null,
    val rationale: String,                     // shown by the shared permission UI
)
