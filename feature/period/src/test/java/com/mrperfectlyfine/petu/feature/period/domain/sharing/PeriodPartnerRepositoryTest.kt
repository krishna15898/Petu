package com.mrperfectlyfine.petu.feature.period.domain.sharing

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.feature.period.data.db.PeriodDatabase
import com.mrperfectlyfine.petu.feature.period.data.model.*
import com.mrperfectlyfine.petu.feature.period.data.repository.PeriodPreferences
import com.mrperfectlyfine.petu.feature.period.data.repository.RoomPeriodRepositoryImpl
import com.mrperfectlyfine.petu.feature.period.domain.service.PeriodBackupContributor
import java.io.File
import java.time.LocalDate
import java.util.Base64
import java.util.UUID
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodPartnerRepositoryTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val a = NearbyProfile("11111111-1111-4111-8111-111111111111", "Alex", publicKey = key(1))
    private val b = NearbyProfile("22222222-2222-4222-8222-222222222222", "Sam", publicKey = key(2))
    private val c = NearbyProfile("33333333-3333-4333-8333-333333333333", "Taylor", publicKey = key(3))
    private val date = LocalDate.of(2026, 9, 1)
    private val stores = mutableListOf<Store>()

    private data class Store(
        val profile: NearbyProfile,
        val db: PeriodDatabase,
        val partners: PeriodPartnerRepository,
        val own: RoomPeriodRepositoryImpl,
        val people: MutableStateFlow<List<SavedPerson>>,
        val scheduler: AutoBackupScheduler,
        val gate: BackupStateGate,
        val profileStore: ProfileStore,
        val directory: PeopleRepository,
    ) {
        fun approve(profile: NearbyProfile, saved: Boolean = true) {
            people.value = people.value.filterNot { it.deviceId == profile.deviceId } +
                SavedPerson(profile.deviceId, profile.name, isSaved = saved, publicKey = profile.publicKey)
        }
    }

    private suspend fun store(profile: NearbyProfile, database: PeriodDatabase? = null, observeTrust: Boolean = true): Store {
        val db = database ?: Room.inMemoryDatabaseBuilder(context, PeriodDatabase::class.java).allowMainThreadQueries().build()
        val directory = MutableStateFlow<List<SavedPerson>>(emptyList())
        val people = mock<PeopleRepository>()
        whenever(people.people).thenReturn(if (observeTrust) directory else emptyFlow())
        whenever(people.person(any())).thenAnswer { call -> directory.value.firstOrNull { it.deviceId == call.getArgument<String>(0) } }
        whenever(people.savedPerson(any())).thenAnswer { call -> directory.value.firstOrNull { it.deviceId == call.getArgument<String>(0) && it.isSaved } }
        val profiles = mock<ProfileStore>()
        whenever(profiles.profile).thenReturn(MutableStateFlow(LocalProfile(deviceId = profile.deviceId)))
        whenever(profiles.installationId()).thenReturn(profile.deviceId)
        whenever(profiles.ensureDeviceId()).thenReturn(profile.deviceId)
        val scheduler = mock<AutoBackupScheduler>()
        val preferences = mock<PeriodPreferences>()
        whenever(preferences.averageCycleLengthOverrideDays).thenReturn(MutableStateFlow<Int?>(30))
        whenever(preferences.averagePeriodLengthOverrideDays).thenReturn(MutableStateFlow<Int?>(7))
        val gate = BackupStateGate(context)
        val partners = PeriodPartnerRepository(db, profiles, people, scheduler, gate)
        val own = RoomPeriodRepositoryImpl(db.cycleEntryDao(), db.symptomLogDao(), preferences, scheduler, gate, partners, db)
        return Store(profile, db, partners, own, directory, scheduler, gate, profiles, people).also(stores::add)
    }

    private suspend fun deliver(from: Store, to: Store): List<PeriodPartnerTransfer> = from.gate.withStableState {
        val applied = mutableListOf<PeriodPartnerTransfer>()
        repeat(20) {
            val due = from.partners.dueFor(to.profile.deviceId)
            if (due.isEmpty()) return@withStableState applied
            due.forEach { item ->
                val reply = to.gate.withStableState { to.partners.receive(from.profile, item.transferId, item.payloadJson) }
                assertTrue("Delivery should be acknowledged: ${PeriodPartnerTransfer.decode(item.payloadJson).body}", reply.acknowledged)
                assertEquals(item.digest, reply.digest)
                from.partners.markDelivered(item.transferId)
                applied.add(PeriodPartnerTransfer.decode(item.payloadJson))
            }
        }
        error("Fixture delivery did not settle")
    }

    private suspend fun pair(sender: Store? = null): Pair<Store, Store> {
        val from = sender ?: store(a); val to = store(b)
        from.approve(b); to.approve(a)
        from.own.upsertCycleEntry(CycleEntry(startDate = date, endDate = date.plusDays(4)))
        from.own.saveSymptomLogsForDate(date.plusDays(1), setOf(SymptomTag.FATIGUE, SymptomTag.FLOW_HEAVY), "Saved note")
        to.own.upsertCycleEntry(CycleEntry(startDate = date.minusDays(10), endDate = date.minusDays(8)))
        from.partners.invite(b.deviceId)
        deliver(from, to)
        to.partners.accept(to.db.partnerDao().links().single().linkId)
        deliver(to, from)
        return from to to
    }

    @After fun close() {
        stores.forEach { it.partners.closeForTest() }
        stores.forEach { it.db.close() }
    }

    @Test fun `restoring the same profile on another installation does not transfer sharing consent`() = runBlocking {
        val (original, _) = pair()
        original.partners.setSharing(original.db.partnerDao().links().single().linkId, true)
        val archive = original.partners.backup()
        for (source in listOf(archive, archive.copy(installationId = null))) {
            val migrated = store(a)
            migrated.approve(b)
            whenever(migrated.profileStore.installationId()).thenReturn(c.deviceId)
            migrated.partners.restore(source)
            assertEquals(PeriodPartnerLink.DISCONNECTED, migrated.db.partnerDao().links().single().status)
            assertFalse(migrated.db.partnerDao().links().single().localSharing)
            migrated.partners.peerApproved(b.deviceId)
            assertTrue(migrated.partners.dueFor(b.deviceId).isEmpty())
        }
    }

    @Test fun `acceptance is separate and only the inviter can opt in to share history`() = runBlocking {
        val (from, to) = pair()
        val ownReceiver = to.own.getAllCycleEntriesSnapshot()
        assertTrue(to.db.partnerDao().records().isEmpty())
        assertFalse(from.db.partnerDao().links().single().localSharing)
        from.partners.setSharing(from.db.partnerDao().links().single().linkId, true)
        val sent = deliver(from, to)
        assertEquals(2, sent.count { it.body is PeriodPartnerBody.Upsert })
        assertEquals(2, to.db.partnerDao().records().count { it.contentJson != null })
        assertEquals(ownReceiver, to.own.getAllCycleEntriesSnapshot())
        assertTrue(to.own.getAllSymptomLogsSnapshot().isEmpty())
        assertFalse(to.db.partnerDao().links().single().localSharing)
        assertTrue(to.db.partnerDao().links().single().remoteSharing)
        val symptom = to.db.partnerDao().records().mapNotNull { it.contentJson }.map { periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), it) }.filterIsInstance<PeriodSharedRecord.Symptoms>().single()
        assertEquals(listOf(SymptomTag.FATIGUE, SymptomTag.FLOW_HEAVY), symptom.tags)
        assertEquals("Saved note", symptom.note)
    }

    @Test fun `recipient cannot opt in before its acceptance reaches the inviter`() = runBlocking {
        val from = store(a); val to = store(b)
        from.approve(b); to.approve(a)
        to.own.upsertCycleEntry(CycleEntry(startDate = date))
        from.partners.invite(b.deviceId); deliver(from, to)
        val id = to.db.partnerDao().links().single().linkId
        to.partners.accept(id)
        rejected { to.partners.setSharing(id, true) }
        val sent = deliver(to, from)
        assertEquals(PeriodPartnerBody.Accept, sent.first().body)
        assertEquals(PeriodPartnerLink.ACCEPTED, from.db.partnerDao().links().single().status)
        assertTrue(from.db.partnerDao().records().isEmpty())
    }

    @Test fun `acceptance settles a delivered invitation whose receipt was lost`() = runBlocking {
        val from = store(a)
        val to = store(b)
        from.approve(b)
        to.approve(a)
        from.own.upsertCycleEntry(CycleEntry(startDate = date, endDate = date.plusDays(4)))
        from.partners.invite(b.deviceId)
        val invitation = from.gate.withStableState { from.partners.dueFor(b.deviceId).single() }
        val received = to.gate.withStableState {
            to.partners.receive(from.profile, invitation.transferId, invitation.payloadJson)
        }
        assertTrue(received.acknowledged)
        from.partners.markFailed(invitation.transferId)
        assertEquals(PeriodPartnerDelivery.FAILED, from.db.partnerDao().outbox().single().status)

        val linkId = to.db.partnerDao().links().single().linkId
        to.partners.accept(linkId)
        deliver(to, from)
        // A late transport failure must not revive the error after the peer accepts.
        from.partners.markFailed(invitation.transferId)
        val settled = from.db.partnerDao().outbox().single()
        assertEquals(PeriodPartnerDelivery.DELIVERED, settled.status)
        assertNull(settled.error)

        from.partners.setSharing(linkId, true)
        deliver(from, to)
        assertEquals(1, to.db.partnerDao().records().count { it.contentJson != null })
    }

    @Test fun `edits deletes out of order events and exact replays preserve independent streams`() = runBlocking {
        val (from, to) = pair()
        from.partners.setSharing(from.db.partnerDao().links().single().linkId, true)
        val original = deliver(from, to).first { it.body is PeriodPartnerBody.Upsert && (it.body as PeriodPartnerBody.Upsert).record is PeriodSharedRecord.Cycle }
        val own = from.own.getAllCycleEntriesSnapshot().single()
        from.own.upsertCycleEntry(own.copy(endDate = date.plusDays(7)))
        deliver(from, to)
        to.partners.receive(a, original.transferId, original.encode())
        val delayed = original.copy(transferId = UUID.randomUUID().toString())
        to.partners.receive(a, delayed.transferId, delayed.encode())
        val saved = to.db.partnerDao().records().single { it.recordKey == "cycle:${own.id}" }
        assertEquals(date.plusDays(7), (periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), saved.contentJson!!) as PeriodSharedRecord.Cycle).endDate)
        from.own.deleteCycleEntry(own.id)
        deliver(from, to)
        assertNull(to.db.partnerDao().record(saved.linkId, saved.recordKey)!!.contentJson)
        to.partners.receive(a, original.transferId, original.encode())
        assertNull(to.db.partnerDao().record(saved.linkId, saved.recordKey)!!.contentJson)
        assertEquals(1, to.own.getAllCycleEntriesSnapshot().size)
    }

    @Test fun `off removes remote history and stale consent generations cannot restore it`() = runBlocking {
        val (from, to) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true)
        val old = deliver(from, to).first { it.body is PeriodPartnerBody.Upsert }
        val receiverArchive = to.partners.backup()
        from.partners.setSharing(id, false)
        assertTrue(to.db.partnerDao().records().any { it.contentJson != null }) // still offline
        deliver(from, to)
        assertTrue(to.db.partnerDao().records().isEmpty())
        val stale = old.copy(transferId = UUID.randomUUID().toString(), body = (old.body as PeriodPartnerBody.Upsert).copy(revision = 999))
        assertTrue(to.partners.receive(a, stale.transferId, stale.encode()).acknowledged)
        assertTrue(to.db.partnerDao().records().isEmpty())
        to.gate.withStableState { to.partners.restore(receiverArchive) }
        assertFalse(to.db.partnerDao().links().single().remoteSharing)
        assertTrue(to.db.partnerDao().records().isEmpty())
        from.partners.setSharing(id, true)
        deliver(from, to)
        assertEquals(2, to.db.partnerDao().records().count { it.contentJson != null })
    }

    @Test(timeout = 10_000) fun `opt out racing with delivery selection leaves removal pending until sent`() = runBlocking {
        // Capture the test scope, never the Room transaction context of the callback.
        val commands = this
        val direct = Executor { it.run() }
        lateinit var sender: Store
        lateinit var linkId: String
        var armed = false
        var optOut: Job? = null
        val callback = object : RoomDatabase.QueryCallback {
            override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                if (armed && sqlQuery == "SELECT * FROM period_partner_outbox ORDER BY queueOrder") {
                    armed = false
                    // Outside a read transaction this commits before the query. Inside
                    // one, Room queues it until selection finishes. Never wait here.
                    optOut = commands.launch(start = CoroutineStart.UNDISPATCHED) {
                        sender.partners.setSharing(linkId, false)
                    }
                }
            }
        }
        val database = Room.inMemoryDatabaseBuilder(context, PeriodDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(direct)
            .setTransactionExecutor(direct)
            .setQueryCallback(callback, direct)
            .build()
        sender = store(a, database, observeTrust = false)
        val (from, to) = pair(sender)
        linkId = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(linkId, true)
        deliver(from, to)
        assertEquals(2, to.db.partnerDao().records().count { it.contentJson != null })

        armed = true
        assertTrue(from.gate.withStableState { from.partners.dueFor(b.deviceId) }.isEmpty())
        assertNotNull("The concurrent opt-out must be exercised", optOut)
        optOut!!.join()

        val link = from.db.partnerDao().link(linkId)!!
        assertFalse(link.localSharing)
        val removal = from.db.partnerDao().outbox().single {
            PeriodPartnerTransfer.decode(it.payloadJson).body ==
                PeriodPartnerBody.Consent(link.localConsentRevision, false)
        }
        assertEquals(PeriodPartnerDelivery.PENDING, removal.status)
        val due = from.gate.withStableState { from.partners.dueFor(b.deviceId) }.single()
        assertEquals(removal.transferId, due.transferId)
        val reply = to.gate.withStableState { to.partners.receive(a, due.transferId, due.payloadJson) }
        assertTrue(reply.acknowledged)
        assertEquals(due.digest, reply.digest)
        from.partners.markDelivered(due.transferId)
        assertTrue(to.db.partnerDao().records().isEmpty())
        assertEquals(1, to.own.getAllCycleEntriesSnapshot().size)
    }

    @Test fun `unlink clears local history immediately queues remote removal and survives older backup import`() = runBlocking {
        val (from, to) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true); deliver(from, to)
        val old = from.db.partnerDao().outbox().map { PeriodPartnerTransfer.decode(it.payloadJson) }
            .first { it.body is PeriodPartnerBody.Upsert }.copy(transferId = UUID.randomUUID().toString())
        val archive = to.partners.backup()
        to.partners.end(id)
        assertTrue(to.db.partnerDao().records().isEmpty())
        assertEquals(PeriodPartnerBody.Unlink, PeriodPartnerTransfer.decode(to.db.partnerDao().outbox().single { it.status == PeriodPartnerDelivery.PENDING }.payloadJson).body)
        to.gate.withStableState { to.partners.restore(archive) }
        assertEquals(PeriodPartnerLink.ENDED, to.db.partnerDao().link(id)!!.status)
        to.partners.receive(a, old.transferId, old.encode())
        assertTrue(to.db.partnerDao().records().isEmpty())
        deliver(to, from)
        assertEquals(PeriodPartnerLink.ENDED, from.db.partnerDao().link(id)!!.status)
        assertFalse(from.db.partnerDao().link(id)!!.localSharing)
    }

    @Test fun `newer archived peer consent replaces old generation records without changing own sharing choice`() = runBlocking {
        val (from, to) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true); deliver(from, to)
        val older = to.partners.backup()
        from.partners.setSharing(id, false); deliver(from, to)
        val newerOff = to.partners.backup()
        val restored = store(b); restored.approve(a)
        restored.partners.restore(older)
        val legacy = older.links.single().copy(localSharing = true, localConsentRevision = 1)
        restored.partners.restore(older.copy(links = listOf(legacy)))
        assertFalse(restored.db.partnerDao().link(id)!!.localSharing)
        val revoked = restored.partners.dueFor(a.deviceId).single()
        assertEquals(PeriodPartnerBody.Consent(2, false), PeriodPartnerTransfer.decode(revoked.payloadJson).body)
        restored.partners.restore(newerOff)
        val off = restored.db.partnerDao().link(id)!!
        assertFalse(off.localSharing)
        assertEquals(2L, off.localConsentRevision)
        assertFalse(off.remoteSharing)
        assertEquals(2L, off.remoteConsentRevision)
        assertTrue(restored.db.partnerDao().records().isEmpty())

        from.own.deleteCycleEntry(from.own.getAllCycleEntriesSnapshot().single().id)
        from.partners.setSharing(id, true); deliver(from, to)
        val newerOn = to.partners.backup()
        val oldOn = store(b); oldOn.approve(a)
        oldOn.partners.restore(older)
        assertEquals(2, oldOn.db.partnerDao().records().count { it.contentJson != null })
        oldOn.partners.restore(newerOn)
        assertTrue(oldOn.db.partnerDao().link(id)!!.remoteSharing)
        assertEquals(3L, oldOn.db.partnerDao().link(id)!!.remoteConsentRevision)
        val latestRecords = oldOn.db.partnerDao().records()
        assertEquals(1, latestRecords.count { it.contentJson != null })
        assertTrue(latestRecords.all { it.recordKey.startsWith("symptoms:") })
    }

    @Test fun `one active partner rejects extra invitations without replacing accepted relationship`() = runBlocking {
        val (from, to) = pair()
        val extra = store(c); extra.approve(b); to.approve(c); from.approve(c)
        val original = to.db.partnerDao().links().single()
        rejected { from.partners.invite(c.deviceId) }
        extra.partners.invite(b.deviceId); deliver(extra, to); deliver(to, extra)
        assertEquals(original, to.db.partnerDao().link(original.linkId))
        assertEquals(1, to.db.partnerDao().links().count { it.isActive })
        assertEquals(PeriodPartnerLink.DECLINED, extra.db.partnerDao().links().single().status)
    }

    @Test fun `failed deliveries remain paused and changed or forgotten trust never inherits consent`() = runBlocking {
        val (from, to) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true)
        from.approve(b, saved = false)
        assertTrue(from.partners.dueFor(b.deviceId).isEmpty())
        assertTrue(from.db.partnerDao().outbox().any { it.status == PeriodPartnerDelivery.FAILED })
        from.approve(b)
        assertTrue(from.partners.dueFor(b.deviceId).isEmpty())
        from.partners.retryFailed(); deliver(from, to)
        from.own.saveSymptomLogsForDate(date, setOf(SymptomTag.CRAMPS), "Changed")
        from.approve(b.copy(publicKey = key(9)))
        assertTrue(from.partners.dueFor(b.deviceId).isEmpty())
        assertEquals(PeriodPartnerLink.NEEDS_RELINK, from.db.partnerDao().link(id)!!.status)
        from.approve(b) // Restoring an old People pin does not restore consent.
        from.partners.retryFailed()
        assertTrue(from.partners.dueFor(b.deviceId).isEmpty())
        rejected { from.partners.setSharing(id, true) }
        assertEquals(1, from.own.getAllCycleEntriesSnapshot().size)
    }

    @Test fun `fresh approval resumes restored invitation waits but not network failures or changed devices`() = runBlocking {
        val original = store(a); original.approve(b)
        original.partners.invite(b.deviceId)
        val invite = original.partners.dueFor(b.deviceId).single()
        original.partners.markFailed(invite.transferId, waitingForApproval = true)
        val archive = original.partners.backup()
        val restored = store(a); restored.approve(b)
        restored.partners.restore(archive)
        assertTrue(restored.partners.dueFor(b.deviceId).isEmpty())
        restored.partners.peerApproved(c.deviceId)
        assertTrue(restored.partners.dueFor(b.deviceId).isEmpty())
        restored.partners.peerApproved(b.deviceId)
        assertEquals(invite.transferId, restored.partners.dueFor(b.deviceId).single().transferId)
        assertFalse(restored.db.partnerDao().links().single().localSharing)
        restored.partners.markFailed(invite.transferId, waitingForApproval = false)
        restored.partners.peerApproved(b.deviceId)
        assertTrue(restored.partners.dueFor(b.deviceId).isEmpty())
        restored.partners.markFailed(invite.transferId, waitingForApproval = true)
        restored.approve(b.copy(publicKey = key(9)))
        restored.partners.dueFor(b.deviceId) // Current pin change requires a new invitation.
        restored.partners.peerApproved(b.deviceId)
        assertTrue(restored.partners.dueFor(b.deviceId).isEmpty())
        assertEquals(PeriodPartnerLink.NEEDS_RELINK, restored.db.partnerDao().links().single().status)
    }

    @Test fun `own save and derived sharing queue roll back together when persistence fails`() = runBlocking {
        val (from, _) = pair()
        from.partners.setSharing(from.db.partnerDao().links().single().linkId, true)
        val committed = from.own.getAllSymptomLogsSnapshot()
        from.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_partner_queue BEFORE INSERT ON period_partner_outbox BEGIN SELECT RAISE(ABORT, 'queue rejected'); END")
        org.mockito.Mockito.clearInvocations(from.scheduler)
        rejected { from.own.saveSymptomLogsForDate(date.plusDays(2), setOf(SymptomTag.HEADACHE), "Draft") }
        assertEquals(committed, from.own.getAllSymptomLogsSnapshot())
        verify(from.scheduler, never()).requestBackup()
    }

    @Test fun `failed consent persists across repository recreation and blocks dependent health until explicit Retry`() = runBlocking {
        val (from, to) = pair()
        from.partners.setSharing(from.db.partnerDao().links().single().linkId, true)
        val onlyControl = from.partners.dueFor(b.deviceId).single()
        assertTrue(PeriodPartnerTransfer.decode(onlyControl.payloadJson).body is PeriodPartnerBody.Consent)
        from.partners.markFailed(onlyControl.transferId)
        from.partners.closeForTest()
        val recreated = PeriodPartnerRepository(from.db, from.profileStore, from.directory, from.scheduler, from.gate)
        try {
            assertTrue(recreated.dueFor(b.deviceId).isEmpty())
            assertTrue(from.db.partnerDao().outbox().any { it.status == PeriodPartnerDelivery.PENDING && PeriodPartnerTransfer.decode(it.payloadJson).body is PeriodPartnerBody.Upsert })
            recreated.retryFailed()
            assertEquals(onlyControl.transferId, recreated.dueFor(b.deviceId).single().transferId)
            deliver(from, to)
            assertEquals(2, to.db.partnerDao().records().count { it.contentJson != null })
        } finally { recreated.closeForTest() }
    }

    @Test fun `off then on before reconnect removes records deleted during pause`() = runBlocking {
        val (from, to) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true); deliver(from, to)
        from.partners.setSharing(id, false)
        from.own.deleteCycleEntry(from.own.getAllCycleEntriesSnapshot().single().id)
        from.partners.setSharing(id, true)
        deliver(from, to)
        val received = to.db.partnerDao().records().mapNotNull { it.contentJson }.map { periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), it) }
        assertEquals(1, received.size)
        assertTrue(received.single() is PeriodSharedRecord.Symptoms)
    }

    @Test fun `unencodable entry retains own note and unchanged failed work is not regenerated`() = runBlocking {
        val (from, _) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true)
        val note = "a".repeat(PeriodPartnerTransfer.MAX_PAYLOAD_BYTES)
        from.own.saveSymptomLogsForDate(date.plusDays(2), setOf(SymptomTag.HEADACHE), note)
        val queue = from.db.partnerDao().outbox()
        assertEquals(note, from.own.getAllSymptomLogsSnapshot().single { it.date == date.plusDays(2) }.note)
        assertNotNull(from.db.partnerDao().sent().single { it.recordKey == "symptoms:${date.plusDays(2).toEpochDay()}" }.error)
        from.partners.ownDataChanged()
        assertEquals(queue, from.db.partnerDao().outbox())
        from.own.saveSymptomLogsForDate(date.plusDays(2), setOf(SymptomTag.HEADACHE), "Shortened note")
        assertNull(from.db.partnerDao().sent().single { it.recordKey == "symptoms:${date.plusDays(2).toEpochDay()}" }.error)
    }

    @Test fun `legacy distinct symptom notes are all included in complete day payload`() = runBlocking {
        val (from, to) = pair()
        from.db.symptomLogDao().insertAll(listOf(
            SymptomLog(date = date, tag = SymptomTag.FATIGUE, note = "First old note"),
            SymptomLog(date = date, tag = SymptomTag.HEADACHE, note = "Second old note"),
        ))
        from.partners.setSharing(from.db.partnerDao().links().single().linkId, true)
        deliver(from, to)
        val record = to.db.partnerDao().records().single { it.recordKey == "symptoms:${date.toEpochDay()}" }
        val day = periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), record.contentJson!!) as PeriodSharedRecord.Symptoms
        assertEquals("First old note", day.note)
        assertEquals(listOf("Second old note"), day.additionalNotes)
    }

    @Test fun `later domain rollback restores exact pre import own and partner state`() = runBlocking {
        val (source, _) = pair()
        val linkId = source.db.partnerDao().links().single().linkId
        source.partners.setSharing(linkId, true)
        val writer = object : BackupWriteContext { override suspend fun putFile(relativePath: String, source: File) = Unit }
        val reader = object : BackupReadContext { override suspend fun getFile(relativePath: String): File? = null }
        val target = store(a); target.approve(b)
        val contributor = PeriodBackupContributor(target.own, target.partners)
        contributor.import(PeriodBackupContributor(source.own, source.partners).export(writer), contributor.version, reader)
        target.partners.setSharing(linkId, false)
        target.own.saveSymptomLogsForDate(date.minusDays(2), setOf(SymptomTag.BLOATING), "Before import")
        val beforeCycles = target.own.getAllCycleEntriesSnapshot()
        val beforeOwn = target.own.getAllSymptomLogsSnapshot()
        val beforeSharing = target.partners.backup()
        val staged = contributor.export(writer)
        source.partners.setSharing(linkId, false)
        source.partners.setSharing(linkId, true)
        source.own.upsertCycleEntry(source.own.getAllCycleEntriesSnapshot().single().copy(endDate = date.plusDays(8)))
        val replacement = PeriodBackupContributor(source.own, source.partners).export(writer)
        target.gate.withStableState {
            contributor.import(replacement, contributor.version, reader)
            assertNotEquals(beforeSharing, target.partners.backup())
            assertFalse(target.db.partnerDao().link(linkId)!!.localSharing)
            assertEquals(4L, target.db.partnerDao().link(linkId)!!.localConsentRevision)
            contributor.import(staged, contributor.version, object : BackupReadContext {
                override val isRollback = true
                override suspend fun getFile(relativePath: String): File? = null
            })
        }
        assertEquals(beforeOwn, target.own.getAllSymptomLogsSnapshot())
        assertEquals(beforeCycles, target.own.getAllCycleEntriesSnapshot())
        assertEquals(beforeSharing, target.partners.backup())
    }

    @Test fun `v2 backup restores own data and received history on fresh identity with sharing disconnected`() = runBlocking {
        val (from, to) = pair()
        val id = from.db.partnerDao().links().single().linkId
        from.partners.setSharing(id, true); deliver(from, to)
        val contributor = PeriodBackupContributor(to.own, to.partners)
        val payload = contributor.export(object : BackupWriteContext { override suspend fun putFile(relativePath: String, source: File) = Unit })
        val restored = store(c); restored.approve(a)
        PeriodBackupContributor(restored.own, restored.partners).import(payload, contributor.version, object : BackupReadContext { override suspend fun getFile(relativePath: String): File? = null })
        assertEquals(2, contributor.version)
        assertEquals(to.own.getAllCycleEntriesSnapshot(), restored.own.getAllCycleEntriesSnapshot())
        assertEquals(to.own.getAllSymptomLogsSnapshot(), restored.own.getAllSymptomLogsSnapshot())
        assertEquals(to.db.partnerDao().records(), restored.db.partnerDao().records())
        assertTrue(restored.db.partnerDao().outbox().pendingOnThisDevice(c.deviceId, restored.db.partnerDao().links()).isEmpty())
        assertEquals(PeriodPartnerLink.DISCONNECTED, restored.db.partnerDao().link(id)!!.status)
        assertFalse(restored.db.partnerDao().link(id)!!.localSharing)
        assertTrue(restored.partners.dueFor(a.deviceId).isEmpty())
        rejected { restored.partners.setSharing(id, true) }
    }

    private suspend fun rejected(block: suspend () -> Unit) {
        var rejected = false
        try { block() } catch (_: Exception) { rejected = true }
        assertTrue("Expected rejection", rejected)
    }

    private fun key(seed: Int) = Base64.getEncoder().encodeToString(ByteArray(91) { (it + seed).toByte() })
}
