package com.example.petu.feature.finance.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.feature.finance.domain.ingestion.FinanceIngestWorker
import com.example.petu.feature.finance.domain.ingestion.notification.NotificationListenerAccess

/** Also the trigger fired right after SMS permission is granted, so a user doesn't wait for the periodic worker. */
private fun enqueueImmediateScan(context: Context) {
    WorkManager.getInstance(context).enqueueUniqueWork(
        "finance.ingest-scan.manual",
        ExistingWorkPolicy.KEEP,
        OneTimeWorkRequestBuilder<FinanceIngestWorker>().build(),
    )
}

private enum class ConsentAction { NOTIFICATION_ACCESS, SMS_SCAN }

@Composable
fun FinanceSourcesScreen(
    onNavigateBack: () -> Unit,
    viewModel: FinanceSourcesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    val context = LocalContext.current

    // NotificationListenerAccess has no in-app grant dialog - the user grants it via a
    // system settings screen and comes back, so this is re-checked on every resume
    // rather than routed through ViewModel state.
    var notificationAccessEnabled by remember { mutableStateOf(NotificationListenerAccess.isEnabled(context)) }
    var smsPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessEnabled = NotificationListenerAccess.isEnabled(context)
                smsPermissionGranted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        smsPermissionGranted = granted
        if (granted) enqueueImmediateScan(context)
    }

    // Which action "Allow" on the consent dialog should perform - null means the dialog is hidden.
    var pendingConsentAction by remember { mutableStateOf<ConsentAction?>(null) }
    pendingConsentAction?.let { action ->
        CaptureConsentDialog(
            includesSmsScan = uiState.smsScanAvailable,
            onAllow = {
                viewModel.onConsentGiven()
                pendingConsentAction = null
                when (action) {
                    ConsentAction.NOTIFICATION_ACCESS -> NotificationListenerAccess.openSettings(context)
                    ConsentAction.SMS_SCAN -> smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                }
            },
            onDismiss = { pendingConsentAction = null },
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PetuTopBar(title = "Sources", onNavigateBack = onNavigateBack)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(text = "Automatic capture")
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    PetuListRow(
                        title = "Notification access",
                        subtitle = if (notificationAccessEnabled) {
                            "Enabled - capturing bank/UPI notifications"
                        } else {
                            "Disabled - tap to enable"
                        },
                        onClick = {
                            if (notificationAccessEnabled || uiState.consentGiven) {
                                NotificationListenerAccess.openSettings(context)
                            } else {
                                pendingConsentAction = ConsentAction.NOTIFICATION_ACCESS
                            }
                        },
                    )
                    if (uiState.smsScanAvailable) {
                        PetuListDivider()
                        PetuListRow(
                            title = "SMS scan",
                            subtitle = if (smsPermissionGranted) {
                                "Periodically scans your SMS inbox for transactions"
                            } else {
                                "Disabled - tap to enable"
                            },
                            onClick = {
                                when {
                                    smsPermissionGranted -> enqueueImmediateScan(context)
                                    uiState.consentGiven -> smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                                    else -> pendingConsentAction = ConsentAction.SMS_SCAN
                                }
                            },
                            trailing = { Text(if (smsPermissionGranted) "Scan now" else "Enable") },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(text = "AI categorization")
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    PetuListRow(
                        title = "Allow online AI",
                        subtitle = if (uiState.onlineAiAllowed) {
                            "An unrecognized merchant may be sent to your selected online model"
                        } else {
                            "Off - an unrecognized merchant only uses your downloaded local model"
                        },
                        trailing = {
                            Switch(checked = uiState.onlineAiAllowed, onCheckedChange = viewModel::onOnlineAiAllowedChanged)
                        },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(text = "Data")
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    PetuListRow(
                        title = "Clear captured message history",
                        subtitle = "Removes the raw message audit trail - doesn't delete any transactions",
                        onClick = viewModel::onClearCapturedMessages,
                    )
                }
            }
        }
    }
}

/**
 * Shown once, before the user enables either automatic-capture mechanism for the
 * first time - explains what's read and where it's stored before handing off to the
 * system settings screen (notification access) or the runtime permission dialog (SMS).
 * Answering "Allow" persists [FinanceSourcesViewModel.onConsentGiven] so this doesn't
 * reappear on later taps.
 */
@Composable
private fun CaptureConsentDialog(
    includesSmsScan: Boolean,
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatically track transactions?") },
        text = {
            Text(
                "Spends can read transaction notifications from your bank/UPI apps" +
                    (if (includesSmsScan) " and scan your SMS inbox" else "") +
                    " to detect spending automatically. Messages are parsed on this device by default " +
                    "and never sent anywhere, unless you separately turn on online AI for categorizing " +
                    "unrecognized merchants (off by default - see \"AI categorization\" below). " +
                    "You can turn automatic capture off any time from this screen.",
            )
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
