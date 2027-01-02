package com.mrperfectlyfine.petu.feature.period.domain.sharing

import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyReceiveResult
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyTransfer
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.feature.period.data.db.PeriodDatabase
import com.mrperfectlyfine.petu.feature.period.data.model.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Singleton
class PeriodPartnerRepository @Inject constructor(
    private val db: PeriodDatabase,
    private val profiles: ProfileStore,
    private val people: PeopleRepository,
    private val scheduler: AutoBackupScheduler,
    private val stability: BackupStateGate,
) {
    private val dao get() = db.partnerDao()
    val links = dao.observeLinks()
    val records = dao.observeRecords()
    val sent = dao.observeSent()
    val outbox = dao.observeOutbox()
    val incomingInvitation = combine(links, people.people, profiles.profile, stability.state) { all, saved, profile, state ->
        all.firstOrNull { link ->
            state.isStable && link.status == PeriodPartnerLink.INCOMING && link.localDeviceId == profile.deviceId &&
                saved.any { it.deviceId == link.peerDeviceId && it.isSaved && it.publicKey == link.peerPublicKey }
        }
    }.distinctUntilChanged()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            combine(people.people, links, stability.state) { _, _, _ -> Unit }.collect {
                try {
                    // Re-read after acquiring the gate; an import's intermediate
                    // People pin must never permanently invalidate consent.
                    stability.withStableState { refreshTrust() }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { /* Transport independently checks current trust before every attempt. */ }
            }
        }
    }

    suspend fun invite(peerId: String) = stability.withStableState {
        val local = profiles.ensureDeviceId()
        val person = checkNotNull(people.savedPerson(peerId)) { "Save and approve this person in People and Sharing first." }
        check(!person.publicKey.isNullOrBlank() && peerId != local) { "Reconnect and approve this person first." }
        NearbyProfile(person.deviceId, person.profileName, publicKey = checkNotNull(person.publicKey)).validate()
        db.withTransaction {
            check(dao.links().none { it.isActive }) { "End your current partner connection before inviting someone else." }
            val link = PeriodPartnerLink(
                linkId = uuid(), localDeviceId = local, peerDeviceId = peerId,
                peerName = person.profileName, peerPublicKey = checkNotNull(person.publicKey),
                localStreamId = uuid(), status = PeriodPartnerLink.OUTGOING,
            )
            dao.putLink(link)
            queue(link, PeriodPartnerBody.Invite)
        }
        scheduler.requestBackup()
    }

    suspend fun accept(linkId: String) = stability.withStableState {
        db.withTransaction {
            val link = checkNotNull(dao.link(linkId))
            check(link.status == PeriodPartnerLink.INCOMING && isTrusted(link)) { "Reconnect and approve this person before accepting." }
            check(dao.links().none { it.isActive && it.linkId != linkId }) { "You already have a partner connection." }
            val accepted = link.copy(status = PeriodPartnerLink.ACCEPTED)
            dao.putLink(accepted)
            queue(accepted, PeriodPartnerBody.Accept)
        }
        scheduler.requestBackup()
    }

    suspend fun decline(linkId: String) = stability.withStableState {
        db.withTransaction {
            val link = checkNotNull(dao.link(linkId))
            check(link.status == PeriodPartnerLink.INCOMING)
            dao.putLink(link.copy(status = PeriodPartnerLink.DECLINED))
            dao.clearPending(linkId)
            queue(link, PeriodPartnerBody.Decline)
        }
        scheduler.requestBackup()
    }

    suspend fun setSharing(linkId: String, enabled: Boolean) = stability.withStableState {
        db.withTransaction {
            val link = checkNotNull(dao.link(linkId))
            check(link.status == PeriodPartnerLink.ACCEPTED && link.localDeviceId == profiles.ensureDeviceId()) { "A new accepted partner connection is needed." }
            if (enabled) {
                check(isInviter(linkId)) { "Only the person who sent the invitation can share history." }
                check(isTrusted(link)) { "Approve this connection in People and Sharing before sharing." }
            }
            if (link.localSharing == enabled) return@withTransaction
            val changed = link.copy(localSharing = enabled, localConsentRevision = next(link.localConsentRevision))
            dao.putLink(changed)
            // A disabled/new consent generation cannot deliver an old health item.
            clearPendingHealth(linkId)
            dao.clearSent(linkId)
            queue(changed, PeriodPartnerBody.Consent(changed.localConsentRevision, enabled))
            if (enabled) publishOwnRecords(changed)
        }
        scheduler.requestBackup()
    }

    suspend fun end(linkId: String) = stability.withStableState {
        db.withTransaction {
            val link = checkNotNull(dao.link(linkId))
            if (!link.isActive) return@withTransaction
            dao.putLink(link.copy(status = PeriodPartnerLink.ENDED, localSharing = false, remoteSharing = false))
            dao.clearRecords(linkId)
            dao.clearSent(linkId)
            dao.clearPending(linkId)
            // A restored foreign identity cannot impersonate the archived sender.
            if (link.localDeviceId == profiles.ensureDeviceId()) queue(link, PeriodPartnerBody.Unlink)
        }
        scheduler.requestBackup()
    }

    /** Called after an own mutation. Import uses [restore] under the exclusive gate. */
    suspend fun ownDataChanged() = stability.withStableState {
        ownDataChangedUnderStableState()
        scheduler.requestBackup()
    }

    internal suspend fun ownDataChangedUnderStableState() {
        db.withTransaction {
            dao.links().filter { it.status == PeriodPartnerLink.ACCEPTED && it.localSharing }
                .forEach { publishOwnRecords(it) }
        }
    }

    private suspend fun clearPendingHealth(linkId: String) {
        dao.outbox().filter { it.linkId == linkId && it.status != PeriodPartnerDelivery.DELIVERED }.forEach {
            when (PeriodPartnerTransfer.decode(it.payloadJson).body) {
                is PeriodPartnerBody.Consent, is PeriodPartnerBody.Upsert, is PeriodPartnerBody.Delete -> dao.deleteDelivery(it.transferId)
                else -> Unit // Acceptance must still reach the inviter before data.
            }
        }
    }

    private suspend fun publishOwnRecords(initial: PeriodPartnerLink) {
        if (initial.localDeviceId != profiles.ensureDeviceId() || !isInviter(initial.linkId)) return
        var link = initial
        val current = buildList<PeriodSharedRecord> {
            db.cycleEntryDao().getAllSnapshot().sortedBy { it.id }.forEach {
                add(PeriodSharedRecord.Cycle(it.id, it.startDate, it.endDate))
            }
            db.symptomLogDao().getAllSnapshot().groupBy { it.date }.toSortedMap().forEach { (date, logs) ->
                val notes = logs.sortedBy { it.id }.mapNotNull { it.note }.distinct()
                add(PeriodSharedRecord.Symptoms(date, SymptomTag.entries.filter { tag -> logs.any { it.tag == tag } }, notes.firstOrNull(), notes.drop(1)))
            }
        }.associateBy { it.key }
        val previous = dao.sent().filter { it.linkId == link.linkId }.associateBy { it.recordKey }
        for ((key, record) in current) {
            val content = periodPartnerJson.encodeToString(PeriodSharedRecord.serializer(), record)
            val prior = previous[key]
            if (prior?.consentRevision == link.localConsentRevision && prior.contentJson == content) continue
            link = link.copy(nextDataRevision = next(link.nextDataRevision))
            val body = PeriodPartnerBody.Upsert(link.localConsentRevision, link.nextDataRevision, record)
            val error = try {
                queue(link, body)
                null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: IllegalArgumentException) { "Couldn't share an entry. Check its dates or shorten a very long note, then choose Retry." }
            dao.putSent(PeriodPartnerSentRecord(link.linkId, key, link.localConsentRevision, content, error))
        }
        previous.values.filter { it.contentJson != null && it.recordKey !in current }.forEach {
            link = link.copy(nextDataRevision = next(link.nextDataRevision))
            queue(link, PeriodPartnerBody.Delete(link.localConsentRevision, link.nextDataRevision, it.recordKey))
            dao.putSent(it.copy(contentJson = null, error = null, consentRevision = link.localConsentRevision))
        }
        if (link != initial) dao.putLink(link)
    }

    /** Adapter callbacks run inside the network's stable-state gate; never nest it. */
    suspend fun dueFor(peerId: String): List<NearbyTransfer> {
        val local = profiles.ensureDeviceId()
        // Consent changes and their queued controls commit together. Select and
        // classify deliveries from one generation, or a new revocation could be
        // discarded against an older link snapshot without ever being sent.
        // The caller performs network I/O only after this transaction returns.
        return db.withTransaction {
            refreshTrust()
            val links = dao.links().associateBy { it.linkId }
            val deliveries = dao.outbox()
            val controlsByLink = deliveries.mapNotNull { item ->
                runCatching { PeriodPartnerTransfer.decode(item.payloadJson).body }.getOrNull()?.let { body ->
                    if (body is PeriodPartnerBody.Consent || body == PeriodPartnerBody.Accept) Triple(item.linkId, body, item.status) else null
                }
            }.groupBy { it.first }
            buildList {
                for (item in deliveries.filter { it.recipientDeviceId == peerId && it.status == PeriodPartnerDelivery.PENDING }) {
                    val link = links[item.linkId] ?: continue
                    if (item.senderDeviceId != local) { blockForeignDelivery(item.transferId); continue }
                    if (!isTrusted(link)) { markFailed(item.transferId, true); continue }
                    val transfer = try { PeriodPartnerTransfer.decode(item.payloadJson) }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { markFailed(item.transferId); continue }
                    val controls = controlsByLink[link.linkId].orEmpty()
                    val acceptancePending = controls.any { (_, body, status) -> body == PeriodPartnerBody.Accept && status != PeriodPartnerDelivery.DELIVERED }
                    val consentDelivered = controls.any { (_, body, status) -> body is PeriodPartnerBody.Consent && body.revision == link.localConsentRevision && body.enabled && status == PeriodPartnerDelivery.DELIVERED }
                    if (transfer.body is PeriodPartnerBody.Consent && acceptancePending) continue
                    if ((transfer.body is PeriodPartnerBody.Upsert || transfer.body is PeriodPartnerBody.Delete) && (acceptancePending || !consentDelivered)) continue
                    val eligible = when (val body = transfer.body) {
                        is PeriodPartnerBody.Upsert -> link.status == PeriodPartnerLink.ACCEPTED && link.localSharing && body.consentRevision == link.localConsentRevision
                        is PeriodPartnerBody.Delete -> link.status == PeriodPartnerLink.ACCEPTED && link.localSharing && body.consentRevision == link.localConsentRevision
                        PeriodPartnerBody.Invite -> link.status == PeriodPartnerLink.OUTGOING
                        PeriodPartnerBody.Accept -> link.status == PeriodPartnerLink.ACCEPTED
                        is PeriodPartnerBody.Consent -> link.status == PeriodPartnerLink.ACCEPTED && body.revision == link.localConsentRevision && body.enabled == link.localSharing
                        PeriodPartnerBody.Decline -> link.status == PeriodPartnerLink.DECLINED
                        PeriodPartnerBody.Unlink -> link.status == PeriodPartnerLink.ENDED
                    }
                    if (!eligible) { markDelivered(item.transferId); continue }
                    add(NearbyTransfer(item.transferId, item.senderDeviceId, peerId, item.payloadJson, transfer.digest()))
                }
            }
        }
    }

    suspend fun receive(sender: NearbyProfile, transferId: String, payload: String): NearbyReceiveResult {
        sender.validate()
        val transfer = PeriodPartnerTransfer.decode(payload)
        require(transfer.transferId == transferId && transfer.senderDeviceId == sender.deviceId && transfer.recipientDeviceId == profiles.ensureDeviceId())
        val digest = transfer.digest()
        val person = people.savedPerson(sender.deviceId)
        if (person?.publicKey != sender.publicKey) return NearbyReceiveResult(transferId, digest, false)
        var message: String? = null
        val applied = db.withTransaction {
            val existing = dao.link(transfer.linkId)
            if (existing != null) {
                if (existing.peerDeviceId != sender.deviceId || existing.peerPublicKey != sender.publicKey || existing.localDeviceId != transfer.recipientDeviceId) return@withTransaction false
            }
            dao.receipt(transferId)?.let {
                require(it.digest == digest && it.linkId == transfer.linkId) { "Conflicting Period delivery." }
                return@withTransaction true
            }
            if (existing != null && !existing.isActive) {
                // A stale control/data message cannot revive an ended generation.
                dao.putReceipt(PeriodPartnerReceipt(transferId, transfer.linkId, digest))
                return@withTransaction true
            }
            val accepted = applyMessage(sender, transfer, existing)
            if (accepted) {
                dao.putReceipt(PeriodPartnerReceipt(transferId, transfer.linkId, digest))
                message = when (transfer.body) {
                    PeriodPartnerBody.Accept -> if (existing?.status == PeriodPartnerLink.OUTGOING) "Your Period partner invitation was accepted." else null
                    PeriodPartnerBody.Decline -> if (existing?.status == PeriodPartnerLink.OUTGOING) "Your Period partner invitation was declined." else null
                    PeriodPartnerBody.Unlink -> if (existing?.isActive == true) "Period partner connection ended." else null
                    else -> null
                }
            }
            accepted
        }
        if (applied) scheduler.requestBackup()
        return NearbyReceiveResult(transferId, digest, applied, message)
    }

    private suspend fun applyMessage(sender: NearbyProfile, transfer: PeriodPartnerTransfer, link: PeriodPartnerLink?): Boolean {
        when (val body = transfer.body) {
            PeriodPartnerBody.Invite -> {
                if (link != null) return link.status == PeriodPartnerLink.INCOMING && link.peerStreamId == transfer.senderStreamId
                val occupied = dao.links().any { it.isActive }
                val incoming = PeriodPartnerLink(
                    linkId = transfer.linkId, localDeviceId = transfer.recipientDeviceId,
                    peerDeviceId = sender.deviceId, peerName = sender.name, peerPublicKey = sender.publicKey,
                    localStreamId = uuid(), peerStreamId = transfer.senderStreamId,
                    status = if (occupied) PeriodPartnerLink.DECLINED else PeriodPartnerLink.INCOMING,
                )
                dao.putLink(incoming)
                if (occupied) queue(incoming, PeriodPartnerBody.Decline)
            }
            PeriodPartnerBody.Accept -> {
                if (link == null || link.status !in listOf(PeriodPartnerLink.OUTGOING, PeriodPartnerLink.ACCEPTED)) return false
                if (link.peerStreamId != null && link.peerStreamId != transfer.senderStreamId) return false
                // The authenticated acceptance confirms delivery even if the invite receipt was lost.
                val invitation = dao.firstDelivery(link.linkId)
                if (invitation != null && invitation.isInvitation() && invitation.status != PeriodPartnerDelivery.DELIVERED) {
                    dao.putDelivery(invitation.copy(status = PeriodPartnerDelivery.DELIVERED, error = null))
                }
                dao.putLink(link.copy(status = PeriodPartnerLink.ACCEPTED, peerStreamId = transfer.senderStreamId))
            }
            PeriodPartnerBody.Decline -> {
                if (link == null || link.status != PeriodPartnerLink.OUTGOING) return false
                dao.putLink(link.copy(status = PeriodPartnerLink.DECLINED))
                dao.clearPending(link.linkId)
            }
            PeriodPartnerBody.Unlink -> {
                if (link == null) {
                    dao.putLink(PeriodPartnerLink(transfer.linkId, transfer.recipientDeviceId, sender.deviceId, sender.name, sender.publicKey, uuid(), transfer.senderStreamId, PeriodPartnerLink.ENDED))
                } else {
                    if (link.peerStreamId != null && link.peerStreamId != transfer.senderStreamId) return false
                    dao.putLink(link.copy(status = PeriodPartnerLink.ENDED, localSharing = false, remoteSharing = false))
                    dao.clearRecords(link.linkId)
                    dao.clearSent(link.linkId)
                    dao.clearPending(link.linkId)
                }
            }
            is PeriodPartnerBody.Consent -> {
                if (!canReceive(link, transfer)) return false
                val current = checkNotNull(link)
                if (isInviter(current.linkId)) return true
                if (body.revision < current.remoteConsentRevision) return true
                if (body.revision == current.remoteConsentRevision) return body.enabled == current.remoteSharing
                dao.putLink(current.copy(remoteConsentRevision = body.revision, remoteSharing = body.enabled))
                // Each enabled generation starts a full current-history snapshot.
                // This also handles off/on while the off message was still offline:
                // records deleted during the pause cannot linger on the receiver.
                dao.clearRecords(current.linkId)
            }
            is PeriodPartnerBody.Upsert -> {
                if (!canReceive(link, transfer)) return false
                val current = checkNotNull(link)
                if (isInviter(current.linkId)) return true
                if (!current.remoteSharing || body.consentRevision != current.remoteConsentRevision) return true
                putReceived(current.linkId, body.record.key, body.revision, periodPartnerJson.encodeToString(PeriodSharedRecord.serializer(), body.record))
            }
            is PeriodPartnerBody.Delete -> {
                if (!canReceive(link, transfer)) return false
                val current = checkNotNull(link)
                if (isInviter(current.linkId)) return true
                if (!current.remoteSharing || body.consentRevision != current.remoteConsentRevision) return true
                putReceived(current.linkId, body.recordKey, body.revision, null)
            }
        }
        return true
    }

    private fun canReceive(link: PeriodPartnerLink?, transfer: PeriodPartnerTransfer): Boolean =
        link?.status == PeriodPartnerLink.ACCEPTED && link.peerStreamId == transfer.senderStreamId

    private suspend fun putReceived(linkId: String, key: String, revision: Long, content: String?) {
        val prior = dao.record(linkId, key)
        if (prior != null && prior.revision > revision) return
        if (prior != null && prior.revision == revision) {
            require(prior.contentJson == content) { "Conflicting Period record revision." }
            return
        }
        dao.putRecord(PeriodPartnerRecord(linkId, key, revision, content))
    }

    private suspend fun queue(link: PeriodPartnerLink, body: PeriodPartnerBody): String {
        val transfer = PeriodPartnerTransfer(
            transferId = uuid(), linkId = link.linkId, senderDeviceId = link.localDeviceId,
            recipientDeviceId = link.peerDeviceId, senderStreamId = link.localStreamId, body = body,
        )
        val payload = transfer.encode()
        dao.putDelivery(PeriodPartnerDelivery(transfer.transferId, link.linkId, link.localDeviceId, link.peerDeviceId, payload, next(dao.lastQueueOrder())))
        return transfer.transferId
    }

    private suspend fun isTrusted(link: PeriodPartnerLink): Boolean =
        link.localDeviceId == profiles.ensureDeviceId() && people.savedPerson(link.peerDeviceId)?.publicKey == link.peerPublicKey

    private suspend fun isInviter(linkId: String): Boolean = dao.firstDelivery(linkId).isInvitation()

    private suspend fun refreshTrust() {
        var changed = false
        db.withTransaction {
            changed = enforceSharingDirection()
            for (link in dao.links().filter { it.status in listOf(PeriodPartnerLink.OUTGOING, PeriodPartnerLink.INCOMING, PeriodPartnerLink.ACCEPTED) }) {
                val key = people.person(link.peerDeviceId)?.publicKey
                if (key != null && key != link.peerPublicKey) {
                    dao.putLink(link.copy(status = PeriodPartnerLink.NEEDS_RELINK))
                    changed = true
                }
            }
        }
        if (changed) scheduler.requestBackup()
    }

    /** Reconcile persisted accepted links and enforce one-way sharing. */
    private suspend fun enforceSharingDirection(): Boolean {
        val local = profiles.ensureDeviceId()
        var changed = false
        for (link in dao.links().filter { it.status == PeriodPartnerLink.ACCEPTED && it.localDeviceId == local }) {
            val invitation = dao.firstDelivery(link.linkId)
            if (invitation != null && invitation.isInvitation()) {
                if (invitation.status != PeriodPartnerDelivery.DELIVERED) {
                    dao.putDelivery(invitation.copy(status = PeriodPartnerDelivery.DELIVERED, error = null))
                    changed = true
                }
                if (link.remoteSharing) {
                    dao.clearRecords(link.linkId)
                    dao.putLink(link.copy(remoteSharing = false))
                    changed = true
                }
            } else if (link.localSharing) {
                val stopped = link.copy(localSharing = false, localConsentRevision = next(link.localConsentRevision))
                clearPendingHealth(link.linkId)
                dao.clearSent(link.linkId)
                dao.putLink(stopped)
                queue(stopped, PeriodPartnerBody.Consent(stopped.localConsentRevision, false))
                changed = true
            }
        }
        return changed
    }

    suspend fun markDelivered(id: String) {
        dao.delivery(id)?.let { dao.putDelivery(it.copy(status = PeriodPartnerDelivery.DELIVERED, error = null)) }
        scheduler.requestBackup()
    }

    suspend fun markFailed(id: String, waitingForApproval: Boolean = false) {
        val error = if (waitingForApproval) APPROVAL_REQUIRED else "Couldn't sync with your partner. Choose Retry when you're nearby."
        if (dao.failUndelivered(id, error) > 0) scheduler.requestBackup()
    }

    suspend fun blockForeignDelivery(id: String) {
        dao.delivery(id)?.let { dao.putDelivery(it.copy(status = PeriodPartnerDelivery.FAILED, error = "This restored connection needs a new invitation.")) }
        scheduler.requestBackup()
    }

    /** Discovery already verified fresh mutual People approval. Resume only approval waits. */
    suspend fun peerApproved(peerId: String) {
        val changed = db.withTransaction {
            var changed = false
            for (item in dao.outbox().filter { it.recipientDeviceId == peerId && it.status == PeriodPartnerDelivery.FAILED && it.error == APPROVAL_REQUIRED }) {
                val link = dao.link(item.linkId) ?: continue
                if (isTrusted(link) && link.status !in listOf(PeriodPartnerLink.NEEDS_RELINK, PeriodPartnerLink.DISCONNECTED)) {
                    dao.putDelivery(item.copy(status = PeriodPartnerDelivery.PENDING, error = null))
                    changed = true
                }
            }
            changed
        }
        if (changed) scheduler.requestBackup()
    }

    suspend fun retryFailed() {
        // The common network owns the stability gate for this adapter callback.
        refreshTrust()
        val local = profiles.ensureDeviceId()
        db.withTransaction {
            for (item in dao.outbox().filter { it.status == PeriodPartnerDelivery.FAILED && it.senderDeviceId == local }) {
                val link = dao.link(item.linkId) ?: continue
                if (isTrusted(link) && link.status !in listOf(PeriodPartnerLink.NEEDS_RELINK, PeriodPartnerLink.DISCONNECTED)) {
                    dao.putDelivery(item.copy(status = PeriodPartnerDelivery.PENDING, error = null))
                }
            }
            dao.clearFailedSent()
            dao.links().filter { it.status == PeriodPartnerLink.ACCEPTED && it.localSharing && isTrusted(it) }.forEach { publishOwnRecords(it) }
        }
        scheduler.requestBackup()
    }

    suspend fun backup(): PeriodPartnerBackup = db.withTransaction {
        PeriodPartnerBackup(dao.links(), dao.records(), dao.sent(), dao.outbox(), dao.receipts(), profiles.installationId())
    }

    /** Runs within BackupEngine's exclusive gate, including rollback. */
    suspend fun restore(archive: PeriodPartnerBackup, rollback: Boolean = false) {
        validateArchive(archive)
        val local = profiles.ensureDeviceId()
        db.withTransaction {
            if (rollback) {
                replaceSharing(archive)
                return@withTransaction
            }
            val current = backup()
            // Legacy backups used the original profile UUID for both roles.
            fun fromOtherPhone(link: PeriodPartnerLink) =
                (archive.installationId ?: link.localDeviceId) != current.installationId
            val currentLinks = current.links.associateBy { it.linkId }
            val archivedLinks = archive.links.associateBy { it.linkId }
            val reaffirmConsent = mutableSetOf<String>()
            val mergedLinks = (archive.links + current.links).associateBy { it.linkId }.values.map { link ->
                val archived = archivedLinks[link.linkId]
                val prior = currentLinks[link.linkId]
                if (archived != null && prior != null) {
                    require(archived.localDeviceId == prior.localDeviceId && archived.peerDeviceId == prior.peerDeviceId &&
                        archived.peerPublicKey == prior.peerPublicKey && archived.localStreamId == prior.localStreamId &&
                        (archived.peerStreamId == null || prior.peerStreamId == null || archived.peerStreamId == prior.peerStreamId)) { "Conflicting partner connection in backup." }
                }
                // Own consent keeps the current choice. Peer consent is independently
                // monotonic: a newer archived opt-out must remove an older live copy.
                val remote = if (archived != null && archived.remoteConsentRevision > link.remoteConsentRevision) archived else link
                val reconciled = link.copy(remoteConsentRevision = remote.remoteConsentRevision,
                    remoteSharing = remote.remoteSharing && link.status !in listOf(PeriodPartnerLink.ENDED, PeriodPartnerLink.DECLINED))
                val dataRevision = maxOf(link.nextDataRevision, archived?.nextDataRevision ?: 0)
                if (link.localDeviceId != local || (prior == null && fromOtherPhone(link))) reconciled.copy(status = if (link.isActive) PeriodPartnerLink.DISCONNECTED else link.status, localSharing = false, nextDataRevision = dataRevision)
                else if (prior != null && archived != null && archived.localConsentRevision > prior.localConsentRevision && link.status == PeriodPartnerLink.ACCEPTED) {
                    // Preserve the current choice, but advance beyond every restored
                    // sender revision so an archived enabled choice cannot win remotely.
                    reaffirmConsent.add(link.linkId)
                    reconciled.copy(localConsentRevision = next(archived.localConsentRevision), nextDataRevision = dataRevision)
                } else reconciled.copy(nextDataRevision = dataRevision)
            }
            check(mergedLinks.count { it.isActive } <= 1) { "Backup contains conflicting partner connections." }
            val byId = mergedLinks.associateBy { it.linkId }
            val mergedRecords = (archive.records + current.records).groupBy { it.linkId to it.recordKey }.values.mapNotNull { versions ->
                val link = byId[versions.first().linkId] ?: return@mapNotNull null
                if (link.status in listOf(PeriodPartnerLink.ENDED, PeriodPartnerLink.DECLINED)) return@mapNotNull null
                if (!link.remoteSharing && link.remoteConsentRevision > 0) return@mapNotNull null
                val prior = currentLinks[link.linkId]
                val archived = archivedLinks[link.linkId]
                if (prior != null && archived != null && prior.remoteConsentRevision != archived.remoteConsentRevision) {
                    val generationRecords = if (prior.remoteConsentRevision > archived.remoteConsentRevision) current.records else archive.records
                    return@mapNotNull generationRecords.firstOrNull { it.linkId == link.linkId && it.recordKey == versions.first().recordKey }
                }
                versions.maxBy { it.revision }
            }
            val localTransfers = current.outbox.mapTo(mutableSetOf()) { it.transferId }
            val mergedOutbox = (archive.outbox + current.outbox).associateBy { it.transferId }.values.mapNotNull { item ->
                val link = byId[item.linkId] ?: return@mapNotNull null
                val body = PeriodPartnerTransfer.decode(item.payloadJson).body
                if (link.status in listOf(PeriodPartnerLink.ENDED, PeriodPartnerLink.DECLINED) && body != PeriodPartnerBody.Unlink && body != PeriodPartnerBody.Decline) return@mapNotNull null
                if (item.senderDeviceId != local || (fromOtherPhone(link) && item.transferId !in localTransfers)) {
                    item.copy(status = PeriodPartnerDelivery.FAILED, error = "This restored connection needs a new invitation.")
                } else item
            }
            dao.clearLinks()
            dao.clearAllRecords()
            dao.clearAllSent()
            dao.clearOutbox()
            dao.clearReceipts()
            mergedLinks.forEach { dao.putLink(it) }
            mergedRecords.forEach { dao.putRecord(it) }
            (archive.sent + current.sent).associateBy { it.linkId to it.recordKey }.values.filter { byId[it.linkId]?.status == PeriodPartnerLink.ACCEPTED }.forEach { dao.putSent(it) }
            mergedOutbox.forEach { dao.putDelivery(it) }
            (archive.receipts + current.receipts).associateBy { it.transferId }.values.forEach { dao.putReceipt(it) }
            reaffirmConsent.forEach { id ->
                val link = byId.getValue(id)
                val queued = queue(link, PeriodPartnerBody.Consent(link.localConsentRevision, link.localSharing))
                if (current.outbox.any { it.linkId == id && it.status == PeriodPartnerDelivery.FAILED } || current.sent.any { it.linkId == id && it.error != null }) {
                    dao.delivery(queued)?.let { dao.putDelivery(it.copy(status = PeriodPartnerDelivery.FAILED, error = "Couldn't sync with your partner. Choose Retry when you're nearby.")) }
                }
            }
            enforceSharingDirection()
            // Final restored own records are diffed only after all Period rows exist;
            // transport stays gated until the whole import commits or rolls back.
            dao.links().filter { it.status == PeriodPartnerLink.ACCEPTED && it.localSharing }.forEach { publishOwnRecords(it) }
        }
        scheduler.requestBackup()
    }

    private suspend fun replaceSharing(archive: PeriodPartnerBackup) {
        dao.clearLinks()
        dao.clearAllRecords()
        dao.clearAllSent()
        dao.clearOutbox()
        dao.clearReceipts()
        archive.links.forEach { dao.putLink(it) }
        archive.records.forEach { dao.putRecord(it) }
        archive.sent.forEach { dao.putSent(it) }
        archive.outbox.forEach { dao.putDelivery(it) }
        archive.receipts.forEach { dao.putReceipt(it) }
    }

    private fun validateArchive(archive: PeriodPartnerBackup) {
        require(archive.links.map { it.linkId }.distinct().size == archive.links.size)
        require(archive.links.count { it.isActive } <= 1)
        require(archive.records.map { it.linkId to it.recordKey }.distinct().size == archive.records.size)
        require(archive.sent.map { it.linkId to it.recordKey }.distinct().size == archive.sent.size)
        require(archive.outbox.map { it.transferId }.distinct().size == archive.outbox.size)
        require(archive.receipts.map { it.transferId }.distinct().size == archive.receipts.size)
        archive.links.forEach {
            listOf(it.linkId, it.localDeviceId, it.peerDeviceId, it.localStreamId).forEach { id -> require(UUID.fromString(id).toString() == id) }
            it.peerStreamId?.let { id -> require(UUID.fromString(id).toString() == id) }
            require(it.status in PeriodPartnerLink.statuses && it.localDeviceId != it.peerDeviceId)
            require(it.localConsentRevision >= 0 && it.remoteConsentRevision >= 0 && it.nextDataRevision >= 0)
            require(!it.localSharing || it.localConsentRevision > 0)
            require(!it.remoteSharing || it.remoteConsentRevision > 0)
            NearbyProfile(it.peerDeviceId, it.peerName, publicKey = it.peerPublicKey).validate()
        }
        val links = archive.links.associateBy { it.linkId }
        archive.records.forEach {
            require(it.linkId in links && it.revision > 0)
            requirePeriodRecordKey(it.recordKey)
            it.contentJson?.let { json ->
                val record = periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), json)
                record.validate()
                require(record.key == it.recordKey)
            }
        }
        archive.sent.forEach {
            require(it.linkId in links && it.consentRevision > 0 && it.consentRevision <= links.getValue(it.linkId).localConsentRevision)
            requirePeriodRecordKey(it.recordKey)
        }
        archive.outbox.forEach {
            val transfer = PeriodPartnerTransfer.decode(it.payloadJson)
            require(it.linkId in links && transfer.linkId == it.linkId && transfer.transferId == it.transferId && transfer.senderDeviceId == it.senderDeviceId && transfer.recipientDeviceId == it.recipientDeviceId)
            val link = links.getValue(it.linkId)
            require(transfer.senderDeviceId == link.localDeviceId && transfer.recipientDeviceId == link.peerDeviceId && transfer.senderStreamId == link.localStreamId)
            when (val body = transfer.body) {
                is PeriodPartnerBody.Consent -> require(body.revision <= link.localConsentRevision)
                is PeriodPartnerBody.Upsert -> require(body.consentRevision <= link.localConsentRevision && body.revision <= link.nextDataRevision)
                is PeriodPartnerBody.Delete -> require(body.consentRevision <= link.localConsentRevision && body.revision <= link.nextDataRevision)
                else -> Unit
            }
            require(it.status in listOf(PeriodPartnerDelivery.PENDING, PeriodPartnerDelivery.FAILED, PeriodPartnerDelivery.DELIVERED) && it.queueOrder > 0)
        }
        archive.receipts.forEach {
            require(it.linkId in links && Regex("[0-9a-f]{64}").matches(it.digest))
            require(UUID.fromString(it.transferId).toString() == it.transferId)
        }
    }

    companion object {
        // Keep the existing persisted value so old approval waits resume without an archive migration.
        const val APPROVAL_REQUIRED = "Approve this connection in People and Sharing, then choose Retry. A changed device needs a new invitation."
    }

    internal fun closeForTest() = scope.cancel()
    private fun uuid(): String = UUID.randomUUID().toString()
    private fun next(value: Long): Long { check(value < Long.MAX_VALUE); return value + 1 }
}

/** The initial outgoing Invite is retained after delivery and in compatible backups. */
internal fun List<PeriodPartnerDelivery>.wasInvitedByThisDevice(linkId: String): Boolean =
    filter { it.linkId == linkId }.minByOrNull { it.queueOrder }.isInvitation()

private fun PeriodPartnerDelivery?.isInvitation(): Boolean =
    this != null && runCatching { PeriodPartnerTransfer.decode(payloadJson).body == PeriodPartnerBody.Invite }.getOrDefault(false)

internal fun List<PeriodPartnerDelivery>.pendingOnThisDevice(deviceId: String, links: List<PeriodPartnerLink>): List<PeriodPartnerDelivery> {
    val eligible = links.filter { it.localDeviceId == deviceId &&
        it.status !in setOf(PeriodPartnerLink.DISCONNECTED, PeriodPartnerLink.NEEDS_RELINK) }.map { it.linkId }.toSet()
    return filter { it.senderDeviceId == deviceId && it.linkId in eligible && it.status != PeriodPartnerDelivery.DELIVERED }
}
