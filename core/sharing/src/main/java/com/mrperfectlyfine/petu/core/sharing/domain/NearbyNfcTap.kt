package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Activity
import android.content.ComponentName
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import android.nfc.tech.IsoDep
import android.os.Build
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.sharing.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject

class NearbyNfcTap @Inject internal constructor(
    private val network: NearbySharingNetwork,
    private val receiver: NearbyNfcReceiver,
) {
    internal suspend fun send(activity: Activity, adapter: NfcAdapter, onContact: () -> Unit): NfcSendResult? {
        val generation = network.captureNfcGeneration()
        val targets = Channel<IsoDep>(Channel.CONFLATED)
        val aid = activity.getString(R.string.petu_nfc_aid)
        var stage = "reader_start"
        try {
            adapter.enableReaderMode(
                activity, { tag -> IsoDep.get(tag)?.let { targets.trySend(it) } },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null,
            )
            stage = "discover"
            return withTimeoutOrNull(TAP_WINDOW_MS) {
                withContext(Dispatchers.IO) {
                    var sent: NfcSendResult? = null
                    while (sent == null) {
                        stage = "discover"
                        val iso = targets.receive()
                        try {
                            sent = closeOnCancellation(iso) {
                                stage = "connect"
                                if (!selectPeer(iso, aid)) return@closeOnCancellation null
                                stage = "exchange"
                                withContext(Dispatchers.Main.immediate) { onContact() }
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
                        } finally {
                            // Closing a stale Android tag can throw the same error as connecting to it.
                            runCatching { iso.close() }
                        }
                    }
                    sent
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            PetuDiagnostics.failure("nearby", "nfc_send_$stage", error)
            throw error
        } finally {
            targets.cancel()
            adapter.disableReaderMode(activity)
        }
    }

    private fun selectPeer(iso: IsoDep, aid: String): Boolean = try {
        iso.connect()
        iso.timeout = 8_000
        iso.transceive(NearbyNfcApdu.select(aid)).contentEquals(NearbyNfcApdu.OK)
    } catch (error: IOException) {
        PetuDiagnostics.failure("nearby", "nfc_select_lost_contact", error)
        false
    } catch (error: SecurityException) {
        // Android invalidates the tag object when the field drops between discovery and connect.
        PetuDiagnostics.failure("nearby", "nfc_select_invalid_tag", error)
        false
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
            if (Build.VERSION.SDK_INT >= 35) {
                // The receiver should listen for the sender's NFC-A field without polling for tags.
                adapter.setDiscoveryTechnology(
                    activity, NfcAdapter.FLAG_READER_DISABLE, NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_A,
                )
            }
            return withTimeoutOrNull(TAP_WINDOW_MS) { finished.await(); true } ?: false
        } finally {
            receiver.disarm(contact)
            try {
                if (Build.VERSION.SDK_INT >= 35) adapter.resetDiscoveryTechnology(activity)
            } finally {
                card.unsetPreferredService(activity)
            }
        }
    }

    private companion object {
        const val TAP_WINDOW_MS = 90_000L
    }
}
