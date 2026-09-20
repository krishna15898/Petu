package com.example.petu.feature.investments.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.feature.investments.domain.ingestion.notification.InvestmentsNotificationListenerAccess

@Composable
fun InvestmentsSourcesScreen(
    onNavigateBack: () -> Unit,
    viewModel: InvestmentsSourcesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Own listener, own settings entry (ADR-010) - re-checked on every resume the same
    // way Spends' equivalent screen does, since granting happens in system settings.
    var notificationAccessEnabled by remember { mutableStateOf(InvestmentsNotificationListenerAccess.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessEnabled = InvestmentsNotificationListenerAccess.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showConsentDialog by remember { mutableStateOf(false) }
    if (showConsentDialog) {
        CaptureConsentDialog(
            onAllow = {
                viewModel.onConsentGiven()
                showConsentDialog = false
                InvestmentsNotificationListenerAccess.openSettings(context)
            },
            onDismiss = { showConsentDialog = false },
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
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
                            "Enabled - capturing bank/broker/mutual fund notifications"
                        } else {
                            "Disabled - tap to enable"
                        },
                        onClick = {
                            if (notificationAccessEnabled || uiState.consentGiven) {
                                InvestmentsNotificationListenerAccess.openSettings(context)
                            } else {
                                showConsentDialog = true
                            }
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
                        subtitle = "Removes the raw message audit trail - doesn't change any instruments or liabilities",
                        onClick = viewModel::onClearCapturedMessages,
                    )
                }
            }
        }
    }
}

/**
 * Own consent copy (ADR-010) - deliberately never mentions an AI model, unlike
 * Spends' equivalent dialog: v1 ingestion here is fully deterministic (fixed regex
 * templates only), so there's no categorization step that could route text off-device.
 */
@Composable
private fun CaptureConsentDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatically track balances and purchases?") },
        text = {
            Text(
                "Net Worth can read balance and purchase notifications from your bank, broker, and " +
                    "mutual fund apps to update your net worth automatically. Everything is parsed on " +
                    "this device using fixed rules - no AI model is involved, and nothing is ever sent " +
                    "off the device. You can turn automatic capture off any time from this screen.",
            )
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
