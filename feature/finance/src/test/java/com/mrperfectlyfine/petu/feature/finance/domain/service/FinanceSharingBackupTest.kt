package com.mrperfectlyfine.petu.feature.finance.domain.service

import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategoryChoices
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import android.content.Context
import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import android.content.ContextWrapper
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.*
import com.mrperfectlyfine.petu.feature.finance.data.repository.RoomFinanceRepositoryImpl
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.domain.split.*
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import kotlinx.coroutines.flow.MutableStateFlow
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.TrackedNotificationApp
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppTracking
import org.mockito.kotlin.any
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceSharingBackupTest {
    private fun testPublicKey(seed: Int): String =
        java.util.Base64.getEncoder().encodeToString(ByteArray(91) { (it + seed).toByte() })
    private val databases = mutableListOf<FinanceDatabase>()
    private val sender = "00000000-0000-0000-0000-000000000001"
    private val receiver = "00000000-0000-0000-0000-000000000002"
    private val readContext = object : BackupReadContext { override suspend fun getFile(relativePath: String): File? = null }
    private val writeContext = object : BackupWriteContext { override suspend fun putFile(relativePath: String, source: File) = Unit }
    private data class Fixture(val profiles: ProfileStore, val db: FinanceDatabase, val splits: SharingRepository, val backup: FinanceBackupContributor, val gate: BackupStateGate, val trackedApps: MutableStateFlow<List<TrackedNotificationApp>>, val consent: MutableStateFlow<Boolean>, val budget: MutableStateFlow<Long?>, val patterns: MutableStateFlow<List<com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPattern>>, val showCorrectionPrompt: MutableStateFlow<Boolean>, val categories: MutableStateFlow<SpendCategoryChoices>)

    private suspend fun fixture(id: String): Fixture {
        val context: Context = RuntimeEnvironment.getApplication()
        val gate = BackupStateGate(context)
        val db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).allowMainThreadQueries().build()
        databases.add(db)
        val phone = object : ContextWrapper(context) {
            private val root = File(context.filesDir, java.util.UUID.randomUUID().toString())
            override fun getFilesDir() = root
            override fun getApplicationContext() = this
        }
        val profiles = ProfileStore(phone, DataStoreFactory(phone))
        profiles.restoreProfileId(id)
        profiles.saveProfile(if (id == sender) "Alice" else "Bob", null)
        profiles.setNearbyEnabled(true)
        val consent = mock<FinanceConsentState>()
        val expandedConsent = MutableStateFlow(true)
        whenever(consent.consentGiven).thenReturn(expandedConsent)
        whenever(consent.setConsentGiven(any())).thenAnswer { expandedConsent.value = it.getArgument(0); Unit }
        val tracked = MutableStateFlow<List<TrackedNotificationApp>>(emptyList())
        val patterns = MutableStateFlow<List<com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPattern>>(emptyList())
        whenever(consent.trackingPatterns).thenReturn(patterns)
        whenever(consent.replaceTrackingPatterns(any())).thenAnswer { patterns.value = it.getArgument(0); Unit }
        whenever(consent.trackedApps).thenReturn(tracked)
        whenever(consent.replaceTrackedApps(any())).thenAnswer { tracked.value = it.getArgument(0); Unit }
        val budgets = mock<com.mrperfectlyfine.petu.feature.finance.domain.budget.FinanceBudgetSettings>()
        val limit = MutableStateFlow<Long?>(null)
        whenever(budgets.monthlyLimitMinor).thenReturn(limit)
        whenever(budgets.setMonthlyLimit(org.mockito.kotlin.anyOrNull())).thenAnswer { limit.value = it.getArgument(0); Unit }
        val rulePreferences = mock<com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRulePreferences>()
        val showCorrectionPrompt = MutableStateFlow(true)
        whenever(rulePreferences.showCorrectionPrompt).thenReturn(showCorrectionPrompt)
        whenever(rulePreferences.setShowCorrectionPrompt(any())).thenAnswer { showCorrectionPrompt.value = it.getArgument(0); Unit }
        val categories = mock<SpendCategorySettings>()
        val choices = MutableStateFlow(SpendCategoryChoices())
        whenever(categories.preferences).thenReturn(choices)
        whenever(categories.restore(any())).thenAnswer { choices.value = it.getArgument(0); Unit }
        val scheduler = mock<AutoBackupScheduler>()
        val repo = RoomFinanceRepositoryImpl(
            db.accountDao(),
            db.txnDao(),
            db.rawMessageDao(),
            db.categoryRuleDao(),
            scheduler,
            gate,
        )
        val people = PeopleRepository(db.peopleDao(), profiles, scheduler, gate)
        return Fixture(
            profiles,
            db,
            SharingRepository(db, profiles, scheduler, people, gate),
            FinanceBackupContributor(repo, consent, db, profiles, mock(), people, budgets, categories, rulePreferences),
            gate,
            tracked,
            expandedConsent,
            limit,
            patterns,
            showCorrectionPrompt,
            choices,
        )
    }

    @Test fun categoryChoicesRoundTripAndLegacyRestoresUseTheOriginalList() = runBlocking {
        val from = fixture(sender)
        from.categories.value = SpendCategoryChoices().withCategory("Gifts", true).withCategory("Rent", false)
        val archive = from.backup.export(writeContext)
        val to = fixture(receiver)
        to.backup.import(archive, 18, readContext)
        assertEquals(from.categories.value, to.categories.value)
        to.backup.import(JsonObject(archive.jsonObject - "categories"), 17, readContext)
        assertEquals(SpendCategoryChoices(), to.categories.value)
    }

    @Test fun versionedAllAppConsentRoundTripsButOlderArchivesNeverGrantExpandedScope() = runBlocking {
        val from = fixture(sender)
        val payload = from.backup.export(writeContext)
        assertEquals(18, from.backup.version)
        val restored = fixture(receiver)
        restored.backup.import(payload, 11, readContext)
        assertTrue(restored.consent.value)
        restored.backup.import(JsonObject(payload.jsonObject - "captureConsentVersion"), 10, readContext)
        assertFalse(restored.consent.value)
        restored.backup.import(payload, 10, readContext)
        assertFalse(restored.consent.value)
    }

    @Test fun correctionPromptChoiceRoundTripsAndLegacyArchivesRestoreDefault() = runBlocking {
        val from = fixture(sender); val into = fixture(receiver)
        from.showCorrectionPrompt.value = false
        val payload = from.backup.export(writeContext)
        into.backup.import(payload, from.backup.version, readContext)
        assertFalse(into.showCorrectionPrompt.value)
        into.backup.import(JsonObject(payload.jsonObject - "showCorrectionPrompt"), 15, readContext)
        assertTrue(into.showCorrectionPrompt.value)
    }

    @Test fun trackingFormatsRoundTripAndOlderArchivesNeverEnableThem() = runBlocking {
        val from = fixture(sender); val into = fixture(receiver)
        val pattern = com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPattern(
            "owned-format", "notification", "dev.synthetic.messages", "Messages", "sent rs.{number} from bank account {number}", 1)
        from.patterns.value = listOf(pattern)
        val payload = from.backup.export(writeContext)
        into.backup.import(payload, from.backup.version, readContext)
        assertEquals(listOf(pattern), into.patterns.value)
        into.backup.import(JsonObject(payload.jsonObject - "trackingPatterns"), 12, readContext)
        assertTrue(into.patterns.value.isEmpty())
    }

    @Test fun trackedAppsAndUnselectedAppHistoryRoundTripAndOlderArchivesUseDefaults() = runBlocking {
        val from = fixture(sender)
        val apps = listOf(TrackedNotificationApp("com.google.android.apps.nbu.paisa.user", "Google Pay", false),
            TrackedNotificationApp("dev.synthetic.chat", "Synthetic Chat", true))
        from.trackedApps.value = apps
        from.budget.value = 500_000L
        val record = RawMessageRecord(id = 123, sourceId = "notification", sender = "dev.synthetic.chat", sourceLabel = "Synthetic Chat",
            body = "Synthetic notification", postedAt = Instant.ofEpochMilli(System.currentTimeMillis() - 60_000), contentHash = "chat-fixture", status = RawMessageStatus.IGNORED_APP_NOT_TRACKED)
        from.db.rawMessageDao().insert(record)
        val payload = from.backup.export(writeContext)
        val restored = fixture(receiver)
        restored.backup.import(payload, 10, readContext)
        assertEquals(apps, restored.trackedApps.value)
        assertEquals(500_000L, restored.budget.value)
        assertEquals(record, restored.db.rawMessageDao().getById(123))
        restored.backup.import(JsonObject(payload.jsonObject - "trackedApps" - "monthlyBudgetMinor"), 9, readContext)
        assertTrue(restored.trackedApps.value.isEmpty())
        assertNull(restored.budget.value)
        assertTrue(NotificationAppTracking.enabled("com.google.android.apps.nbu.paisa.user", "Google Pay", null, restored.trackedApps.value))
        assertFalse(NotificationAppTracking.enabled("dev.synthetic.chat", "Synthetic Chat", null, restored.trackedApps.value))
    }

    @Test fun expiredCapturesAreExcludedFromExportsAndLegacyRestoresWithoutDeletingTransactions() = runBlocking {
        val from = fixture(sender)
        val expired = RawMessageRecord(id = 124, sourceId = "notification", sender = "synthetic.bank",
            body = "Synthetic old payment", postedAt = Instant.EPOCH, contentHash = "expired-history",
            status = RawMessageStatus.IGNORED_NOT_TRANSACTION)
        from.db.rawMessageDao().insert(expired)
        val payload = Json.decodeFromJsonElement<FinanceBackupPayload>(from.backup.export(writeContext))
        assertTrue(payload.rawMessages.isEmpty())
        val restored = fixture(receiver)
        val oldPayload = payload.copy(rawMessages = listOf(expired))
        restored.backup.import(Json.encodeToJsonElement(oldPayload), 14, readContext)
        assertTrue(restored.db.rawMessageDao().getAllSnapshot().isEmpty())
        assertEquals(payload.txns, restored.db.txnDao().getAllSnapshot())
    }

    @Test fun largeRecentHistoryEncryptedRoundTripPreservesNotificationsAndOlderSavedTransactions() = runBlocking {
        val from = fixture(sender)
        val capturedAt = Instant.ofEpochMilli(System.currentTimeMillis() - 60_000)
        val records = (1..140).map { index ->
            RawMessageRecord(id = index.toLong(), sourceId = "notification", sender = "synthetic.bank",
                body = "Synthetic payment ₹55 record $index ".repeat(1_200), postedAt = capturedAt,
                contentHash = "large-history-$index", status = RawMessageStatus.IGNORED_NOT_TRANSACTION)
        }
        records.forEach { from.db.rawMessageDao().insert(it) }
        val txn = Txn(id = 51, amountMinor = 5_500, direction = Direction.DEBIT, merchant = "Synthetic saved payment",
            category = Category.OTHER, occurredAt = Instant.EPOCH, sourceMessageBody = "Original old payment snapshot")
        from.db.txnDao().upsert(txn)
        val payload = from.backup.export(writeContext)
        assertTrue("Fixture must exceed the former envelope cap", payload.toString().toByteArray().size > 4 * 1024 * 1024)
        val context: Context = RuntimeEnvironment.getApplication()
        val crypto = com.mrperfectlyfine.petu.core.backup.BackupCrypto()
        val archive = java.io.ByteArrayOutputStream()
        val exported = com.mrperfectlyfine.petu.core.backup.BackupEngine(context, from.gate).export(
            crypto.encryptingStream(archive, "synthetic-password"), listOf(from.backup), 42)
        assertTrue("Large export failed: $exported", exported is com.mrperfectlyfine.petu.core.common.AppResult.Success)
        val into = fixture(receiver)
        val result = crypto.decryptingOrPlain(archive.toByteArray().inputStream(), "synthetic-password").use {
            com.mrperfectlyfine.petu.core.backup.BackupEngine(context, into.gate).import(it, listOf(into.backup))
        }
        assertTrue("Large import failed: $result", result is com.mrperfectlyfine.petu.core.common.AppResult.Success)
        assertEquals(records, into.db.rawMessageDao().getAllSnapshot().sortedBy { it.id })
        assertEquals(txn, into.db.txnDao().getById(txn.id))
    }

    @Test fun invalidDuplicateTrackedAppsFailBeforeReplacingSavedRecords() = runBlocking {
        val fixture = fixture(sender)
        val payload = Json.decodeFromJsonElement<FinanceBackupPayload>(fixture.backup.export(writeContext))
        val app = TrackedNotificationApp("dev.synthetic.chat", "Chat", true)
        val invalid = Json.encodeToJsonElement(payload.copy(trackedApps = listOf(app, app)))
        val existing = fixture.db.rawMessageDao().getAllSnapshot()
        assertTrue(runCatching { fixture.backup.import(invalid, 10, readContext) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(existing, fixture.db.rawMessageDao().getAllSnapshot())
    }

    @Test fun analysisRulesPromptsVersionsAndPinnedSpendsSurviveFullRestore() = runBlocking {
        val from = fixture(sender)
        val ruleRepository = AnalysisRuleRepository(from.db, mock(), from.gate)
        val first = ruleRepository.save(AnalysisRule(
            id = "swiggy-rule", name = "Swiggy purchases", matchText = "Paid INR {number} to SWIGGY.",
            fields = "title,category", prompt = "Title: Swiggy order\nCategory: Office lunches",
            exampleMessage = "Paid INR 420 to SWIGGY.", sender = "bank", sourceId = "notification",
        ))
        val latest = ruleRepository.save(first.copy(prompt = first.prompt + "\nIgnore cashback totals.", enabled = false))
        from.db.txnDao().upsert(Txn(
            id = 42, amountMinor = 42_000, direction = Direction.DEBIT, merchant = "Swiggy order",
            category = Category.OTHER, customCategory = "Office lunches", occurredAt = Instant.EPOCH,
            sourceId = "notification", sourceSender = "bank", sourceMessageBody = first.exampleMessage,
            analysisRuleJson = AnalysisRules.encode(first),
            aiAnalysisStatus = "PENDING", aiModelId = "gemini-2.5-flash", aiJobId = "old-job",
        ))
        from.db.analysisRuleDao().upsertPreview(AnalysisRulePreview(
            id = "temporary-preview", ruleJson = AnalysisRules.encode(first),
            modelId = "gemini-2.5-flash", postedAtEpochMs = 0,
        ))
        val exported = from.backup.export(writeContext)
        assertFalse(exported.toString().contains("temporary-preview"))
        val restored = fixture(receiver)
        restored.backup.import(exported, 9, readContext)
        assertEquals(latest, restored.db.analysisRuleDao().get(first.id))
        assertEquals(2, restored.db.analysisRuleDao().versions(first.id).size)
        val txn = restored.db.txnDao().getById(42)!!
        assertEquals(first, AnalysisRules.decode(txn.analysisRuleJson))
        assertEquals("notification", txn.sourceId)
        assertEquals("bank", txn.sourceSender)
        assertEquals("gemini-2.5-flash", txn.aiModelId)
        assertNotEquals("old-job", txn.aiJobId)
        assertFalse(txn.aiJobId.isNullOrBlank())
        assertNull(restored.db.analysisRuleDao().getPreview("temporary-preview"))
    }

    @Test fun olderBackupsDefaultToNoAnalysisRules() = runBlocking {
        val from = fixture(sender)
        val exported = from.backup.export(writeContext).jsonObject
        val legacy = JsonObject(exported - "analysisRules" - "analysisRuleVersions")
        val restored = fixture(receiver)
        restored.backup.import(legacy, 8, readContext)
        assertTrue(restored.db.analysisRuleDao().snapshot().isEmpty())
        assertTrue(restored.db.analysisRuleDao().versionsSnapshot().isEmpty())
    }
    private suspend fun queued(from: Fixture): SplitTransfer {
        from.splits.remember(NearbyProfile(receiver, "Bob", publicKey = testPublicKey(2)))
        from.splits.savePerson(receiver, "My private nickname")
        from.splits.queueSplit(Txn(amountMinor = 33_920, direction = Direction.DEBIT, merchant = "Dinner", category = Category.OTHER,
            occurredAt = Instant.parse("2026-09-19T10:00:00Z")), listOf(receiver))
        return splitJson.decodeFromString(SplitTransfer.serializer(), from.db.sharingDao().outboxSnapshot().single().payloadJson)
    }
    @After fun close() { databases.forEach { it.close() } }

    @Test fun `backup restores queue and personal amount together on the same device`() = runBlocking {
        val from = fixture(sender)
        val transfer = queued(from)
        val exported = from.backup.export(writeContext)
        from.db.txnDao().deleteAll()
        from.db.sharingDao().clearOutbox()
        from.db.peopleDao().deleteAllPeople()
        from.backup.import(exported, from.backup.version, readContext)
        assertEquals(16_960L, from.db.txnDao().getAllSnapshot().single().amountMinor)
        val delivery = from.db.sharingDao().outboxSnapshot().single()
        assertEquals(transfer.transferId, delivery.transferId)
        assertEquals("PENDING", delivery.status)
        assertEquals("My private nickname", from.db.peopleDao().person(receiver)!!.nickname)
        assertEquals(testPublicKey(2), from.db.peopleDao().person(receiver)!!.publicKey)
        assertTrue(from.db.peopleDao().person(receiver)!!.isSaved)
    }

    @Test fun `backup preserves pending local AI enrichment state`() = runBlocking {
        val from = fixture(sender)
        from.db.txnDao().upsert(
            Txn(
                id = 42,
                amountMinor = 5600,
                direction = Direction.DEBIT,
                merchant = "your paytm wallet",
                category = Category.OTHER,
                occurredAt = Instant.parse("2026-09-22T10:00:00Z"),
                source = TxnSource.NOTIFICATION,
                sourceMessageBody = "Rs. 56 debited from your paytm wallet for irctc train booking",
                aiAnalysisStatus = "PENDING",
                aiModelId = "local-qwen3-0.6b-direct",
                aiJobId = "finance-job-42",
            ),
        )

        val exported = from.backup.export(writeContext)
        from.db.txnDao().deleteAll()
        from.backup.import(exported, from.backup.version, readContext)

        val restored = from.db.txnDao().getById(42)!!
        assertEquals("PENDING", restored.aiAnalysisStatus)
        assertEquals("local-qwen3-0.6b-direct", restored.aiModelId)
        assertNotEquals("finance-job-42", restored.aiJobId)
        assertFalse(restored.aiJobId.isNullOrBlank())
        assertEquals(
            "Rs. 56 debited from your paytm wallet for irctc train booking",
            restored.sourceMessageBody,
        )
    }

    @Test fun `backup preserves pending selected online AI enrichment state`() = runBlocking {
        val from = fixture(sender)
        from.db.txnDao().upsert(
            Txn(
                id = 42,
                amountMinor = 5600,
                direction = Direction.DEBIT,
                merchant = "your paytm wallet",
                category = Category.OTHER,
                occurredAt = Instant.parse("2026-09-22T10:00:00Z"),
                source = TxnSource.NOTIFICATION,
                sourceMessageBody = "Rs. 56 debited from your paytm wallet for irctc train booking",
                aiAnalysisStatus = "PENDING",
                aiModelId = "gemini-3.8-flash",
                aiJobId = "finance-job-42",
            ),
        )

        val exported = from.backup.export(writeContext)
        from.db.txnDao().deleteAll()
        from.backup.import(exported, from.backup.version, readContext)

        val restored = from.db.txnDao().getById(42)!!
        assertEquals("PENDING", restored.aiAnalysisStatus)
        assertEquals("gemini-3.8-flash", restored.aiModelId)
        assertNotEquals("finance-job-42", restored.aiJobId)
        assertFalse(restored.aiJobId.isNullOrBlank())
        assertEquals(
            "Rs. 56 debited from your paytm wallet for irctc train booking",
            restored.sourceMessageBody,
        )
    }

    @Test fun `backup preserves split edit history and original timestamp`() = runBlocking {
        val from = fixture(sender)
        queued(from)
        val original = from.db.txnDao().getAllSnapshot().single()
        from.splits.editSplit(original, listOf(100, 0), includedParticipantIds = setOf(sender))

        val edited = from.db.txnDao().getAllSnapshot().single()
        val split = edited.splitInfoOrNull()!!
        assertEquals(2, split.revision)
        assertEquals(1, split.editHistory.size)
        assertEquals(original.occurredAt.toEpochMilli(), edited.originalOccurredAtEpochMs)

        val exported = from.backup.export(writeContext)
        from.db.txnDao().deleteAll()
        from.db.sharingDao().clearOutbox()
        from.backup.import(exported, from.backup.version, readContext)

        val restored = from.db.txnDao().getAllSnapshot().single()
        val restoredSplit = restored.splitInfoOrNull()!!
        assertEquals(2, restoredSplit.revision)
        assertEquals(1, restoredSplit.editHistory.size)
        assertEquals(listOf(100, 0), restoredSplit.allocationPercents)
        assertFalse(restoredSplit.participants.last().included)
        assertEquals(0L, restoredSplit.participants.last().amountMinor)
        assertTrue(restoredSplit.editHistory.single().participants.last().included)
        val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), from.db.sharingDao().outboxSnapshot().single().payloadJson)
        assertFalse(transfer.split.participants.last().included)
        assertEquals(original.occurredAt.toEpochMilli(), restored.originalOccurredAtEpochMs)
    }

    @Test fun `ownerless legacy backup rebinds queued edit history to the current profile`() = runBlocking {
        val from = fixture(sender)
        queued(from)
        val original = from.db.txnDao().getAllSnapshot().single()
        from.splits.editSplit(original, listOf(60, 40))

        val newSender = "00000000-0000-0000-0000-000000000004"
        val other = fixture(newSender)
        other.backup.import(JsonObject(from.backup.export(writeContext).jsonObject - "ownerDeviceId"), from.backup.version, readContext)

        val restored = other.db.txnDao().getAllSnapshot().single().splitInfoOrNull()!!
        assertEquals(newSender, restored.senderDeviceId)
        assertEquals(newSender, restored.participants.first().deviceId)
        assertEquals(newSender, restored.editHistory.single().participants.first().deviceId)

        val pending = other.db.sharingDao().outboxSnapshot().single()
        val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), pending.payloadJson)
        assertEquals(newSender, transfer.split.senderDeviceId)
        assertEquals(newSender, transfer.split.editHistory.single().participants.first().deviceId)
    }

    @Test fun `one settlement group survives moving to a new phone with a different key and name`() = runBlocking {
        val samsung = fixture(sender)
        val krishna = fixture(receiver)
        val pixel = fixture("00000000-0000-0000-0000-000000000003")
        val installation = pixel.profiles.installationId()
        val old = NearbyProfile(sender, "Khushi Samsung", publicKey = testPublicKey(1))
        krishna.splits.remember(old)
        krishna.splits.savePerson(sender, old.name)
        krishna.splits.receiveSplit(old, queued(samsung))
        val archive = samsung.backup.export(writeContext)
        pixel.backup.import(archive, samsung.backup.version, readContext)
        assertEquals(installation, pixel.profiles.installationId())
        assertEquals(archive.jsonObject["ownerDeviceId"], pixel.backup.export(writeContext).jsonObject["ownerDeviceId"])
        pixel.profiles.saveProfile("Khushi Pixel", null)
        val profile = pixel.profiles.snapshot()
        val migrated = NearbyProfile(profile.deviceId, profile.name, publicKey = testPublicKey(3))
        krishna.splits.remember(migrated)
        assertFalse(krishna.db.peopleDao().person(sender)!!.isSaved)
        krishna.splits.savePerson(sender, migrated.name)
        pixel.splits.queueSplit(Txn(amountMinor = 200, direction = Direction.DEBIT, merchant = "Tea",
            category = Category.OTHER, occurredAt = Instant.parse("2026-09-20T10:00:00Z")), listOf(receiver))
        val fresh = pixel.splits.dueFor(receiver).single()
        krishna.splits.receiveSplit(migrated, splitJson.decodeFromString(SplitTransfer.serializer(), fresh.payloadJson))
        val balance = friendBalances(krishna.db.txnDao().getAllSnapshot(), emptyList()).single()
        assertEquals(sender, balance.peerId)
        assertEquals(2, balance.entries.size)
        assertEquals(-17_060L, balance.net.longValueExact())
        val repository = SettlementRepository(krishna.db, krishna.gate, mock())
        repository.settle(balance, krishna.gate.captureCommandGeneration())
        assertTrue(friendBalances(krishna.db.txnDao().splitSnapshot(), krishna.db.settlementDao().snapshot()).isEmpty())
    }

    @Test fun `invalid backup identity leaves the current profile intact`() = runBlocking {
        val phone = fixture(sender)
        val archive = phone.backup.export(writeContext).jsonObject
        val malformed = JsonObject(archive + ("ownerDeviceId" to kotlinx.serialization.json.JsonPrimitive("bad")))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { phone.backup.import(malformed, phone.backup.version, readContext) }
        }
        assertEquals(sender, phone.profiles.snapshot().deviceId)
    }

    @Test fun `new installation keeps the original profile and pauses pending delivery`() = runBlocking {
        val from = fixture(sender)
        queued(from)
        val newSender = "00000000-0000-0000-0000-000000000003"
        val other = fixture(newSender)
        other.backup.import(from.backup.export(writeContext), from.backup.version, readContext)

        val restoredTxn = other.db.txnDao().getAllSnapshot().single()
        assertEquals(16_960L, restoredTxn.amountMinor)
        assertEquals(sender, restoredTxn.splitInfoOrNull()!!.senderDeviceId)

        val pending = other.db.sharingDao().outboxSnapshot().single()
        assertEquals("PENDING", pending.status)
        val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), pending.payloadJson)
        assertEquals(sender, transfer.split.senderDeviceId)
        assertTrue(other.splits.dueFor(receiver).isEmpty())
        other.splits.retryPending()
        assertEquals(pending.transferId, other.splits.dueFor(receiver).single().transferId)
    }

    @Test fun `restoring an older receiver backup keeps replay tombstones`() = runBlocking {
        val from = fixture(sender)
        val transfer = queued(from)
        val to = fixture(receiver)
        to.splits.remember(NearbyProfile(sender, "Alice", publicKey = testPublicKey(1))); to.splits.savePerson(sender, "Alice")
        val before = to.backup.export(writeContext)
        to.splits.receiveSplit(NearbyProfile(sender, "Alice", publicKey = testPublicKey(1)), transfer)
        to.backup.import(before, to.backup.version, readContext)
        assertTrue(to.db.txnDao().getAllSnapshot().isEmpty())
        assertEquals(1, to.db.sharingDao().receiptSnapshot().size)
        assertFalse(to.splits.receiveSplit(NearbyProfile(sender, "Alice", publicKey = testPublicKey(1)), transfer).created)
        assertTrue(to.db.txnDao().getAllSnapshot().isEmpty())
    }

    @Test fun `first seen removal metadata survives restore and prevents a late original expense`() = runBlocking {
        val from = fixture(sender)
        val first = queued(from)
        from.splits.editSplit(from.db.txnDao().getAllSnapshot().single(), listOf(100, 0), includedParticipantIds = setOf(sender))
        val removal = splitJson.decodeFromString(SplitTransfer.serializer(), from.db.sharingDao().outboxSnapshot().single().payloadJson)
        val to = fixture(receiver)
        val senderProfile = NearbyProfile(sender, "Alice", publicKey = testPublicKey(1))
        to.splits.remember(senderProfile);to.splits.savePerson(sender, "Alice")
        assertFalse(to.splits.receiveSplit(senderProfile, removal).created)
        assertTrue(to.db.txnDao().getAllSnapshot().isEmpty())
        val backup = to.backup.export(writeContext)
        to.db.sharingDao().clearReceipts()
        to.backup.import(backup, to.backup.version, readContext)
        assertNotNull(to.db.sharingDao().receipt(removal.transferId)!!.revisionJson)
        assertFalse(to.splits.receiveSplit(senderProfile, first).created)
        assertTrue(to.db.txnDao().getAllSnapshot().isEmpty())
    }

    @Test fun `legacy imported and retained receipts hydrate before an older restore removes the ledger`() = runBlocking {
        val from = fixture(sender)
        val first = queued(from)
        from.splits.editSplit(from.db.txnDao().getAllSnapshot().single(), listOf(100, 0), includedParticipantIds = setOf(sender))
        val removal = splitJson.decodeFromString(SplitTransfer.serializer(), from.db.sharingDao().outboxSnapshot().single().payloadJson)
        val legacy = fixture(receiver)
        val senderProfile = NearbyProfile(sender, "Alice", publicKey = testPublicKey(1))
        legacy.splits.remember(senderProfile);legacy.splits.savePerson(sender, "Alice")
        val txnId = legacy.db.txnDao().upsert(Txn(amountMinor = 0, direction = Direction.DEBIT,
            merchant = "Dinner", category = Category.OTHER, occurredAt = Instant.EPOCH,
            source = TxnSource.NEARBY_SPLIT, splitGroupId = removal.split.groupId,
            originalAmountMinor = removal.split.originalAmountMinor,
            splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), removal.split)))
        legacy.db.sharingDao().insertReceipt(ReceivedSplit(removal.transferId, txnId, 1))
        val archive = legacy.backup.export(writeContext)
        val restored = fixture(receiver)
        val emptyArchive = restored.backup.export(writeContext)
        restored.backup.import(archive, 13, readContext)
        val hydrated = restored.db.sharingDao().receipt(removal.transferId)!!
        assertNotNull(hydrated.revisionJson)
        assertNull(hydrated.payloadDigest)
        restored.db.sharingDao().updateReceipt(hydrated.copy(revisionJson = null))
        restored.backup.import(emptyArchive, 13, readContext)
        assertTrue(restored.db.txnDao().getAllSnapshot().isEmpty())
        assertNotNull(restored.db.sharingDao().receipt(removal.transferId)!!.revisionJson)
        restored.splits.remember(senderProfile);restored.splits.savePerson(sender, "Alice")
        val result = restored.splits.receiveSplit(senderProfile, first)
        assertTrue(result.accepted)
        assertFalse(result.created)
        assertTrue(restored.db.txnDao().getAllSnapshot().isEmpty())
        assertFalse(restored.splits.receiveSplit(senderProfile, removal).created)
        assertEquals(removal.digest(), restored.db.sharingDao().receipt(removal.transferId)!!.payloadDigest)

        // A retained legacy receipt can outlive its transaction, with a different ID
        // from the restored ledger. Merge by transfer identity, preserving the receipt.
        val collision = fixture(receiver)
        val retained = ReceivedSplit(removal.transferId, txnId + 100, 123)
        collision.db.sharingDao().insertReceipt(retained)
        collision.backup.import(archive, 13, readContext)
        val merged = collision.db.sharingDao().receipt(removal.transferId)!!
        assertEquals(retained.copy(revisionJson = hydrated.revisionJson), merged)
        collision.db.txnDao().deleteById(collision.db.txnDao().getAllSnapshot().single().id)
        collision.splits.remember(senderProfile);collision.splits.savePerson(sender, "Alice")
        assertFalse(collision.splits.receiveSplit(senderProfile, first).created)
        assertTrue(collision.db.txnDao().getAllSnapshot().isEmpty())

        legacy.db.sharingDao().updateReceipt(legacy.db.sharingDao().receipt(removal.transferId)!!.copy(payloadDigest = removal.digest()))
        val conflicting = fixture(receiver)
        val conflictingReceipt = retained.copy(payloadDigest = "f".repeat(64))
        conflicting.db.sharingDao().insertReceipt(conflictingReceipt)
        assertTrue(runCatching { conflicting.backup.import(legacy.backup.export(writeContext), 13, readContext) }.isFailure)
        assertEquals(conflictingReceipt, conflicting.db.sharingDao().receipt(removal.transferId))
        assertTrue(conflicting.db.txnDao().getAllSnapshot().isEmpty())
    }

    @Test fun `restoring an older sender backup keeps delivered status`() = runBlocking {
        val from = fixture(sender)
        val transfer = queued(from)
        val before = from.backup.export(writeContext)
        from.db.sharingDao().markDelivered(transfer.transferId)

        from.backup.import(before, from.backup.version, readContext)

        assertEquals("DELIVERED", from.db.sharingDao().pending(transfer.transferId)!!.status)
        assertTrue(from.splits.dueFor(receiver).isEmpty())
    }

    @Test fun `rollback restores staged pending delivery and exact receipts`() = runBlocking {
        val from = fixture(sender)
        val transfer = queued(from)
        val stagedPending = from.db.sharingDao().pending(transfer.transferId)!!.copy(
            attempts = 2, nextAttemptAt = 1234L, lastError = "Previous explicit attempt failed",
        )
        from.db.sharingDao().upsertPending(stagedPending)
        val stagedReceipt = ReceivedSplit("staged-receipt", 99L, 100L, null)
        from.db.sharingDao().insertReceipt(stagedReceipt)
        val before = from.backup.export(writeContext)

        // A later contributor fails after Finance has installed attempted-import state.
        from.profiles.restoreProfileId("00000000-0000-0000-0000-000000000003")
        from.db.sharingDao().markDelivered(transfer.transferId)
        from.db.sharingDao().updateReceipt(stagedReceipt.copy(payloadDigest = "attempted-import-digest"))
        from.db.sharingDao().insertReceipt(ReceivedSplit("attempted-import-only", 100L, 200L, "new-digest"))
        val rollback = object : BackupReadContext {
            override val isRollback = true
            override suspend fun getFile(relativePath: String): File? = null
        }
        from.backup.import(before, from.backup.version, rollback)

        assertEquals(sender, from.profiles.snapshot().deviceId)
        assertEquals(stagedPending, from.db.sharingDao().pending(transfer.transferId))
        assertEquals(listOf(stagedReceipt), from.db.sharingDao().receiptSnapshot())
        assertTrue(from.splits.dueFor(receiver).isEmpty())
        from.splits.retryPending()
        assertEquals(transfer.transferId, from.splits.dueFor(receiver).single().transferId)
    }

    @Test fun `failed import rolls back ledger and queue as one transaction`() = runBlocking {
        val from = fixture(sender)
        queued(from)
        val exported = from.backup.export(writeContext)
        val original = Json.decodeFromJsonElement<FinanceBackupPayload>(exported)
        val changed = original.copy(txns = original.txns.map { it.copy(merchant = "Different name") }, savedPeople = emptyList())
        from.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_txns BEFORE INSERT ON txns BEGIN SELECT RAISE(ABORT, 'simulated failure'); END")
        assertTrue(runCatching { from.backup.import(Json.encodeToJsonElement(changed), from.backup.version, readContext) }.isFailure)
        assertEquals("Dinner", from.db.txnDao().getAllSnapshot().single().merchant)
        assertEquals(1, from.db.sharingDao().outboxSnapshot().size)
        assertNotNull(from.db.peopleDao().person(receiver))
    }

    @Test fun `backup restores custom category use order and untracked captures`() = runBlocking {
        val from = fixture(sender)
        val whenCaptured = Instant.ofEpochMilli(System.currentTimeMillis() - 60_000)
        from.db.txnDao().upsert(
            Txn(
                id = 42,
                amountMinor = 5600,
                direction = Direction.DEBIT,
                merchant = "Gift shop",
                category = Category.OTHER,
                customCategory = "Gifts",
                categoryUsedAtEpochMs = 123456L,
                occurredAt = whenCaptured,
            ),
        )
        from.db.rawMessageDao().insert(
            RawMessageRecord(
                sourceId = "notification",
                sender = "com.example.bank",
                sourceLabel = "Bank",
                body = "A message the detector skipped",
                postedAt = whenCaptured,
                contentHash = "untracked-capture",
                status = RawMessageStatus.IGNORED_NOT_TRANSACTION,
            ),
        )
        val exported = from.backup.export(writeContext)
        val restored = fixture(receiver)
        restored.backup.import(exported, from.backup.version, readContext)
        val txn = restored.db.txnDao().getById(42)!!
        assertEquals("Gifts", txn.categoryLabel)
        assertEquals(123456L, txn.categoryUsedAtEpochMs)
        val message = restored.db.rawMessageDao().getAllSnapshot().single()
        assertEquals("Bank", message.sourceLabel)
        assertEquals("A message the detector skipped", message.body)
        assertEquals(RawMessageStatus.IGNORED_NOT_TRANSACTION, message.status)
        assertNull(message.resultingTxnId)
    }

    @Test fun `older backup without category use timestamp remains importable`() = runBlocking {
        val from = fixture(sender)
        queued(from)
        val original = from.db.txnDao().getAllSnapshot().single()
        from.db.txnDao().upsert(original.copy(categoryUsedAtEpochMs = 123456L))
        val exported = from.backup.export(writeContext).jsonObject
        val legacyTxns = JsonArray(exported.getValue("txns").jsonArray.map { row ->
            JsonObject(row.jsonObject - "categoryUsedAtEpochMs")
        })
        val legacyPayload = JsonObject(exported + ("txns" to legacyTxns))
        // Restore the owner's backup without rebinding it to an existing split participant.
        val restored = fixture(sender)
        restored.backup.import(legacyPayload, 7, readContext)
        assertNull(restored.db.txnDao().getAllSnapshot().single().categoryUsedAtEpochMs)
    }
    @Test fun failedAnalysisAndDeliveryRemainFailedAfterRestoreUntilExplicitRetry() = runBlocking {
        val from = fixture(sender)
        queued(from)
        val txn = from.db.txnDao().getAllSnapshot().single()
        from.db.txnDao().upsert(txn.copy(aiAnalysisStatus = "FAILED", aiAnalysisError = "Temporary outage",
            aiJobId = "failed-job", aiModelId = "gemini-2.5-flash"))
        val transfer = from.db.sharingDao().outboxSnapshot().single()
        from.splits.markFailed(transfer.transferId)
        val other = fixture(sender)
        other.backup.import(from.backup.export(writeContext), from.backup.version, readContext)
        val restored = other.db.txnDao().getAllSnapshot().single()
        assertEquals("FAILED", restored.aiAnalysisStatus)
        assertEquals("Temporary outage", restored.aiAnalysisError)
        assertNotEquals("failed-job", restored.aiJobId)
        assertTrue(other.splits.dueFor(receiver).isEmpty())
        other.splits.retryPending()
        assertEquals(transfer.transferId, other.splits.dueFor(receiver).single().transferId)
    }

    @Test fun `settling net shares survives export and leaves only later adjustments and new splits open`() = runBlocking {
        val from = fixture(sender)
        val outgoing = queued(from)
        val own = from.db.txnDao().getAllSnapshot().single()
        val incomingId = java.util.UUID.randomUUID().toString()
        val incoming = outgoing.split.copy(
            groupId = incomingId,
            originalAmountMinor = 12_000,
            senderDeviceId = receiver,
            senderName = "Bob",
            participants = listOf(SplitPerson(receiver, "Bob", amountMinor = 5_040), SplitPerson(sender, "Alice", amountMinor = 6_960)),
            allocationPercents = null,
        )
        from.db.txnDao().upsert(own.copy(id = 0, merchant = "Taxi", source = TxnSource.NEARBY_SPLIT,
            amountMinor = 6_960, originalAmountMinor = 12_000, splitGroupId = incomingId,
            splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), incoming)))
        val repository = SettlementRepository(from.db, from.gate, mock())
        val reviewed = friendBalances(from.db.txnDao().splitSnapshot(), emptyList()).single()
        assertEquals(10_000L, reviewed.net.longValueExact())
        assertEquals(2, reviewed.entries.size)
        repository.settle(reviewed, repository.captureGeneration())
        val history = from.db.settlementDao().snapshot()
        assertEquals(reviewed.entries.map { it.share }, history.single().shares)
        assertTrue(friendBalances(from.db.txnDao().splitSnapshot(), history).isEmpty())
        assertTrue(runCatching { repository.settle(reviewed, repository.captureGeneration()) }.isFailure)
        assertEquals(history, from.db.settlementDao().snapshot())

        from.splits.editSplit(own, listOf(60, 40))
        from.splits.queueSplit(Txn(amountMinor = 10_000, direction = Direction.DEBIT, merchant = "Coffee",
            category = Category.OTHER, occurredAt = own.occurredAt.minusSeconds(3600)), listOf(receiver))
        val restored = fixture(sender)
        restored.backup.import(from.backup.export(writeContext), from.backup.version, readContext)
        assertEquals(history, restored.db.settlementDao().snapshot())
        val newBalance = friendBalances(restored.db.txnDao().splitSnapshot(), history).single()
        assertEquals(1_608L, newBalance.net.longValueExact())
        assertEquals(setOf("Dinner", "Coffee"), newBalance.entries.map { it.share.title }.toSet())

        val restoredRepository = SettlementRepository(restored.db, restored.gate, mock())
        restoredRepository.undo(history.single(), restoredRepository.captureGeneration())
        assertEquals(11_608L, friendBalances(restored.db.txnDao().splitSnapshot(), emptyList()).single().net.longValueExact())
        assertTrue(restored.db.settlementDao().snapshot().isEmpty())
    }

    @Test fun `account mapping roundtrips with its account and old rule snapshots remain readable`() = runBlocking {
        val from = fixture(sender)
        from.db.accountDao().upsert(com.mrperfectlyfine.petu.feature.finance.data.model.Account(id = 7, name = "Swiggy money", type = com.mrperfectlyfine.petu.feature.finance.data.model.AccountType.WALLET))
        val rule = com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule(id = "wallet", name = "Swiggy", matchText = "swiggy", fields = "title", prompt = "Title: Swiggy", exampleMessage = "swiggy", accountId = 7)
        from.db.analysisRuleDao().upsert(rule)
        val to = fixture(receiver)
        to.backup.import(from.backup.export(writeContext), from.backup.version, readContext)
        assertEquals(7L, to.db.analysisRuleDao().snapshot().single().accountId)
        assertEquals("Swiggy money", to.db.accountDao().getAllSnapshot().single().name)
        from.db.accountDao().deleteAll()
        assertTrue(runCatching { to.backup.import(from.backup.export(writeContext), from.backup.version, readContext) }.isFailure)
        assertEquals("Swiggy money", to.db.accountDao().getAllSnapshot().single().name)
        val oldJson = "{\"id\":\"old\",\"name\":\"Old\",\"matchText\":\"swiggy\",\"fields\":\"title\",\"prompt\":\"Title: Swiggy\",\"exampleMessage\":\"swiggy\"}"
        assertNull(com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules.decode(oldJson)!!.accountId)
    }

}
