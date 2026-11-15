package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import kotlinx.serialization.Serializable

@Serializable
data class TrackedNotificationApp(val packageName: String, val label: String, val enabled: Boolean = true)

data class NotificationApp(val packageName: String, val label: String, val installed: Boolean = true)

object NotificationAppTracking {
    private val financeWords = Regex("(?i)\\b(bank|banking|upi|wallet|finance|financial|payments|credit|investments|trading|brokerage)\\b")
    fun financeDefault(packageName: String, label: String): Boolean =
        packageName in NotificationSenderAllowlist.packages || financeWords.containsMatchIn(label)

    fun enabled(packageName: String, label: String, defaultSmsPackage: String?, saved: List<TrackedNotificationApp>): Boolean =
        saved.firstOrNull { it.packageName == packageName }?.enabled
            ?: (packageName == defaultSmsPackage || financeDefault(packageName, label))

    fun validate(saved: List<TrackedNotificationApp>) {
        require(saved.map { it.packageName }.distinct().size == saved.size) { "Duplicate tracked apps." }
        require(saved.all { it.packageName.matches(Regex("[A-Za-z][A-Za-z0-9_.]{0,254}")) &&
            it.label.isNotBlank() && it.label.length <= 512 }) { "Invalid tracked app." }
    }
}
