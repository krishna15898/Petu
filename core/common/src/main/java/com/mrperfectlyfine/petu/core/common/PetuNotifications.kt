package com.mrperfectlyfine.petu.core.common

import android.app.Notification
import android.app.PendingIntent
import android.content.Context

/** Keeps user-specific notification content out of Android's redacted view. */
fun privatePetuNotification(
    context: Context,
    channelId: String,
    contentIntent: PendingIntent,
): Notification.Builder {
    val publicVersion = Notification.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_petu_notification)
        .setContentTitle(context.getString(R.string.petu_private_notification_title))
        .setContentText(context.getString(R.string.petu_private_notification_text))
        .setContentIntent(contentIntent)
        .build()
    return Notification.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_petu_notification)
        .setContentIntent(contentIntent)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setPublicVersion(publicVersion)
}
