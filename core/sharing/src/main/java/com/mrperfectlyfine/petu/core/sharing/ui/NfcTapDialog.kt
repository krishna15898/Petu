package com.mrperfectlyfine.petu.core.sharing.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyNfcTap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun NfcTapDialog(tap: NearbyNfcTap, onClose: () -> Unit) {
    val activity = LocalActivity.current
    val adapter = remember(activity) { activity?.let(NfcAdapter::getDefaultAdapter) }
    val canReceive = activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION) == true
    val scope = rememberCoroutineScope()
    var attempt by remember(adapter, canReceive) {
        mutableStateOf(if (adapter?.isEnabled == true && canReceive) TapAttempt(TapMode.RECEIVE) else null)
    }
    var enabled by remember { mutableStateOf(adapter?.isEnabled == true) }
    var status by remember { mutableStateOf<String?>(null) }

    LifecycleResumeEffect(Unit) {
        enabled = adapter?.isEnabled == true
        onPauseOrDispose { attempt = null }
    }

    DisposableEffect(activity, adapter) {
        if (activity == null || adapter == null) return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) {
                    enabled = adapter.isEnabled
                    if (!enabled) {
                        attempt = null
                        status = null
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            activity, receiver, IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        enabled = adapter.isEnabled
        onDispose { activity.unregisterReceiver(receiver) }
    }

    val currentAttempt = attempt
    if (currentAttempt != null && activity != null && adapter != null) {
        LifecycleResumeEffect(currentAttempt) {
            val sending = currentAttempt.mode == TapMode.SEND
            val job = scope.launch {
                var updates = 0
                var peer: String? = null
                try {
                    status = if (sending) "Ready to send. Ask the other person to open Share by NFC."
                        else "Ready to receive."
                    if (sending) {
                        val result = tap.send(activity, adapter) { status = "Connected. Keep the backs together." }
                        status = when {
                            result == null -> "The tap timed out. Choose Send by tap to try again."
                            !result.ready -> "Save each other under Online nearby, then tap again to send."
                            result.delivered == 0 -> "No updates confirmed. Check pending shares in Spends or Period."
                            result.delivered == 1 -> "1 update sent."
                            else -> "${result.delivered} updates sent."
                        }
                    } else {
                        tap.receive(activity, adapter) { name, count ->
                            peer = name
                            updates = count
                            status = "Connected to $name. Keep the backs together."
                        }
                        status = when {
                            updates == 1 -> "1 update received."
                            updates > 1 -> "$updates updates received."
                            peer != null -> "Found $peer. Save them under Online nearby if you haven't already."
                            else -> "No Petu contact completed. Make sure both phones are ready, then try again."
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (blocked: BackupStateException) {
                    status = blocked.message
                } catch (_: Exception) {
                    status = "Couldn't share over NFC. Keep both phones unlocked and together, and check pending shares in the app."
                } finally {
                    if (attempt === currentAttempt) attempt = null
                }
            }
            onPauseOrDispose { job.cancel() }
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Share by NFC") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Open this screen on both unlocked phones. On one phone, choose Send by tap, then hold the backs together.")
                if (status != null) Text(checkNotNull(status))
                when {
                    adapter == null -> Text("This phone doesn't support NFC.")
                    !enabled -> PetuOutlinedPillButton(
                        text = "Open NFC settings",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val opened = runCatching { activity?.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }.isSuccess
                            if (!opened) status = "Turn NFC on in your phone's Settings."
                        },
                    )
                    attempt?.mode != TapMode.SEND -> {
                        PetuOutlinedPillButton(
                            "Send by tap",
                            onClick = { status = null; attempt = TapAttempt(TapMode.SEND) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!canReceive) {
                            Text("This phone can send by tap. Receiving requires Android host card emulation.")
                        } else if (attempt == null) {
                            PetuOutlinedPillButton(
                                "Receive by tap",
                                onClick = { status = null; attempt = TapAttempt(TapMode.RECEIVE) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            PetuActionButton(onClick = onClose) { Text(if (attempt == null) "Close" else "Cancel") }
        },
    )
}

private enum class TapMode { SEND, RECEIVE }

private class TapAttempt(val mode: TapMode)
