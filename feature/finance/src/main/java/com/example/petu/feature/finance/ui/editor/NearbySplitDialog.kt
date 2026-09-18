package com.example.petu.feature.finance.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.petu.feature.finance.domain.split.NearbyPeer
import com.example.petu.feature.finance.domain.split.PeerSplitShare
import com.example.petu.feature.finance.domain.split.equalSplitPercentages

private const val SELF_ID = "__self__"

@Composable
fun NearbySplitDialog(
    peers: List<NearbyPeer>,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (selfPercent: Int, peerShares: List<PeerSplitShare>) -> Unit,
) {
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var percentages by remember { mutableStateOf(mapOf(SELF_ID to "100")) }

    fun resetEqual(selected: Set<String>) {
        val orderedIds = selected.sorted()
        val values = equalSplitPercentages(orderedIds.size + 1)
        percentages = buildMap {
            put(SELF_ID, values.first().toString())
            orderedIds.forEachIndexed { index, id -> put(id, values[index + 1].toString()) }
        }
    }

    DisposableEffect(Unit) {
        onStartDiscovery()
        onDispose { onStopDiscovery() }
    }

    LaunchedEffect(peers.map { it.id }) {
        val available = peers.map { it.id }.toSet()
        val retained = selectedIds.intersect(available)
        if (retained != selectedIds) {
            selectedIds = retained
            resetEqual(retained)
        }
    }

    val selectedPeers = peers.filter { it.id in selectedIds }.sortedBy { it.name.lowercase() }
    val selfPercent = percentages[SELF_ID]?.toIntOrNull() ?: 0
    val peerPercents = selectedPeers.map { percentages[it.id]?.toIntOrNull() ?: 0 }
    val totalPercent = selfPercent + peerPercents.sum()
    val valid = selectedPeers.isNotEmpty() &&
        selfPercent > 0 &&
        peerPercents.all { it > 0 } &&
        totalPercent == 100

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split expense nearby") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Both people need Petu open on the same Wi-Fi. Select nearby devices; " +
                        "shares start equal and can be changed before sending.",
                    style = MaterialTheme.typography.bodyMedium,
                )

                ShareRow(
                    name = "You",
                    checked = true,
                    enabled = false,
                    percent = percentages[SELF_ID].orEmpty(),
                    onPercentChanged = { value ->
                        percentages = percentages + (SELF_ID to value.filter(Char::isDigit).take(3))
                    },
                    onCheckedChange = {},
                )

                if (peers.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.width(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Looking for nearby Petu users…")
                    }
                } else {
                    peers.sortedBy { it.name.lowercase() }.forEach { peer ->
                        val selected = peer.id in selectedIds
                        ShareRow(
                            name = peer.name,
                            checked = selected,
                            enabled = true,
                            percent = percentages[peer.id].orEmpty(),
                            onPercentChanged = { value ->
                                percentages = percentages + (peer.id to value.filter(Char::isDigit).take(3))
                            },
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + peer.id else selectedIds - peer.id
                                resetEqual(selectedIds)
                            },
                        )
                    }
                }

                if (selectedIds.isNotEmpty()) {
                    Text(
                        text = "Total: $totalPercent%",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (totalPercent == 100) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onConfirm(
                        selfPercent,
                        selectedPeers.mapIndexed { index, peer ->
                            PeerSplitShare(peer = peer, percent = peerPercents[index])
                        },
                    )
                },
            ) {
                Text("Split")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ShareRow(
    name: String,
    checked: Boolean,
    enabled: Boolean,
    percent: String,
    onPercentChanged: (String) -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (checked) {
            OutlinedTextField(
                value = percent,
                onValueChange = onPercentChanged,
                suffix = { Text("%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.widthIn(min = 88.dp, max = 104.dp),
            )
        }
    }
}
