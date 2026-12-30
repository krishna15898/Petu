package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Activity
import android.content.ComponentName
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import android.nfc.tech.IsoDep
import com.mrperfectlyfine.petu.core.sharing.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

class NearbyNfcTap @Inject internal constructor(
    private val network: NearbySharingNetwork,
    private val receiver: NearbyNfcReceiver,
) {
    internal suspend fun send(activity: Activity, adapter: NfcAdapter, onContact: () -> Unit): NfcSendResult? {
        val generation = network.captureNfcGeneration()
        val target = CompletableDeferred<IsoDep>()
        val aid = activity.getString(R.string.petu_nfc_aid)
        adapter.enableReaderMode(activity, { tag -> IsoDep.get(tag)?.let(target::complete) },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
        try {
            return withTimeoutOrNull(TAP_WINDOW_MS) {
                val iso = target.await()
                onContact()
                withContext(Dispatchers.IO) {
                    iso.use {
                        closeOnCancellation(iso) {
                            iso.connect()
                            iso.timeout = 8_000
                            check(iso.transceive(NearbyNfcApdu.select(aid)).contentEquals(NearbyNfcApdu.OK))
                            network.sendByNfc(generation) { request ->
                                val frame = nearbyJson.encodeToString(NearbyRequest.serializer(), request).encodeToByteArray()
                                val coroutine = currentCoroutineContext()
                                val reply = NearbyNfcApdu.exchange(frame) { command ->
                                    coroutine.ensureActive()
                                    iso.transceive(command)
                                }
                                nearbyJson.decodeFromString<NearbyReply>(reply.decodeToString())
                            }
                        }
                    }
                }
            }
        } finally {
            adapter.disableReaderMode(activity)
        }
    }

    internal suspend fun receive(
        activity: Activity,
        adapter: NfcAdapter,
        onReceived: suspend (String, Int) -> Unit,
    ): Boolean {
        val generation = network.captureNfcGeneration()
        var count = 0
        val finished = CompletableDeferred<Unit>()
        val handler = network.openNfcContact(generation) { name, delivered ->
            withContext(Dispatchers.Main.immediate) {
                if (delivered) count++
                onReceived(name, count)
            }
        }
        val card = CardEmulation.getInstance(adapter)
        val service = ComponentName(activity, NearbyNfcService::class.java)
        check(card.setPreferredService(activity, service))
        val contact = NearbyNfcReceiver.Contact(handler, { finished.complete(Unit) })
        try {
            receiver.arm(contact)
            return withTimeoutOrNull(TAP_WINDOW_MS) { finished.await(); true } ?: false
        } finally {
            receiver.disarm(contact)
            card.unsetPreferredService(activity)
        }
    }

    private companion object {
        const val TAP_WINDOW_MS = 90_000L
    }
}
