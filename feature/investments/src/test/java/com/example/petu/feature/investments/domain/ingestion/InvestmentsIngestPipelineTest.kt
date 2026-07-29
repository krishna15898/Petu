package com.example.petu.feature.investments.domain.ingestion

import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.LiabilityType
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import com.example.petu.feature.investments.data.model.ValueSource
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** A minimal in-memory [InvestmentsRepository] fake - just enough surface for [InvestmentsIngestPipeline]. */
private class FakeInvestmentsRepository : InvestmentsRepository {
    val instruments = mutableListOf<Instrument>()
    val liabilities = mutableListOf<Liability>()
    val snapshots = mutableListOf<ValuationSnapshot>()
    val capturedMessages = mutableListOf<CapturedMessageRecord>()
    private var nextInstrumentId = 1L
    private var nextLiabilityId = 1L
    private var nextCapturedMessageId = 1L

    override fun getActiveInstruments(): Flow<List<Instrument>> = flowOf(instruments.filter { !it.isArchived })
    override suspend fun getInstrumentById(id: Long): Instrument? = instruments.firstOrNull { it.id == id }
    override suspend fun upsertInstrument(instrument: Instrument): Long {
        val id = if (instrument.id != 0L) instrument.id else nextInstrumentId++
        val stored = instrument.copy(id = id)
        instruments.removeAll { it.id == id }
        instruments.add(stored)
        return id
    }
    override suspend fun archiveInstrument(id: Long) {
        val index = instruments.indexOfFirst { it.id == id }
        if (index >= 0) instruments[index] = instruments[index].copy(isArchived = true)
    }
    override suspend fun getActiveInstrumentsByType(type: InstrumentType): List<Instrument> =
        instruments.filter { it.type == type && !it.isArchived }
    override suspend fun findInstrumentByAccountTail(tail: String): Instrument? =
        instruments.firstOrNull { it.accountTail == tail && !it.isArchived }

    override fun getActiveLiabilities(): Flow<List<Liability>> = flowOf(liabilities.filter { !it.isArchived })
    override suspend fun getLiabilityById(id: Long): Liability? = liabilities.firstOrNull { it.id == id }
    override suspend fun upsertLiability(liability: Liability): Long {
        val id = if (liability.id != 0L) liability.id else nextLiabilityId++
        val stored = liability.copy(id = id)
        liabilities.removeAll { it.id == id }
        liabilities.add(stored)
        return id
    }
    override suspend fun archiveLiability(id: Long) {
        val index = liabilities.indexOfFirst { it.id == id }
        if (index >= 0) liabilities[index] = liabilities[index].copy(isArchived = true)
    }
    override suspend fun findLiabilityByAccountTail(tail: String): Liability? =
        liabilities.firstOrNull { it.accountTail == tail && !it.isArchived }

    override suspend fun appendSnapshot(snapshot: ValuationSnapshot) { snapshots.add(snapshot) }
    override fun getSnapshotsForOwner(ownerType: OwnerType, ownerId: Long): Flow<List<ValuationSnapshot>> =
        flowOf(snapshots.filter { it.ownerType == ownerType && it.ownerId == ownerId })

    override suspend fun insertCapturedMessageIfNew(record: CapturedMessageRecord): Long? {
        if (capturedMessages.any { it.contentHash == record.contentHash }) return null
        val id = nextCapturedMessageId++
        capturedMessages.add(record.copy(id = id))
        return id
    }
    override suspend fun updateCapturedMessageResult(id: Long, status: CapturedMessageStatus, ownerType: OwnerType?, ownerId: Long?, appliedAmountMinor: Long?) {
        val index = capturedMessages.indexOfFirst { it.id == id }
        if (index >= 0) {
            capturedMessages[index] = capturedMessages[index].copy(
                status = status,
                resultingOwnerType = ownerType,
                resultingOwnerId = ownerId,
                appliedAmountMinor = appliedAmountMinor,
            )
        }
    }
    override suspend fun findRecentAppliedMessage(ownerType: OwnerType, ownerId: Long, appliedAmountMinor: Long, start: Instant, end: Instant): CapturedMessageRecord? =
        capturedMessages.firstOrNull {
            it.status == CapturedMessageStatus.APPLIED && it.resultingOwnerType == ownerType && it.resultingOwnerId == ownerId &&
                it.appliedAmountMinor == appliedAmountMinor && !it.postedAt.isBefore(start) && !it.postedAt.isAfter(end)
        }
    override fun getPendingMatches(): Flow<List<CapturedMessageRecord>> =
        flowOf(capturedMessages.filter { it.status == CapturedMessageStatus.PENDING_MATCH })

    override suspend fun getAllInstrumentsSnapshot(): List<Instrument> = instruments.toList()
    override suspend fun getAllLiabilitiesSnapshot(): List<Liability> = liabilities.toList()
    override suspend fun getAllValuationSnapshots(): List<ValuationSnapshot> = snapshots.toList()
    override suspend fun getAllCapturedMessagesSnapshot(): List<CapturedMessageRecord> = capturedMessages.toList()

    override suspend fun replaceAllInstruments(instruments: List<Instrument>) { this.instruments.apply { clear(); addAll(instruments) } }
    override suspend fun replaceAllLiabilities(liabilities: List<Liability>) { this.liabilities.apply { clear(); addAll(liabilities) } }
    override suspend fun replaceAllValuationSnapshots(snapshots: List<ValuationSnapshot>) { this.snapshots.apply { clear(); addAll(snapshots) } }
    override suspend fun replaceAllCapturedMessages(records: List<CapturedMessageRecord>) { this.capturedMessages.apply { clear(); addAll(records) } }
}

class InvestmentsIngestPipelineTest {

    private fun pipeline(repo: InvestmentsRepository) = InvestmentsIngestPipeline(repo)

    private fun sms(body: String, postedAt: Instant = Instant.parse("2026-07-22T10:00:00Z"), sender: String = "VM-HDFCBK") =
        RawMessage(sourceId = "notification", sender = sender, body = body, postedAt = postedAt)

    private fun mfInstrument(id: Long, totalInvestedMinor: Long) = Instrument(
        id = id,
        type = InstrumentType.MUTUAL_FUND,
        name = "HDFC Flexicap",
        currentValueMinor = 12_000_000L,
        totalInvestedMinor = totalInvestedMinor,
        lastUpdatedAt = Instant.parse("2026-07-01T00:00:00Z"),
        identifier = "HDFC Flexicap Fund - Direct Plan - Growth",
    )

    @Test
    fun `an irrelevant message is dropped without touching storage`() = runBlocking {
        val repo = FakeInvestmentsRepository()

        val outcome = pipeline(repo).process(sms("445566 is your OTP. Do not share it with anyone."))

        assertEquals(IngestOutcome.NotRelevant, outcome)
        assertTrue(repo.capturedMessages.isEmpty())
        assertTrue(repo.instruments.isEmpty())
    }

    @Test
    fun `a relevant but unparseable message is filed as a pending match, not silently dropped`() = runBlocking {
        val repo = FakeInvestmentsRepository()

        val outcome = pipeline(repo).process(
            sms("Your Folio 123456789 has been updated. Please check the portal for details."),
        )

        assertEquals(IngestOutcome.PendingMatch, outcome)
        assertTrue(repo.instruments.isEmpty())
        assertTrue(repo.liabilities.isEmpty())
        assertEquals(1, repo.capturedMessages.size)
        assertEquals(CapturedMessageStatus.PENDING_MATCH, repo.capturedMessages.single().status)
    }

    @Test
    fun `rescanning the exact same message is a no-op duplicate`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        val message = sms("Your A/c XX1234 Avl Bal: Rs 45,320.50 as on 22-Jul-26 -HDFC Bank")
        val ingest = pipeline(repo)

        ingest.process(message)
        val secondOutcome = ingest.process(message)

        assertEquals(IngestOutcome.Duplicate, secondOutcome)
        assertEquals(1, repo.instruments.size)
        assertEquals(1, repo.capturedMessages.size)
    }

    @Test
    fun `a bank balance message with no existing match auto-creates a BANK_BALANCE instrument`() = runBlocking {
        val repo = FakeInvestmentsRepository()

        val outcome = pipeline(repo).process(sms("Your A/c XX1234 Avl Bal: Rs 45,320.50 as on 22-Jul-26 -HDFC Bank"))

        assertTrue(outcome is IngestOutcome.AppliedToInstrument)
        val created = repo.instruments.single()
        assertEquals(InstrumentType.BANK_BALANCE, created.type)
        assertEquals("1234", created.accountTail)
        assertEquals(4_532_050L, created.currentValueMinor)
        assertEquals(ValueSource.PARSED, created.lastUpdateSource)
        assertEquals(1, repo.snapshots.size)
        val record = repo.capturedMessages.single()
        assertEquals(CapturedMessageStatus.APPLIED, record.status)
        assertEquals(OwnerType.INSTRUMENT, record.resultingOwnerType)
        assertEquals(created.id, record.resultingOwnerId)
        assertNull(record.appliedAmountMinor)
    }

    @Test
    fun `a bank balance message matching an existing instrument by account tail overwrites its value`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        repo.instruments.add(
            Instrument(
                id = 9, type = InstrumentType.BANK_BALANCE, name = "Existing", currentValueMinor = 1_00_00L,
                lastUpdatedAt = Instant.parse("2026-01-01T00:00:00Z"), accountTail = "1234",
            ),
        )

        pipeline(repo).process(sms("Your A/c XX1234 Avl Bal: Rs 45,320.50 as on 22-Jul-26 -HDFC Bank"))

        assertEquals(1, repo.instruments.size)
        assertEquals(4_532_050L, repo.instruments.single { it.id == 9L }.currentValueMinor)
    }

    @Test
    fun `a bank balance overwrite with an already-current value still appends a snapshot but skips the redundant upsert`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        val staleTimestamp = Instant.parse("2026-01-01T00:00:00Z")
        repo.instruments.add(
            Instrument(
                id = 9, type = InstrumentType.BANK_BALANCE, name = "Existing", currentValueMinor = 4_532_050L,
                lastUpdatedAt = staleTimestamp, accountTail = "1234",
            ),
        )

        pipeline(repo).process(sms("Your A/c XX1234 Avl Bal: Rs 45,320.50 as on 22-Jul-26 -HDFC Bank"))

        // Value already matched, so no upsert happened - lastUpdatedAt is untouched.
        assertEquals(staleTimestamp, repo.instruments.single().lastUpdatedAt)
        // The snapshot is unconditional, so the daily time series still gets a point.
        assertEquals(1, repo.snapshots.size)
    }

    @Test
    fun `a loan statement with no existing match auto-creates a Liability using the template's type hint`() = runBlocking {
        val repo = FakeInvestmentsRepository()

        val outcome = pipeline(repo).process(sms("Your Loan A/c 7788 Outstanding: Rs 250000.00 as on 22-Jul-26"))

        assertTrue(outcome is IngestOutcome.AppliedToLiability)
        val created = repo.liabilities.single()
        assertEquals(LiabilityType.LOAN, created.type)
        assertEquals("7788", created.accountTail)
        assertEquals(25_000_000L, created.outstandingBalanceMinor)
        assertEquals(1, repo.snapshots.size)
    }

    @Test
    fun `a credit card statement matching an existing liability overwrites its outstanding balance`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        repo.liabilities.add(
            Liability(
                id = 3, type = LiabilityType.CREDIT_CARD, name = "Existing card", outstandingBalanceMinor = 1_000_00L,
                lastUpdatedAt = Instant.parse("2026-01-01T00:00:00Z"), accountTail = "9012",
            ),
        )

        pipeline(repo).process(
            sms("Your HDFC Credit Card XX9012 Total Amount Due: Rs 45,231.00 Minimum Amount Due: Rs 2,500.00 due by 05-Aug-26"),
        )

        assertEquals(1, repo.liabilities.size)
        val updated = repo.liabilities.single { it.id == 3L }
        assertEquals(4_523_100L, updated.outstandingBalanceMinor)
        assertEquals(LiabilityType.CREDIT_CARD, updated.type)
    }

    @Test
    fun `a purchase confirmation with no extractable identifier is filed as a pending match, never auto-created`() = runBlocking {
        val repo = FakeInvestmentsRepository()

        val outcome = pipeline(repo).process(
            sms("SIP Installment of Rs 5,000.00 processed successfully. Folio 123456789"),
        )

        assertEquals(IngestOutcome.PendingMatch, outcome)
        assertTrue(repo.instruments.isEmpty())
        assertEquals(CapturedMessageStatus.PENDING_MATCH, repo.capturedMessages.single().status)
    }

    @Test
    fun `a purchase confirmation whose identifier matches no known instrument is filed as a pending match`() = runBlocking {
        val repo = FakeInvestmentsRepository()

        val outcome = pipeline(repo).process(
            sms("Your purchase in HDFC Flexicap Fund is successful. Units Allotted: 123.456. Amount: Rs 5,000.00"),
        )

        assertEquals(IngestOutcome.PendingMatch, outcome)
        assertTrue(repo.instruments.isEmpty())
    }

    @Test
    fun `a purchase confirmation matching an existing instrument by normalized identifier bumps its total invested`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        repo.instruments.add(mfInstrument(id = 42, totalInvestedMinor = 9_500_000L))

        val outcome = pipeline(repo).process(
            sms("Your purchase in HDFC Flexicap Fund is successful. Units Allotted: 123.456. Amount: Rs 5,000.00"),
        )

        assertEquals(IngestOutcome.AppliedToInstrument(42), outcome)
        val updated = repo.instruments.single { it.id == 42L }
        assertEquals(10_000_000L, updated.totalInvestedMinor)
        assertEquals(ValueSource.PARSED, updated.lastUpdateSource)
        val record = repo.capturedMessages.single()
        assertEquals(CapturedMessageStatus.APPLIED, record.status)
        assertEquals(500_000L, record.appliedAmountMinor)
    }

    @Test
    fun `two differently-worded messages for the same purchase within the dedupe window are not double-counted`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        repo.instruments.add(mfInstrument(id = 42, totalInvestedMinor = 9_500_000L))
        val ingest = pipeline(repo)
        val t0 = Instant.parse("2026-07-22T10:00:00Z")

        val firstOutcome = ingest.process(
            sms("Your purchase in HDFC Flexicap Fund is successful. Units Allotted: 123.456. Amount: Rs 5,000.00", postedAt = t0),
        )
        val secondOutcome = ingest.process(
            sms(
                "Your SIP Installment in HDFC Flexicap Fund is successful. Amount: Rs 5,000.00. Folio 123456789",
                postedAt = t0.plusSeconds(120),
            ),
        )

        assertTrue(firstOutcome is IngestOutcome.AppliedToInstrument)
        assertEquals(IngestOutcome.AppliedToInstrument(42), secondOutcome)
        // Both messages are recorded (each gets its own audit row + dedupe-eligible entry)...
        assertEquals(2, repo.capturedMessages.size)
        assertTrue(repo.capturedMessages.all { it.status == CapturedMessageStatus.APPLIED })
        // ...but the second, redundant description of the same real trade must not bump the total twice.
        assertEquals(10_000_000L, repo.instruments.single { it.id == 42L }.totalInvestedMinor)
    }

    @Test
    fun `the same purchase amount reported again outside the dedupe window is treated as a separate investment`() = runBlocking {
        val repo = FakeInvestmentsRepository()
        repo.instruments.add(mfInstrument(id = 42, totalInvestedMinor = 9_500_000L))
        val ingest = pipeline(repo)
        val t0 = Instant.parse("2026-07-22T10:00:00Z")

        ingest.process(
            sms("Your purchase in HDFC Flexicap Fund is successful. Units Allotted: 123.456. Amount: Rs 5,000.00", postedAt = t0),
        )
        ingest.process(
            sms(
                "Your SIP Installment in HDFC Flexicap Fund is successful. Amount: Rs 5,000.00. Folio 123456789",
                postedAt = t0.plus(java.time.Duration.ofMinutes(10)),
            ),
        )

        // 10 minutes is well outside the +/-3-minute window, so this is a second real SIP installment, not a redelivery.
        assertEquals(10_500_000L, repo.instruments.single { it.id == 42L }.totalInvestedMinor)
    }
}
