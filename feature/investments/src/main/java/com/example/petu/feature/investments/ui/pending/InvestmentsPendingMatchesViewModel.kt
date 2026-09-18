package com.example.petu.feature.investments.ui.pending

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValueSource
import com.example.petu.feature.investments.domain.ingestion.RawMessage
import com.example.petu.feature.investments.domain.parsing.InvestmentsTemplateParser
import com.example.petu.feature.investments.domain.parsing.ParsedInvestmentMessage
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/**
 * A pending [CapturedMessageRecord] plus its re-derived parse. The parse isn't
 * persisted separately (see [CapturedMessageRecord]) - re-running
 * [InvestmentsTemplateParser.parse] against the stored raw fields is deterministic
 * and reproduces exactly what the pipeline saw the first time. Only
 * [ParsedInvestmentMessage.InstrumentPurchase] carries fields worth acting on here -
 * bank/liability balance updates never actually reach [CapturedMessageStatus.PENDING_MATCH]
 * (the pipeline auto-creates or overwrites for both, symmetrically), so [parsed] is
 * non-null only for a purchase confirmation the pipeline couldn't auto-match.
 */
data class PendingMatchItem(
    val record: CapturedMessageRecord,
    val parsed: ParsedInvestmentMessage.InstrumentPurchase?,
)

data class InvestmentsPendingMatchesUiState(
    val items: List<PendingMatchItem> = emptyList(),
)

@HiltViewModel
class InvestmentsPendingMatchesViewModel @Inject constructor(
    private val repository: InvestmentsRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<InvestmentsPendingMatchesUiState, Nothing>(InvestmentsPendingMatchesUiState()) {

    init {
        viewModelScope.launch {
            repository.getPendingMatches().collect { records ->
                setState {
                    copy(
                        items = records.map { record ->
                            val message = RawMessage(
                                sourceId = record.sourceId,
                                sender = record.sender,
                                body = record.body,
                                postedAt = record.postedAt,
                            )
                            val parsed = InvestmentsTemplateParser.parse(message) as? ParsedInvestmentMessage.InstrumentPurchase
                            PendingMatchItem(record, parsed)
                        },
                    )
                }
            }
        }
    }

    /** Existing instruments of [item]'s hinted type, for the "match existing" picker. Empty if [item] has no parse to match by. */
    suspend fun candidateInstruments(item: PendingMatchItem): List<Instrument> {
        val hint = item.parsed?.instrumentTypeHint ?: return emptyList()
        return repository.getActiveInstrumentsByType(hint)
    }

    /** Writes the same result fields the automatic pipeline would have, had it found this match itself. */
    fun onMatchToExisting(item: PendingMatchItem, instrumentId: Long) {
        val purchase = item.parsed ?: return
        viewModelScope.launch {
            val instrument = repository.getInstrumentById(instrumentId) ?: return@launch
            repository.upsertInstrument(
                instrument.copy(
                    totalInvestedMinor = instrument.totalInvestedMinor + purchase.amountMinor,
                    lastUpdatedAt = Instant.now(),
                    lastUpdateSource = ValueSource.PARSED,
                ),
            )
            repository.updateCapturedMessageResult(
                item.record.id,
                CapturedMessageStatus.APPLIED,
                OwnerType.INSTRUMENT,
                instrumentId,
                purchase.amountMinor,
            )
            feedback.show("Investment match saved")
        }
    }

    fun onDismiss(item: PendingMatchItem) {
        viewModelScope.launch {
            repository.updateCapturedMessageResult(item.record.id, CapturedMessageStatus.DISMISSED, null, null, null)
            feedback.show("Pending match dismissed")
        }
    }
}
