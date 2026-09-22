package com.example.petu.feature.finance.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.feature.finance.domain.ingestion.notification.NotificationListenerAccess

@Composable
fun FinanceSourcesScreen(
    onNavigateBack: () -> Unit,
    viewModel: FinanceSourcesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // NotificationListenerAccess has no in-app grant dialog - the user grants it via a
    // system settings screen and comes back, so this is re-checked on every resume
    // rather than routed through ViewModel state.
    var notificationAccessEnabled by remember { mutableStateOf(NotificationListenerAccess.isEnabled(context)) }
    var analysisNotificationsEnabled by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val analysisNotificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> analysisNotificationsEnabled = granted }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessEnabled = NotificationListenerAccess.isEnabled(context)
                analysisNotificationsEnabled =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(notificationAccessEnabled) {
        viewModel.onNotificationAccessStateChanged(notificationAccessEnabled)
    }

    var showConsentDialog by remember { mutableStateOf(false) }
    if (showConsentDialog) {
        CaptureConsentDialog(
            onAllow = {
                viewModel.onConsentGiven()
                showConsentDialog = false
                NotificationListenerAccess.openSettings(context)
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
                        subtitle = when {
                            notificationAccessEnabled -> "Enabled - capturing bank/UPI notifications"
                            uiState.consentGiven ->
                                "Disabled in Android settings - tap to re-enable. Your consent is remembered."
                            else -> "Disabled - tap to enable"
                        },
                        onClick = {
                            if (notificationAccessEnabled || uiState.consentGiven) {
                                NotificationListenerAccess.openSettings(context)
                            } else {
                                showConsentDialog = true
                            }
                        },
                    )
                    PetuListRow(
                        title = "Analysis notifications",
                        subtitle = if (analysisNotificationsEnabled) {
                            "Enabled - notify when slow local transaction analysis finishes"
                        } else {
                            "Optional - tap to get completion notifications"
                        },
                        onClick = {
                            if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !analysisNotificationsEnabled
                            ) {
                                analysisNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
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
                        subtitle = "Deletes the raw notification/message text kept for de-duplication only - " +
                            "transactions, and their own saved message text, aren't touched. A message " +
                            "captured again afterward may be re-processed, since its de-dup record is gone.",
                        onClick = viewModel::onClearCapturedMessages,
                    )
                }
            }
        }
    }
}

/**
 * Shown once, before the user enables notification-based capture for the first time -
 * explains what's read and where it's stored before handing off to the system settings
 * screen. Answering "Allow" persists [FinanceSourcesViewModel.onConsentGiven] so this
 * doesn't reappear on later taps.
 */
@Composable
private fun CaptureConsentDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatically track transactions?") },
        text = {
            Text(
                "Spends can read transaction notifications from your bank/UPI apps to detect " +
                    "spending automatically. Transaction text is processed on this device. " +
                    "When local AI is available, slower title/category enrichment can continue " +
                    "in the background; finance transaction text is never sent to an online AI provider. " +
                    "You can turn automatic capture off any time from this screen.",
            )
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
