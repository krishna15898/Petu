package com.example.petu.feature.investments.domain.ingestion

import java.security.MessageDigest
import java.time.temporal.ChronoUnit

/**
 * sha256(sender + normalized body + day bucket) - the dedupe anchor for
 * [com.example.petu.feature.investments.data.model.CapturedMessageRecord] (PR5).
 * Two captures of the same real message hash identically and get rejected by the
 * DAO's unique index; two different real messages essentially never collide.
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
