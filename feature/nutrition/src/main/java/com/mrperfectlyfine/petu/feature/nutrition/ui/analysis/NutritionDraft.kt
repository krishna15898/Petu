package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.serialization.Serializable
import java.math.BigDecimal

/** Keep editing text (including '1.' and empty input) separate from saved numeric values. */
@Serializable
internal data class NutritionDraft(val name: String, val rows: List<NutritionDraftRow>) {
    fun parsedOrNull(): ParsedNutritionResponse? {
        if (name.isBlank() || rows.isEmpty()) return null
        val nutrients = rows.map { row ->
            NutrientDetail(
                row.name,
                parseNutrientAmount(row.text) ?: return null,
                canonicalUnit(row.name, row.unit),
            )
        }
        return ParsedNutritionResponse(name.trim(), nutrients)
    }
    companion object {
        fun from(response: ParsedNutritionResponse) = NutritionDraft(
            response.foodName,
            response.nutrients.map {
                NutritionDraftRow(
                    it.name,
                    formatNutrientAmount(it.amount),
                    canonicalUnit(it.name, it.unit),
                )
            },
        )
    }
}
@Serializable
internal data class NutritionDraftRow(val name: String, val text: String, val unit: String)

internal fun parseNutrientAmount(raw: String): Double? {
    val text = raw.trim()
    if (text.length !in 1..18 || !Regex("(?:[0-9]+(?:\\.[0-9]{0,6})?|\\.[0-9]{1,6})").matches(text)) return null
    return text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
}
internal fun formatNutrientAmount(value: Double): String =
    if (value.isFinite() && value >= 0) BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() else ""

private fun canonicalUnit(name: String, fallback: String): String =
    Nutrients.defaultUnits[name] ?: fallback.trim()

/** Compare against the saved source, not the latest unsaved AI response. */
internal fun hasUnsavedNutritionChanges(
    current: NutritionDraft?,
    saved: NutritionDraft?,
    selectedDate: Long?,
    timestamp: Long?,
): Boolean = current != null && saved != null &&
    (current != saved || selectedDate != null && selectedDate != timestamp)

/** A saved-state draft survives reloading its source; only a new AI success replaces it. */
internal fun adoptNutritionResult(
    current: NutritionDraft?,
    incoming: ParsedNutritionResponse,
    aiRevision: String?,
    adoptedRevision: String?,
): NutritionDraft = if (current == null || (aiRevision != null && aiRevision != adoptedRevision)) {
    NutritionDraft.from(incoming)
} else current
