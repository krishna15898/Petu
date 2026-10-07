package com.example.petu.feature.finance.ui.settings

import com.example.petu.core.designsystem.components.PetuActionButton

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.feature.finance.domain.ingestion.notification.NotificationListenerAccess

@Composable
fun FinanceSourcesScreen(
    onNavigateBack: () -> Unit,
    onViewCapturedNotifications: () -> Unit = {},
    onViewAccounts: () -> Unit = {},
    onManagePeople: () -> Unit = {},
    onViewAnalysisRules: () -> Unit = {},
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Spends settings", onNavigateBack = onNavigateBack)
            Spacer(Modifier.height(18.dp))
            FinanceSettingsContent(
                onViewCapturedNotifications = onViewCapturedNotifications,
                onViewAccounts = onViewAccounts,
                onManagePeople = onManagePeople,
                onViewAnalysisRules = onViewAnalysisRules,
            )
        }
    }
}

@Composable
fun FinanceSettingsContent(
    onViewCapturedNotifications: () -> Unit = {},
    onViewAccounts: () -> Unit = {},
    onManagePeople: () -> Unit = {},
    onViewAnalysisRules: () -> Unit = {},
    viewModel: FinanceSourcesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val completionPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        NotificationListenerAccess.openSettings(context)
    }
    fun openCaptureSettings() {
        val needsPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            completionPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            NotificationListenerAccess.openSettings(context)
        }
    }

    var notificationAccessEnabled by remember { mutableStateOf(NotificationListenerAccess.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessEnabled = NotificationListenerAccess.isEnabled(context)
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
                openCaptureSettings()
            },
            onDismiss = { showConsentDialog = false },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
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
                        if (notificationAccessEnabled) {
                            NotificationListenerAccess.openSettings(context)
                        } else if (uiState.consentGiven) {
                            openCaptureSettings()
                        } else {
                            showConsentDialog = true
                        }
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel(text = "Spends data")
            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                PetuListRow(
                    title = "Captured notifications",
                    subtitle = "Review captured messages and manually track anything Petu skipped.",
                    onClick = onViewCapturedNotifications,
                )
                PetuListDivider()
                PetuListRow(
                    title = "Analysis Rules",
                    subtitle = "Review remembered corrections and edit their AI prompts.",
                    onClick = onViewAnalysisRules,
                )
                PetuListDivider()
                PetuListRow(
                    title = "Accounts",
                    subtitle = "View and rename detected bank and card accounts.",
                    onClick = onViewAccounts,
                )
                PetuListDivider()
                PetuListRow(
                    title = "People & sharing",
                    subtitle = "Profile, saved people and nearby expense sharing.",
                    onClick = onManagePeople,
                )
            }
        }
    }
}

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
                    "spending automatically. Petu uses your selected AI model for title and category " +
                    "enrichment. If you select an online model, relevant transaction text is sent to " +
                    "that provider; select a downloaded local model to keep AI processing on-device. " +
                    "Analysis may finish in the background. Allow notifications if you " +
                    "want a completion alert. You can turn automatic capture off any time from this screen.",
            )
        },
        confirmButton = { PetuActionButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Not now") } },
    )
}
