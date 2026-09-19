package com.example.petu.feature.finance.ui.sharing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.feature.finance.data.model.SavedPerson

@Composable
fun FinancePeopleScreen(
    onNavigateBack: () -> Unit,
    onEditProfile: () -> Unit,
    viewModel: PeopleViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var editing by remember { mutableStateOf<SavedPerson?>(null) }
    var removing by remember { mutableStateOf<SavedPerson?>(null) }

    editing?.let { person ->
        var nickname by remember(person.deviceId) { mutableStateOf(person.nickname) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (person.isSaved) "Edit saved person" else "Save person") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PetuAvatar(person.displayName, person.photoBase64)
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(person.profileName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${person.deviceId.take(8)}…${person.deviceId.takeLast(4)}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { nickname = it.filterNot(Char::isISOControl).take(40) },
                        label = { Text("Name on your device") },
                        placeholder = { Text("e.g. Rahul's iPhone") },
                        supportingText = { Text("This nickname is private to you.") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.savePerson(person.deviceId, nickname)
                        editing = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    removing?.let { person ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${person.displayName}?") },
            text = { Text("Transaction history stays intact. You can save this person again when they are seen nearby.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.forgetPerson(person.deviceId)
                        removing = null
                    },
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PetuTopBar(title = "People & sharing", onNavigateBack = onNavigateBack)

        PetuOutlineCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onEditProfile)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PetuAvatar(state.profile.name, state.profile.photoBase64, size = 52.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(state.profile.name, style = MaterialTheme.typography.titleLarge)
                    Text("Your profile · tap to edit", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Nearby sharing", style = MaterialTheme.typography.titleMedium)
                    Text(state.status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = state.profile.nearbyEnabled,
                    onCheckedChange = viewModel::toggleNearby,
                    enabled = !state.busy,
                )
            }
            Text(
                "Saved people can be selected while offline. Queued shares retry automatically when both Petu apps are on the same Wi-Fi.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        SectionLabel(text = "Saved people")
        val saved = state.people.filter { it.isSaved }
        if (saved.isEmpty()) {
            Text(
                "No saved people yet. Enable nearby sharing on both devices and keep Petu open briefly so they can see each other.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                saved.forEachIndexed { index, person ->
                    PersonRow(
                        person = person,
                        online = person.deviceId in state.onlineIds,
                        onClick = { editing = person },
                        onRemove = { removing = person },
                    )
                    if (index != saved.lastIndex) PetuListDivider()
                }
            }
        }

        val seen = state.people.filterNot { it.isSaved }
        if (seen.isNotEmpty()) {
            SectionLabel(text = "Seen nearby")
            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                seen.forEachIndexed { index, person ->
                    PetuListRow(
                        title = person.profileName,
                        subtitle = if (person.deviceId in state.onlineIds) "Nearby now · tap to save" else "Seen before · tap to save",
                        onClick = { editing = person },
                        leading = { PetuAvatar(person.profileName, person.photoBase64) },
                        trailing = { Text("Save", color = MaterialTheme.colorScheme.primary) },
                    )
                    if (index != seen.lastIndex) PetuListDivider()
                }
            }
        }

        val pending = state.outbox.filter { it.status == "PENDING" }
        if (pending.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionLabel(text = "Queued shares")
                TextButton(onClick = viewModel::retry, enabled = !state.busy) { Text("Retry") }
            }
            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                pending.take(20).forEach { item ->
                    val person = state.people.firstOrNull { it.deviceId == item.recipientDeviceId }
                    Text(
                        "To ${person?.displayName ?: "saved person"}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        item.lastError ?: "Waiting for the next same-Wi-Fi connection",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonRow(
    person: SavedPerson,
    online: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    PetuListRow(
        title = person.displayName,
        subtitle = if (online) "${person.profileName} · Nearby now" else "${person.profileName} · Offline · remembered",
        onClick = onClick,
        leading = { PetuAvatar(person.displayName, person.photoBase64) },
        trailing = { TextButton(onClick = onRemove) { Text("Remove") } },
    )
}
