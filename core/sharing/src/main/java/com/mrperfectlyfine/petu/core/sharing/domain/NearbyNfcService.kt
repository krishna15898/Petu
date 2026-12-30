package com.mrperfectlyfine.petu.core.sharing.domain

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.sharing.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Main-thread only. Armed by the foreground Receive screen for a single contact. */
@Singleton
internal class NearbyNfcReceiver @Inject constructor() {
    var waiting: Contact? = null
        private set

    fun arm(contact: Contact) {
        check(waiting == null)
        waiting = contact
    }

    fun disarm(contact: Contact) {
        if (waiting === contact) {
            waiting = null
            contact.processing?.cancel()
        }
    }

    class Contact(
        val exchange: suspend (NearbyRequest) -> NearbyReply,
        val finished: () -> Unit,
    ) {
        var selected = false
        var processing: Job? = null
    }
}

@AndroidEntryPoint
class NearbyNfcService : HostApduService() {
    @Inject internal lateinit var receiver: NearbyNfcReceiver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var contact: NearbyNfcReceiver.Contact? = null
    private var mailbox: NearbyNfcMailbox? = null

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray? {
        val armed = receiver.waiting ?: return NearbyNfcApdu.ERROR
        if (contact == null) {
            val select = NearbyNfcApdu.select(getString(R.string.petu_nfc_aid))
            if (armed.selected || !commandApdu.contentEquals(select)) return NearbyNfcApdu.ERROR
            armed.selected = true
            contact = armed
            mailbox = NearbyNfcMailbox(select)
        }
        if (contact !== armed) return NearbyNfcApdu.ERROR
        val current = checkNotNull(mailbox)
        return when (val command = current.accept(commandApdu)) {
            is NearbyNfcMailbox.Result.Response -> command.bytes
            is NearbyNfcMailbox.Result.Request -> {
                armed.processing = scope.launch {
                    val response = try {
                        val encoded = withContext(Dispatchers.IO) {
                            val request = nearbyJson.decodeFromString<NearbyRequest>(command.bytes.decodeToString())
                            val reply = armed.exchange(request)
                            nearbyJson.encodeToString(NearbyReply.serializer(), reply).encodeToByteArray()
                        }
                        current.complete(encoded)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        PetuDiagnostics.failure("nearby", "nfc_receive", error)
                        NearbyNfcApdu.ERROR
                    }
                    if (mailbox === current && receiver.waiting === armed) sendResponseApdu(response)
                }
                null
            }
        }
    }

    override fun onDeactivated(reason: Int) {
        mailbox = null
        contact?.let {
            val wasArmed = receiver.waiting === it
            receiver.disarm(it)
            if (wasArmed) it.finished()
        }
        contact = null
    }

    override fun onDestroy() {
        onDeactivated(DEACTIVATION_LINK_LOSS)
        scope.cancel()
        super.onDestroy()
    }
}
