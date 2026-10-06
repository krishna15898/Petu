package com.example.petu.core.common

/**
 * Cross-module contract used by notifications to tell the shell which mini app to open.
 * Feature modules cannot depend on the app module/MainActivity, so notifications attach
 * this extra to the package launch intent instead.
 */
const val EXTRA_NOTIFICATION_MINI_APP = "com.example.petu.extra.NOTIFICATION_MINI_APP"

const val NOTIFICATION_TARGET_NUTRITION = "nutrition"
const val NOTIFICATION_TARGET_FINANCE = "finance"
const val NOTIFICATION_TARGET_PERIOD = "period"
