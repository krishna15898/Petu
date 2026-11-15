package com.mrperfectlyfine.petu.core.ai.timing

/** Synthetic Linux CPU measurements, never installed-device performance history. */
data class LocalTimingReferenceEntry(val textAverageSeconds: Double, val textRuns: Int, val tasks: Map<String, Pair<Double, Int>>)

/** LiteRT-LM 0.17.1, four EPYC CPU threads, fresh engine with shared weight cache. */
object LocalTimingReference {
    val models: Map<String, LocalTimingReferenceEntry> = mapOf(
        "local-qwen3-0.6b-direct" to LocalTimingReferenceEntry(9.605, 12, mapOf(
            "nutrition.analyze_text" to (10.367 to 3),
            "finance.analyze_rule" to (5.629 to 3),
            "nutrition.compute_targets" to (11.187 to 3),
            "nutrition.edit_with_ai" to (11.237 to 3),
        )),
        "local-qwen3.5-0.8b" to LocalTimingReferenceEntry(34.846, 12, mapOf(
            "nutrition.analyze_text" to (37.665 to 3),
            "finance.analyze_rule" to (29.382 to 3),
            "nutrition.compute_targets" to (36.704 to 3),
            "nutrition.edit_with_ai" to (35.633 to 3),
        )),
        "local-smollm2-360m" to LocalTimingReferenceEntry(15.332, 12, mapOf(
            "nutrition.analyze_text" to (16.928 to 3),
            "finance.analyze_rule" to (8.841 to 3),
            "nutrition.compute_targets" to (19.230 to 3),
            "nutrition.edit_with_ai" to (16.331 to 3),
        )),
        "local-gemma4-e2b" to LocalTimingReferenceEntry(11.791, 12, mapOf(
            "nutrition.analyze_text" to (13.333 to 3),
            "finance.analyze_rule" to (5.070 to 3),
            "nutrition.compute_targets" to (16.522 to 3),
            "nutrition.edit_with_ai" to (12.241 to 3),
            "nutrition.analyze_image" to (15.028 to 3),
        )),
        "local-phi4-mini" to LocalTimingReferenceEntry(31.173, 12, mapOf(
            "nutrition.analyze_text" to (39.374 to 3),
            "finance.analyze_rule" to (15.822 to 3),
            "nutrition.compute_targets" to (35.608 to 3),
            "nutrition.edit_with_ai" to (33.889 to 3),
        )),
        "local-qwen3-0.6b" to LocalTimingReferenceEntry(10.642, 12, mapOf(
            "nutrition.analyze_text" to (12.336 to 3),
            "finance.analyze_rule" to (4.976 to 3),
            "nutrition.compute_targets" to (12.740 to 3),
            "nutrition.edit_with_ai" to (12.515 to 3),
        )),
        "local-qwen2.5-1.5b" to LocalTimingReferenceEntry(12.704, 12, mapOf(
            "nutrition.analyze_text" to (15.411 to 3),
            "finance.analyze_rule" to (4.945 to 3),
            "nutrition.compute_targets" to (15.773 to 3),
            "nutrition.edit_with_ai" to (14.688 to 3),
        )),
        "local-lfm2.5-1.2b-thinking" to LocalTimingReferenceEntry(13.995, 12, mapOf(
            "nutrition.analyze_text" to (14.466 to 3),
            "finance.analyze_rule" to (12.092 to 3),
            "nutrition.compute_targets" to (13.704 to 3),
            "nutrition.edit_with_ai" to (15.720 to 3),
        )),
        "local-smollm3-3b" to LocalTimingReferenceEntry(21.761, 12, mapOf(
            "nutrition.analyze_text" to (26.552 to 3),
            "finance.analyze_rule" to (12.515 to 3),
            "nutrition.compute_targets" to (23.684 to 3),
            "nutrition.edit_with_ai" to (24.292 to 3),
        )),
    )
}
