package com.mrperfectlyfine.petu.core.sharing.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.sharing.domain.BluetoothAvailability
import com.mrperfectlyfine.petu.core.sharing.domain.nearbyBluetoothPermissions

@Composable
internal fun PeopleConnectionControls(
    wifiStatus: String,
    bluetooth: BluetoothAvailability,
    recheckBluetooth: () -> Unit,
    refresh: () -> Unit,
    onNfcTap: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val wifi = remember(context) { context.applicationContext.getSystemService(WifiManager::class.java) }
    val nfc = remember(context) { NfcAdapter.getDefaultAdapter(context) }
    val bluetoothAdapter = remember(context) { context.getSystemService(BluetoothManager::class.java)?.adapter }
    var wifiEnabled by remember { mutableStateOf(wifi?.isWifiEnabled == true) }
    var nfcEnabled by remember { mutableStateOf(nfc?.isEnabled == true) }
    var ssid by remember { mutableStateOf<String?>(null) }
    var hasPreciseLocation by remember { mutableStateOf(false) }
    var locationEnabled by remember { mutableStateOf(false) }
    var askedForLocation by rememberSaveable { mutableStateOf(false) }
    var askedForBluetooth by rememberSaveable { mutableStateOf(false) }
    var settingsError by rememberSaveable { mutableStateOf<String?>(null) }

    fun updateRadios() {
        wifiEnabled = wifi?.isWifiEnabled == true
        nfcEnabled = nfc?.isEnabled == true
        hasPreciseLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        locationEnabled = context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
        ssid = if (wifiEnabled && hasPreciseLocation && locationEnabled) wifi?.connectedName() else null
    }

    fun openSettings(intent: Intent) {
        settingsError = null
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            settingsError = "Couldn't open settings. You can make this change in your phone's Settings."
        } catch (_: SecurityException) {
            settingsError = "Couldn't open settings. You can make this change in your phone's Settings."
        }
    }

    val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    fun changeBluetooth(enabled: Boolean) {
        if (bluetoothAdapter?.changeEnabled(enabled) != true) {
            openSettings(Intent(if (enabled) BluetoothAdapter.ACTION_REQUEST_ENABLE else Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    val bluetoothPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        askedForBluetooth = true
        recheckBluetooth()
        if (nearbyBluetoothPermissions.all { grants[it] == true }) changeBluetooth(true)
    }
    val wifiNamePermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        askedForLocation = true
        updateRadios()
    }

    LifecycleResumeEffect(wifi, nfc) {
        recheckBluetooth()
        updateRadios()
        onPauseOrDispose {}
    }
    DisposableEffect(context, wifi, nfc) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = updateRadios()
        }
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
            addAction(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
            addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        updateRadios()
        onDispose { context.unregisterReceiver(receiver) }
    }

    PetuOutlineCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Connections", style = MaterialTheme.typography.titleMedium)
            ConnectionSwitch("Wi-Fi", ssid ?: if (wifi == null) "Unavailable" else wifiStatus, wifiEnabled, wifi != null) {
                openSettings(Intent(Settings.ACTION_WIFI_SETTINGS))
            }
            if (wifiEnabled && ssid == null && !hasPreciseLocation) {
                PetuOutlinedPillButton("Allow location to see network name", onClick = {
                    if (askedForLocation && activity != null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
                    ) {
                        openSettings(appSettings)
                    } else {
                        wifiNamePermissions.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    }
                })
            } else if (wifiEnabled && hasPreciseLocation && !locationEnabled) {
                PetuOutlinedPillButton("Enable location to see network name", onClick = {
                    openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                })
            }

            val bluetoothEnabled = bluetooth in setOf(
                BluetoothAvailability.LOCATION_OFF, BluetoothAvailability.STARTING,
                BluetoothAvailability.READY, BluetoothAvailability.FAILED,
            )
            ConnectionSwitch("Bluetooth", bluetooth.description(), bluetoothEnabled, bluetooth != BluetoothAvailability.UNSUPPORTED) { enabled ->
                when (bluetooth) {
                    BluetoothAvailability.PERMISSION_REQUIRED -> {
                        val needsSettings = askedForBluetooth && activity != null &&
                            nearbyBluetoothPermissions.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
                        if (needsSettings) openSettings(appSettings) else bluetoothPermissions.launch(nearbyBluetoothPermissions)
                    }
                    else -> changeBluetooth(enabled)
                }
            }
            when (bluetooth) {
                BluetoothAvailability.LOCATION_OFF -> PetuOutlinedPillButton("Open location settings", onClick = {
                    openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                })
                BluetoothAvailability.FAILED -> PetuOutlinedPillButton("Search again", onClick = refresh)
                else -> Unit
            }

            val nfcStatus = when {
                nfc == null -> "Unavailable"
                nfcEnabled -> "On · share by tapping phones"
                else -> "Off"
            }
            ConnectionSwitch("NFC", nfcStatus, nfcEnabled, nfc != null) {
                openSettings(Intent(Settings.ACTION_NFC_SETTINGS))
            }
            if (nfcEnabled) {
                PetuOutlinedPillButton("Share by NFC", onClick = onNfcTap, modifier = Modifier.fillMaxWidth())
            }
            settingsError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun ConnectionSwitch(
    label: String,
    details: String,
    checked: Boolean,
    available: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange, enabled = available, modifier = Modifier.semantics { contentDescription = label })
    }
}

@Suppress("DEPRECATION")
private fun WifiManager.connectedName(): String? = try {
    connectionInfo.ssid?.takeUnless { it == WifiManager.UNKNOWN_SSID }?.removeSurrounding("\"")?.takeIf(String::isNotBlank)
} catch (_: SecurityException) {
    null
}

@Suppress("DEPRECATION")
@SuppressLint("MissingPermission") // The Bluetooth row checks or requests the Android-version-specific permissions.
private fun BluetoothAdapter.changeEnabled(enabled: Boolean): Boolean = try {
    isEnabled == enabled || (Build.VERSION.SDK_INT < 33 && if (enabled) enable() else disable())
} catch (_: SecurityException) {
    false
}

private fun BluetoothAvailability.description(): String = when (this) {
    BluetoothAvailability.PAUSED -> "Paused"
    BluetoothAvailability.UNSUPPORTED -> "Unavailable"
    BluetoothAvailability.PERMISSION_REQUIRED -> "Petu needs Bluetooth access"
    BluetoothAvailability.OFF -> "Off"
    BluetoothAvailability.LOCATION_OFF -> "Turn on location to find nearby people"
    BluetoothAvailability.STARTING -> "Starting search…"
    BluetoothAvailability.READY -> "On · visible to nearby Petu users"
    BluetoothAvailability.FAILED -> "Search failed"
}
