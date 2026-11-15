package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import java.security.MessageDigest
import java.time.temporal.ChronoUnit

/**
 * sha256(sender + normalized body + day bucket) - the ADR-005 dedupe anchor. Two captures
 * of the same real message (e.g. a notification redelivered after the listener rebinds)
 * hash identically and get rejected by [com.mrperfectlyfine.petu.feature.finance.data.db.RawMessageDao]'s
 * unique index. Bodyless notifications instead use Android's key and precise posting
 * time, so the shared unavailable-text placeholder does not collapse distinct events.
 */
object MessageHasher {
    fun hash(message: RawMessage): String {
        val dayBucket = message.postedAt.truncatedTo(ChronoUnit.DAYS).epochSecond
        val normalizedBody = message.body.trim().lowercase().replace(Regex("\\s+"), " ")
        val raw = message.notificationKey?.let { key ->
            "notification-event-v1|${message.sender}|$key|${message.postedAt.toEpochMilli()}"
        } ?: "${message.sender}|$normalizedBody|$dayBucket"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
