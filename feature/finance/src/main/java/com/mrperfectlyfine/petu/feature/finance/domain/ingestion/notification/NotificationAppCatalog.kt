package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Launchable apps plus notification sources; no QUERY_ALL_PACKAGES permission. */
@Singleton
class NotificationAppCatalog @Inject constructor(@param:ApplicationContext private val context: Context) {
    val ownPackage: String get() = context.packageName
    fun defaultSmsPackage(): String? = Telephony.Sms.getDefaultSmsPackage(context)

    fun label(packageName: String, fallback: String = packageName): String = try {
        context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(packageName, 0)).toString()
            .ifBlank { fallback }
    } catch (_: PackageManager.NameNotFoundException) { fallback }
    catch (_: SecurityException) { fallback }

    suspend fun apps(observed: List<RawMessageRecord>, saved: List<TrackedNotificationApp>): List<NotificationApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val found = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .associate { it.packageName to NotificationApp(it.packageName, pm.getApplicationLabel(it).toString()) }.toMutableMap()
        val extra = observed.filter { it.sourceId == "notification" }
            .map { it.sender to (it.sourceLabel ?: it.sender) } + saved.map { it.packageName to it.label }
        for ((pkg, fallback) in extra) if (pkg !in found) {
            val installed = try { pm.getApplicationInfo(pkg, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
            found[pkg] = NotificationApp(pkg, label(pkg, fallback), installed)
        }
        found.values.filter { it.packageName != ownPackage }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }
}
