package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class NotificationTrackingPattern(
    val id: String,
    val sourceId: String,
    val sender: String,
    val appLabel: String,
    val format: String,
    val createdAtEpochMs: Long,
)

object NotificationTrackingPatterns {
    fun from(record: RawMessageRecord, now: Long = System.currentTimeMillis()): NotificationTrackingPattern {
        val message = RawMessage(sourceId = record.sourceId, sender = record.sender, sourceLabel = record.sourceLabel ?: record.sender, body = record.body, postedAt = record.postedAt)
        return NotificationTrackingPattern(UUID.randomUUID().toString(), record.sourceId, record.sender,
            record.sourceLabel ?: record.sender,
            AnalysisRules.formatFor(message, TemplateParser.parse(message), generalizeMerchant = true), now)
            .also { validate(listOf(it)) }
    }
    fun matches(pattern: NotificationTrackingPattern, message: RawMessage): Boolean =
        pattern.sourceId == message.sourceId && pattern.sender == message.sender &&
            message.postedAt.toEpochMilli() >= pattern.createdAtEpochMs &&
            AnalysisRules.formatFor(message, TemplateParser.parse(message), pattern.format.contains("{merchant}")) == pattern.format

    fun validate(patterns: List<NotificationTrackingPattern>) {
        require(patterns.map { it.id }.distinct().size == patterns.size) { "Duplicate saved tracking formats." }
        require(patterns.all { it.id.isNotBlank() && it.sourceId.isNotBlank() && it.sender.isNotBlank() &&
            it.appLabel.isNotBlank() && it.format.isNotBlank() && it.format.length <= 8000 && it.createdAtEpochMs > 0 }) {
            "Invalid saved notification format."
        }
        require(patterns.distinctBy { Triple(it.sourceId, it.sender, it.format) }.size == patterns.size) { "Duplicate saved tracking formats." }
    }
}
