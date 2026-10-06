package com.example.petu.core.common.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URI
import java.net.URISyntaxException

/** Shared notification transport; the app shell maps these destinations to typed routes. */
object NotificationNavigation {
    fun parse(uri: String?): NotificationDestination? {
        if (uri == null) return null
        val parsed = try {
            URI(uri)
        } catch (_: URISyntaxException) {
            return null
        }
        if (parsed.scheme != "petu" || parsed.rawQuery != null || parsed.rawFragment != null) return null

        return when (parsed.rawAuthority) {
            "finance" -> when {
                parsed.rawPath == "/sharing" -> NotificationDestination.NearbySharing
                else -> recordId(parsed.rawPath, "/transaction/")?.let { NotificationDestination.Transaction(it) }
            }
            "nutrition" -> recordId(parsed.rawPath, "/meal/")?.let { NotificationDestination.Meal(it) }
            "todo" -> recordId(parsed.rawPath, "/task/")?.let { NotificationDestination.Task(it) }
            "settings" -> if (parsed.rawPath == "/models") NotificationDestination.ModelSettings else null
            else -> null
        }
    }

    fun uri(destination: NotificationDestination): String = when (destination) {
        is NotificationDestination.Transaction -> "petu://finance/transaction/${destination.id}"
        is NotificationDestination.Meal -> "petu://nutrition/meal/${destination.id}"
        is NotificationDestination.Task -> "petu://todo/task/${destination.id}"
        NotificationDestination.ModelSettings -> "petu://settings/models"
        NotificationDestination.NearbySharing -> "petu://finance/sharing"
    }

    fun pendingIntent(context: Context, destination: NotificationDestination): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.action = Intent.ACTION_VIEW
        // Intent data participates in PendingIntent identity. Extras alone would let
        // another record replace the target of an already posted notification.
        launch.data = Uri.parse(uri(destination))
        launch.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        return PendingIntent.getActivity(
            context,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun recordId(path: String?, prefix: String): Long? {
        if (path == null || !path.startsWith(prefix)) return null
        val rawId = path.removePrefix(prefix)
        if (rawId.isEmpty() || rawId.any { it !in '0'..'9' }) return null
        return rawId.toLongOrNull()?.takeIf { it > 0 }
    }
}
