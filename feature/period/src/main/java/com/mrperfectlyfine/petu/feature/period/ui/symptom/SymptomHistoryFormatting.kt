package com.mrperfectlyfine.petu.feature.period.ui.symptom

import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag

/** Keeps every distinct saved note visible, including older duplicate-tag rows. */
internal fun formatSymptomHistorySubtitle(logs: List<SymptomLog>): String {
    val tags = logs.map { it.tag }.distinct().joinToString(", ") { it.displayLabel() }
    val notes = distinctSymptomNotes(logs)
    if (notes.size <= 1) return tags + (notes.firstOrNull()?.let { " · $it" } ?: "")

    return buildString {
        append(tags)
        notes.forEach { note ->
            val noteTags = logs.filter { it.note == note }.map { it.tag }.distinct()
            append('\n')
            append(noteTags.joinToString(", ") { it.displayLabel() })
            append(": ")
            append(note)
        }
    }
}

internal fun hasDistinctSymptomNotes(logs: List<SymptomLog>): Boolean =
    distinctSymptomNotes(logs).size > 1

private fun distinctSymptomNotes(logs: List<SymptomLog>): List<String> =
    logs.mapNotNull { it.note?.takeUnless(String::isBlank) }.distinct()

internal fun SymptomTag.displayLabel(): String =
    name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
