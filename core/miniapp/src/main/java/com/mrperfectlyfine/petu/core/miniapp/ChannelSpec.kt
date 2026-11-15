package com.mrperfectlyfine.petu.core.miniapp

/** A notification channel a mini-app needs registered at startup (see [MiniApp.notificationChannels]). */
data class ChannelSpec(
    val id: String,                 // "<appId>.<channel>", e.g. "nutrition.analysis"
    val name: String,               // shown in system notification settings
    val importance: Int,            // NotificationManager.IMPORTANCE_*
    val description: String? = null,
)
