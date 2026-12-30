package com.mrperfectlyfine.petu.core.sharing.ui

import com.mrperfectlyfine.petu.core.sharing.data.model.deviceLabel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LifecycleResumeEffect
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
import com.mrperfectlyfine.petu.core.sharing.domain.BluetoothAvailability
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyTransport
import com.mrperfectlyfine.petu.core.sharing.domain.nearbyBluetoothPermissions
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
    val activity = LocalActivity.current
    var askedForBluetooth by rememberSaveable { mutableStateOf(false) }
    var bluetoothActionError by rememberSaveable { mutableStateOf<String?>(null) }
    val bluetoothPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        askedForBluetooth = true
        viewModel.recheckBluetooth()
    }
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.recheckBluetooth()
    }
    LifecycleResumeEffect(Unit) {
        viewModel.recheckBluetooth()
        onPauseOrDispose {}
    }
    fun openBluetoothSetting(intent: Intent) {
        bluetoothActionError = null
        try {
            enableBluetooth.launch(intent)
        } catch (_: ActivityNotFoundException) {
            bluetoothActionError = "Couldn't open settings. Open your phone's Settings to make this change."
        } catch (_: SecurityException) {
            viewModel.recheckBluetooth()
            bluetoothActionError = "Couldn't open settings. Check Petu's permissions in your phone's Settings."
        }
    }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var submittedEditorId by rememberSaveable { mutableStateOf<String?>(null) }
    var removingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSharingConsent by rememberSaveable { mutableStateOf(false) }
    var showNfc by remember { mutableStateOf(false) }
    var showPairingHelp by rememberSaveable { mutableStateOf(false) }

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
    if (showSharingConsent) {
        AlertDialog(
            onDismissRequest = { showSharingConsent = false },
            title = { Text("Enable nearby sharing?") },
            text = {
                Text(
                    "Nearby Petu users can see your profile over Wi-Fi or Bluetooth while sharing is on. " +
                        "NFC is available when you open Share by NFC. Save only people you recognize. You can turn sharing off anytime.",
                )
            },
            confirmButton = {
                PetuActionButton(onClick = {
                    showSharingConsent = false
                    viewModel.toggleNearby(true)
                    if (Build.VERSION.SDK_INT >= 33 && !canNotify) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Enable sharing") }
            },
            dismissButton = { PetuActionButton(onClick = { showSharingConsent = false }) { Text("Not now") } },
        )
    }

    if (showPairingHelp) {
        AlertDialog(
            onDismissRequest = { showPairingHelp = false },
            title = { Text("Pair a Petu device") },
            text = {
                Text(
                    "1. Open People & sharing and turn Nearby sharing on on both phones.\n" +
                        "2. Connect to the same Wi-Fi, allow Bluetooth access, or choose Share by NFC on both phones.\n" +
                        "3. When the other person appears under Seen nearby, tap them and save them.",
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
                    Text(
                        "Saving this person approves their device for nearby sharing. Each app asks separately before sharing personal data. Make sure you recognize their profile.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                PetuActionButton(
                    enabled = !state.busy,
                    onClick = {
                        submittedEditorId = person.deviceId
                        viewModel.savePerson(person.deviceId, nickname)
                    }, style = PetuActionStyle.Primary) { Text("Save person") }
            },
            dismissButton = { PetuActionButton(onClick = ::dismissPersonEditor) { Text("Cancel") } },
        )
    }

    state.people.firstOrNull { it.deviceId == removingId }?.let { person ->
        AlertDialog(
            onDismissRequest = { removingId = null },
            title = { Text("Remove ${person.deviceLabel(state.people)}?") },
            text = { Text("You can pair with this person again later.") },
            confirmButton = {
                PetuActionButton(onClick = {
                    viewModel.forgetPerson(person.deviceId)
                    removingId = null
                }, style = PetuActionStyle.Destructive) { Text("Remove") }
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
                        onCheckedChange = { enabled ->
                            if (enabled) showSharingConsent = true else viewModel.toggleNearby(false)
                        },
                        enabled = !state.busy,
                        modifier = Modifier.semantics { contentDescription = "Nearby sharing" },
                    )
                }
                Text(
                    "Connect on the same Wi-Fi, over Bluetooth, or by tapping with NFC. Saved people are available across Petu apps. You choose what to share in each app.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 10.dp),
                )
                PetuOutlinedPillButton(
                    text = "Pair a device",
                    onClick = { showPairingHelp = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (state.profile.nearbyEnabled) {
                    PetuOutlinedPillButton(
                        text = "Share by NFC",
                        onClick = { showNfc = true },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }

        if (state.profile.nearbyEnabled) {
            item {
                PetuOutlineCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Connections", style = MaterialTheme.typography.titleMedium)
                        Text(state.wifi, style = MaterialTheme.typography.bodyMedium)
                        Text(state.bluetooth.summary(), style = MaterialTheme.typography.bodyMedium)
                        when (state.bluetooth) {
                            BluetoothAvailability.PERMISSION_REQUIRED -> {
                                val needsSettings = askedForBluetooth && activity != null &&
                                    nearbyBluetoothPermissions.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
                                PetuOutlinedPillButton(
                                    text = when {
                                        needsSettings -> "Open Petu permissions"
                                        Build.VERSION.SDK_INT < 31 -> "Allow location for Bluetooth search"
                                        else -> "Allow Bluetooth access"
                                    },
                                    onClick = {
                                        bluetoothActionError = null
                                        if (needsSettings) {
                                            openBluetoothSetting(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)))
                                        } else bluetoothPermissions.launch(nearbyBluetoothPermissions)
                                    },
                                )
                            }
                            BluetoothAvailability.OFF -> PetuOutlinedPillButton(
                                text = "Turn on Bluetooth",
                                onClick = { openBluetoothSetting(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                            )
                            BluetoothAvailability.LOCATION_OFF -> PetuOutlinedPillButton(
                                text = "Open location settings",
                                onClick = { openBluetoothSetting(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                            )
                            BluetoothAvailability.FAILED -> PetuOutlinedPillButton(
                                text = "Search again",
                                onClick = viewModel::refreshNearby,
                            )
                            else -> Unit
                        }
                        bluetoothActionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Saved people", modifier = Modifier.weight(1f))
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
        val saved = state.people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
        if (saved.isEmpty()) {
            item {
                Text(
                    "No saved people yet. Tap Pair a device to connect with someone nearby.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(saved, key = { "saved:${it.deviceId}" }) { person ->
            PersonRow(
                person,
                state.routesFor(person), label = person.deviceLabel(state.people),
                onClick = { openPersonEditor(person.deviceId) },
                onRemove = { removingId = person.deviceId },
            )
        }

        val seen = state.people.filterNot { it.isSaved }
        if (seen.isNotEmpty()) {
            item { SectionLabel("Seen nearby") }
            items(seen, key = { "seen:${it.deviceId}" }) { person ->
                PersonRow(person, state.routesFor(person), label = person.deviceLabel(state.people), onClick = { openPersonEditor(person.deviceId) })
            }
        }
    }
}

@Composable
private fun PersonRow(person: SavedPerson, routes: Set<NearbyTransport>, label: String, onClick: () -> Unit, onRemove: (() -> Unit)? = null) {
    PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
        PetuListRow(
            title = label,
            subtitle = "${person.profileName} · ${routes.connectionLabel()}",
            onClick = onClick,
            leading = { PetuAvatar(person.displayName, person.photoBase64) },
            trailing = {
                Box(Modifier.padding(start = 12.dp)) {
                    if (onRemove != null) PetuActionButton(onClick = onRemove, style = PetuActionStyle.Destructive) { Text("Remove") }
                    else PetuActionButton(onClick = onClick) { Text("Save") }
                }
            },
        )
    }
}

private fun PeopleUiState.routesFor(person: SavedPerson): Set<NearbyTransport> =
    nearbyPeople[person.deviceId]?.takeIf { it.publicKey == person.publicKey }?.transports.orEmpty()

private fun Set<NearbyTransport>.connectionLabel(): String = when {
    size == 2 -> "Nearby on Wi-Fi and Bluetooth"
    NearbyTransport.WIFI in this -> "Nearby on Wi-Fi"
    NearbyTransport.BLUETOOTH in this -> "Nearby on Bluetooth"
    else -> "Offline"
}

private fun BluetoothAvailability.summary(): String = when (this) {
    BluetoothAvailability.PAUSED -> "Bluetooth paused"
    BluetoothAvailability.UNSUPPORTED -> "Bluetooth sharing unavailable on this device"
    BluetoothAvailability.PERMISSION_REQUIRED -> "Bluetooth needs permission to find nearby people"
    BluetoothAvailability.OFF -> "Bluetooth is off"
    BluetoothAvailability.LOCATION_OFF -> "Bluetooth search needs location turned on on this Android version"
    BluetoothAvailability.STARTING -> "Starting Bluetooth search…"
    BluetoothAvailability.READY -> "Bluetooth available · visible to nearby Petu users"
    BluetoothAvailability.FAILED -> "Bluetooth search failed"
}
