package com.example.petu.feature.finance.domain.ingestion

import java.security.MessageDigest
import java.time.temporal.ChronoUnit

/**
 * sha256(sender + normalized body + day bucket) - the ADR-005 dedupe anchor. Two captures
 * of the same real message (e.g. a notification redelivered after the listener rebinds)
 * hash identically and get rejected by [com.example.petu.feature.finance.data.db.RawMessageDao]'s
 * unique index; two different real transactions essentially never collide.
 */
object MessageHasher {
    fun hash(message: RawMessage): String {
        val dayBucket = message.postedAt.truncatedTo(ChronoUnit.DAYS).epochSecond
        val normalizedBody = message.body.trim().lowercase().replace(Regex("\\s+"), " ")
        val raw = "${message.sender}|$normalizedBody|$dayBucket"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
