package com.mrperfectlyfine.petu.core.sharing.ui

import com.mrperfectlyfine.petu.core.sharing.data.model.deviceLabel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.*
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyTransport
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects

@Composable
fun PeopleScreen(
    onNavigateBack: () -> Unit,
    onEditProfile: () -> Unit,
    viewModel: PeopleViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var canNotify by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var submittedEditorId by rememberSaveable { mutableStateOf<String?>(null) }
    var removingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showNfc by remember { mutableStateOf(false) }
    var showPairingHelp by rememberSaveable { mutableStateOf(false) }
    val savedPeople = state.people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
    val onlinePeople = if (state.profile.nearbyEnabled) {
        state.people.filter { state.routesFor(it).isNotEmpty() }.sortedBy { it.displayName.lowercase() }
    } else emptyList()
    val listedPeople = (savedPeople + onlinePeople).distinctBy { it.deviceId }

    CollectEffects(viewModel) { effect ->
        when (effect) {
            is PeopleEffect.PersonSaved -> {
                if (editingId == effect.deviceId && submittedEditorId == effect.deviceId) editingId = null
                if (submittedEditorId == effect.deviceId) submittedEditorId = null
            }
        }
    }

    fun dismissPersonEditor() {
        editingId = null
        submittedEditorId = null
    }

    fun openPersonEditor(deviceId: String) {
        if (state.busy) return
        submittedEditorId = null
        viewModel.onPersonEditorOpened()
        editingId = deviceId
    }

    if (state.profile.nearbyEnabled && showNfc) {
        NfcTapDialog(viewModel.nfcTap) { showNfc = false }
    }
    if (showPairingHelp) {
        AlertDialog(
            onDismissRequest = { showPairingHelp = false },
            title = { Text("Pair a Petu device") },
            text = {
                Text(
                    "1. Open People & sharing and turn Nearby sharing on on both phones.\n" +
                        "2. Use the same Wi-Fi or enable Bluetooth on both phones. For NFC, open Share by NFC on both phones.\n" +
                        "3. When the other person appears under Online nearby, tap them and save them.",
                )
            },
            confirmButton = { PetuActionButton(onClick = { showPairingHelp = false }) { Text("Got it") } },
        )
    }

    state.people.firstOrNull { it.deviceId == editingId }?.let { person ->
        var nickname by rememberSaveable(person.deviceId) { mutableStateOf(person.nickname) }
        AlertDialog(
            onDismissRequest = ::dismissPersonEditor,
            title = { Text(if (person.isSaved) "Edit saved person" else "Save person") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PetuAvatar(person.profileName, person.photoBase64)
                        Text(person.profileName, style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        nickname,
                        { nickname = it.filterNot(Char::isISOControl).take(40) },
                        label = { Text("Name on your device") },
                        placeholder = { Text("e.g. Alex's phone") },
                        singleLine = true,
                        enabled = !state.busy,
                        supportingText = { Text("This nickname is private to you.") },
                    )
                    if (!person.isSaved) {
                        Text(
                            "Saving this person approves their device for nearby sharing. Each app asks separately before sharing personal data. Make sure you recognize their profile.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                PetuActionButton(
                    enabled = !state.busy,
                    onClick = {
                        submittedEditorId = person.deviceId
                        viewModel.savePerson(person.deviceId, nickname, editing = person.isSaved)
                    }, style = PetuActionStyle.Primary) { Text(if (person.isSaved) "Save nickname" else "Save person") }
            },
            dismissButton = { PetuActionButton(onClick = ::dismissPersonEditor) { Text("Cancel") } },
        )
    }

    savedPeople.firstOrNull { it.deviceId == removingId }?.let { person ->
        AlertDialog(
            onDismissRequest = { removingId = null },
            title = { Text("Remove ${person.deviceLabel(listedPeople)}?") },
            text = {
                Text(
                    "Petu will forget this person and stop sharing with them. Your old transactions and settlements will stay in your history. " +
                        "Save the same device again to reconnect it to those records.",
                )
            },
            confirmButton = {
                PetuActionButton(
                    enabled = !state.busy,
                    onClick = {
                        viewModel.forgetPerson(person.deviceId)
                        removingId = null
                    },
                    style = PetuActionStyle.Destructive,
                ) { Text("Remove") }
            },
            dismissButton = { PetuActionButton(onClick = { removingId = null }) { Text("Cancel") } },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { PetuTopBar(title = "People & sharing", onNavigateBack = onNavigateBack) }
        if (state.profile.nearbyEnabled && !canNotify) {
            item {
                PetuOutlinedPillButton(
                    text = "Allow sharing notifications",
                    onClick = { notifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                )
            }
        }


        item {
            PetuOutlineCard(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditProfile),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PetuAvatar(state.profile.name, state.profile.photoBase64, size = 52.dp)
                    Text(
                        state.profile.name,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "Edit profile",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        item {
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Nearby sharing", style = MaterialTheme.typography.titleMedium)
                        Text(
                            state.status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        state.profile.nearbyEnabled,
                        onCheckedChange = { viewModel.toggleNearby(it) },
                        enabled = !state.busy,
                        modifier = Modifier.semantics { contentDescription = "Nearby sharing" },
                    )
                }
                Text(
                    "Nearby Petu users can see your profile while sharing is on. Saved people are available across Petu apps. You choose what to share in each app.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 10.dp),
                )
                PetuOutlinedPillButton(
                    text = "Pair a device",
                    onClick = { showPairingHelp = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        }

        if (state.profile.nearbyEnabled) {
            item {
                PeopleConnectionControls(
                    wifiStatus = state.wifi,
                    bluetooth = state.bluetooth,
                    recheckBluetooth = viewModel::recheckBluetooth,
                    refresh = viewModel::refreshNearby,
                    onNfcTap = { showNfc = true },
                )
            }
        }

        state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Online nearby", modifier = Modifier.weight(1f))
                if (state.profile.nearbyEnabled) {
                    FilledTonalIconButton(
                        onClick = viewModel::refreshNearby,
                        enabled = !state.busy,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Search for nearby people")
                    }
                }
            }
        }
        if (onlinePeople.isEmpty()) {
            item {
                Text(
                    if (state.profile.nearbyEnabled) "No one is online nearby." else "Turn on Nearby sharing to find people.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(onlinePeople, key = { "online:${it.deviceId}" }) { person ->
            PersonRow(
                person, state.routesFor(person), person.deviceLabel(listedPeople),
                onClick = { openPersonEditor(person.deviceId) },
            ) {
                if (person.isSaved) {
                    Text("Saved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    PetuActionButton(onClick = { openPersonEditor(person.deviceId) }) { Text("Save") }
                }
            }
        }

        item { SectionLabel("Saved people") }
        if (savedPeople.isEmpty()) {
            item {
                Text(
                    "No saved people yet. Save someone from Online nearby.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(savedPeople, key = { "saved:${it.deviceId}" }) { person ->
            val label = person.deviceLabel(listedPeople)
            PersonRow(
                person, state.routesFor(person), label,
                onClick = { openPersonEditor(person.deviceId) },
            ) {
                PetuEditDeleteActions(
                    itemName = label,
                    onEdit = { openPersonEditor(person.deviceId) },
                    onDelete = { removingId = person.deviceId },
                    deleteDescription = "Remove $label",
                )
            }
        }
    }
}

@Composable
private fun PersonRow(
    person: SavedPerson,
    routes: Set<NearbyTransport>,
    label: String,
    onClick: () -> Unit,
    actions: @Composable () -> Unit,
) {
    val status = routes.connectionLabel()
    val subtitle = if (person.displayName == person.profileName) status else "${person.profileName} · $status"
    PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
        PetuListRow(
            title = label,
            subtitle = subtitle,
            onClick = onClick,
            leading = { PetuAvatar(person.displayName, person.photoBase64) },
            trailing = actions,
        )
    }
}

private fun PeopleUiState.routesFor(person: SavedPerson): Set<NearbyTransport> =
    nearbyPeople[person.deviceId]?.takeIf { it.publicKey == person.publicKey }?.transports
        ?: recentNfcPeer?.takeIf { it.id == person.deviceId && it.publicKey == person.publicKey }?.transports.orEmpty()

private fun Set<NearbyTransport>.connectionLabel(): String = when {
    NearbyTransport.WIFI in this && NearbyTransport.BLUETOOTH in this -> "Nearby on Wi-Fi and Bluetooth"
    NearbyTransport.WIFI in this -> "Nearby on Wi-Fi"
    NearbyTransport.BLUETOOTH in this -> "Nearby on Bluetooth"
    NearbyTransport.NFC in this -> "Recently tapped by NFC"
    else -> "Offline"
}
