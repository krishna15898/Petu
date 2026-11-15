package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import android.app.Notification
import androidx.core.app.NotificationCompat

/**
 * A messaging app groups multiple notifications from the same sender into one
 * summary notification after the first couple (Android's own stacking/InboxStyle
 * behavior) - the summary's [Notification.EXTRA_TEXT] is often generic ("2 new
 * messages") while the actual per-message content moves to
 * [Notification.EXTRA_TEXT_LINES] or [Notification.EXTRA_BIG_TEXT] instead. Reading
 * only EXTRA_TEXT looks, from the outside, like the listener "stops noticing
 * messages" after the first one or two from the same sender.
 */
internal fun extractNotificationBodies(notification: Notification): List<String> {
    val extras = notification.extras
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
    val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        ?.map { it.toString().trim() }
        ?.filter { it.isNotBlank() }
        .orEmpty()
    val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
    val messagingStyleTexts = messagingStyle?.messages.orEmpty()
        .mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotBlank) }
    val historicMessagingStyleTexts = messagingStyle?.historicMessages.orEmpty()
        .mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotBlank) }

    // Grouped SMS/notification summaries can contain several distinct messages.
    // Persist each message independently so one newly-arrived transaction cannot
    // be hidden inside a single concatenated summary record. Some messaging apps
    // also include recent historic lines; hash de-duplication makes harvesting
    // those safe and can recover a message that never arrived as its own card.
    val groupedMessages = (messagingStyleTexts + historicMessagingStyleTexts + textLines).distinct()
    if (groupedMessages.isNotEmpty()) {
        return groupedMessages
    }

    val content = (
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        ).orEmpty().trim()
    val body = if (title.isNotBlank() && content.isNotBlank()) "$title: $content" else content.ifBlank { title }
    return listOfNotNull(body.takeIf { it.isNotBlank() })
}
