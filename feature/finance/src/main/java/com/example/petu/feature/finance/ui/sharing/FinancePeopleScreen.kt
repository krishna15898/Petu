package com.example.petu.feature.finance.ui.sharing

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.*
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.domain.split.SplitTransfer
import com.example.petu.feature.finance.domain.split.splitJson
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees

@Composable
fun FinancePeopleScreen(onNavigateBack: () -> Unit, viewModel: PeopleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var removingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSharingConsent by rememberSaveable { mutableStateOf(false) }
    if (showSharingConsent) AlertDialog(onDismissRequest = { showSharingConsent = false }, title = { Text("Enable nearby sharing?") }, text = {
        Text("Your profile name and photo become visible to nearby Petu devices. Only people you save may add shared expenses. " +
            "Petu keeps a Wi-Fi connection available while off-screen and shows an ongoing notification with a Pause action. " +
            "Use this on trusted Wi-Fi. You can turn it off at any time.")
    }, confirmButton = { TextButton(onClick = { showSharingConsent = false; viewModel.toggleNearby(true) }) { Text("Enable sharing") } },
        dismissButton = { TextButton(onClick = { showSharingConsent = false }) { Text("Not now") } })
    state.people.firstOrNull { it.deviceId == editingId }?.let { person ->
        var nickname by rememberSaveable(person.deviceId) { mutableStateOf(person.nickname) }
        AlertDialog(onDismissRequest = { editingId = null }, title = { Text(if (person.isSaved) "Edit saved person" else "Save person") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PetuAvatar(person.profileName, person.photoBase64)
                    Column {
                        Text(person.profileName, style = MaterialTheme.typography.titleMedium)
                        Text("${person.deviceId.take(8)}…${person.deviceId.takeLast(4)}", style = MaterialTheme.typography.labelSmall)
                        Text(
                            "Security code ${com.example.petu.core.security.DeviceIdentityCrypto.fingerprint(person.publicKey)}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "Security code ${com.example.petu.core.security.DeviceIdentityCrypto.fingerprint(person.publicKey)}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                OutlinedTextField(nickname, { nickname = it.filterNot(Char::isISOControl).take(40) }, label = { Text("Name on your device") },
                    placeholder = { Text("e.g. Rahul's phone") }, singleLine = true, supportingText = { Text("This nickname is private to you.") })
                Text(
                    "Saving this person pins this installation's security key and allows its shared expenses to appear in your ledger. Compare the security code on both phones first.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }, confirmButton = { TextButton(enabled = !state.busy, onClick = { viewModel.savePerson(person.deviceId, nickname); editingId = null }) { Text("Save person") } },
            dismissButton = { TextButton(onClick = { editingId = null }) { Text("Cancel") } })
    }
    state.people.firstOrNull { it.deviceId == removingId }?.let { person ->
        AlertDialog(onDismissRequest = { removingId = null }, title = { Text("Remove ${person.displayName}?") },
            text = { Text("History and already queued outgoing shares stay intact. New incoming shares will wait until you save this person again.") },
            confirmButton = { TextButton(onClick = { viewModel.forgetPerson(person.deviceId); removingId = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removingId = null }) { Text("Cancel") } })
    }
    LazyColumn(Modifier.fillMaxSize().imePadding().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PetuTopBar(title = "People & sharing", onNavigateBack = onNavigateBack) }
        item {
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PetuAvatar(state.profile.name, state.profile.photoBase64, size = 52.dp)
                    Column { Text(state.profile.name, style = MaterialTheme.typography.titleLarge)
                        Text("Your profile · edit it from Settings", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Nearby sharing", style = MaterialTheme.typography.titleMedium)
                        Text(state.status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(state.profile.nearbyEnabled, onCheckedChange = { enabled ->
                        if (enabled) showSharingConsent = true else viewModel.toggleNearby(false)
                    }, enabled = !state.busy)
                }
                Text("Enable sharing and save each other on both devices once. After that, choose saved people even while they're offline. " +
                    "Shares sync when the devices reconnect to the same Wi-Fi, including off-screen while the sharing notification is active.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                Text("Tap Pause in the notification or switch this off to stop. If Android force-stops or restricts Petu, reopen it to resume. " +
                    "Use trusted Wi-Fi: these local profiles are not verified accounts.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
        state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        item { SectionLabel("Saved people") }
        val saved = state.people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
        if (saved.isEmpty()) item { Text("No saved people yet. Keep Petu open on both devices to find each other.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(saved, key = { "saved:${it.deviceId}" }) { person ->
            PersonRow(person, person.deviceId in state.onlineIds, onClick = { editingId = person.deviceId }, onRemove = { removingId = person.deviceId })
        }
        val seen = state.people.filterNot { it.isSaved }
        if (seen.isNotEmpty()) {
            item { SectionLabel("Seen nearby") }
            items(seen, key = { "seen:${it.deviceId}" }) { person ->
                PersonRow(person, person.deviceId in state.onlineIds, onClick = { editingId = person.deviceId })
            }
        }
        if (state.outbox.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Sharing activity")
                    TextButton(onClick = viewModel::retry, enabled = !state.busy) { Text("Retry pending") }
                }
            }
            items(state.outbox.sortedBy { it.status == "DELIVERED" }, key = { "delivery:${it.transferId}" }) { item ->
                val person = state.people.firstOrNull { it.deviceId == item.recipientDeviceId }
                val transfer = remember(item.payloadJson) { runCatching { splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson) }.getOrNull() }
                PetuOutlineCard(Modifier.fillMaxWidth()) {
                    Text(transfer?.merchant ?: "Shared expense", style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("To ${person?.displayName ?: "saved person"}", style = MaterialTheme.typography.bodyMedium)
                        transfer?.split?.participants?.firstOrNull { it.deviceId == item.recipientDeviceId }?.let {
                            Text(formatMinorAsRupees(it.amountMinor), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(when (item.status) {
                        "DELIVERED" -> "Delivered"
                        "NEEDS_REPAIR" -> "Restored from another device · delivery paused"
                        else -> item.lastError ?: "Queued for the next nearby connection"
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun PersonRow(person: SavedPerson, online: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)? = null) {
    PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
        PetuListRow(title = person.displayName, subtitle = if (online) "${person.profileName} · Nearby now" else "${person.profileName} · Offline · remembered",
            onClick = onClick, leading = { PetuAvatar(person.displayName, person.photoBase64) }, trailing = {
                if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove") }
                else Text("Save", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            })
    }
}
