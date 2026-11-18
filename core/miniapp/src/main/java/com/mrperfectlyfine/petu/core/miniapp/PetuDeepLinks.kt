package com.mrperfectlyfine.petu.core.miniapp

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mrperfectlyfine.petu.core.common.petuInstallation

/** Shared custom-scheme deep links used by feature notifications. */
object PetuDeepLinks {
    const val SCHEME = "petu"

    fun notificationPendingIntent(
        context: Context,
        uri: Uri,
        requestCode: Int,
    ): PendingIntent {
        val installedUri = uri.buildUpon().scheme(context.petuInstallation.linkScheme).build()
        val intent = Intent(Intent.ACTION_VIEW, installedUri).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
