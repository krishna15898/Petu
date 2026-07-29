package com.example.petu.feature.investments.domain.accrual

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import com.example.petu.feature.investments.data.model.ValueSource
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** The [com.example.petu.feature.investments.worker.FdAccrualWorker]'s actual work, split out so it's testable without WorkManager. */
class AccrueFds @Inject constructor(
    private val repository: InvestmentsRepository,
) {
    suspend operator fun invoke() {
        val today = LocalDate.now()
        repository.getActiveInstrumentsByType(InstrumentType.FD).forEach { fd ->
            val newValue = FdAccrualCalculator.computeValueMinor(fd, today) ?: return@forEach
            if (newValue != fd.currentValueMinor) {
                repository.upsertInstrument(
                    fd.copy(currentValueMinor = newValue, lastUpdatedAt = Instant.now(), lastUpdateSource = ValueSource.COMPUTED),
                )
            }
            repository.appendSnapshot(
                ValuationSnapshot(ownerType = OwnerType.INSTRUMENT, ownerId = fd.id, date = today, valueMinor = newValue, source = ValueSource.COMPUTED),
            )
        }
    }
}
