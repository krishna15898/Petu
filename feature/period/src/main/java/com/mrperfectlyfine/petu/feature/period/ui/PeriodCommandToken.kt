package com.mrperfectlyfine.petu.feature.period.ui

import com.mrperfectlyfine.petu.core.backup.BackupStateGate

/** Captured synchronously at a UI action, before launching its coroutine. */
internal class PeriodCommandToken private constructor(
    private val gate: BackupStateGate?,
    private val generation: Long?,
) {
    suspend fun <T> run(block: suspend () -> T): T =
        if (gate == null) block() else gate.withStableState(expectedGeneration = generation, block = block)

    companion object {
        fun capture(gate: BackupStateGate?): PeriodCommandToken =
            PeriodCommandToken(gate, gate?.captureCommandGeneration())
    }
}
