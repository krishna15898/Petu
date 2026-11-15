package com.mrperfectlyfine.petu.core.miniapp

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest

/** Periodic background work a mini-app needs scheduled at startup (see [MiniApp.workers]). */
data class WorkerRegistration(
    val uniqueName: String,         // "<appId>.<worker>", e.g. "example.maintenance"
    val request: () -> PeriodicWorkRequest,
    val policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP,
)
