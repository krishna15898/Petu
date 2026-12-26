package com.mrperfectlyfine.petu.feature.finance.ui.settings

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationListenerAccess

@Composable
fun FinanceSourcesScreen(
    onNavigateBack: () -> Unit,
    onViewCapturedNotifications: () -> Unit = {},
    onViewTrackedApps: () -> Unit = {},
    onViewCategories: () -> Unit = {},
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
                onViewTrackedApps = onViewTrackedApps,
                onViewCategories = onViewCategories,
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
    onViewTrackedApps: () -> Unit = {},
    onViewCategories: () -> Unit = {},
    onViewAccounts: () -> Unit = {},
    onManagePeople: () -> Unit = {},
    onViewAnalysisRules: () -> Unit = {},
    showPeopleShortcut: Boolean = true,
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

    var showConsentDialog by remember { mutableStateOf(false) }
    if (showConsentDialog) {
        CaptureConsentDialog(
            onAllow = {
                viewModel.onConsentGiven {
                    showConsentDialog = false
                    openCaptureSettings()
                }
            },
            onDismiss = { showConsentDialog = false },
        )
    }

    PetuOutlineCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        PetuListRow(
            title = "Notification access",
            subtitle = when {
                !uiState.consentGiven && notificationAccessEnabled -> "Paused - review all-app capture to continue"
                notificationAccessEnabled -> "Enabled - capturing app notifications locally"
                uiState.consentGiven ->
                    "Disabled in Android settings - tap to re-enable. Your consent is remembered."
                else -> "Disabled - tap to enable"
            },
            onClick = {
                if (!uiState.consentGiven) {
                    showConsentDialog = true
                } else if (notificationAccessEnabled) {
                    NotificationListenerAccess.openSettings(context)
                } else {
                    openCaptureSettings()
                }
            },
        )
        PetuListDivider()
        PetuListRow(
            title = "Tracked apps",
            subtitle = "Choose which apps can create spends automatically.",
            onClick = onViewTrackedApps,
        )
        PetuListDivider()
        PetuListRow(
            title = "Captured notifications",
            subtitle = "Keeps the last 30 days, including messages from deleted transactions. Saved transactions keep a separate copy of their source message.",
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
            title = "Spend categories",
            subtitle = "Add, edit or remove categories in the transaction picker.",
            onClick = onViewCategories,
        )
        PetuListDivider()
        PetuListRow(
            title = "Accounts",
            subtitle = "View and rename detected bank and card accounts.",
            onClick = onViewAccounts,
        )
        if (showPeopleShortcut) {
            PetuListDivider()
            PetuListRow(
                title = "People & sharing",
                subtitle = "Manage people and nearby sharing across Petu apps.",
                onClick = onManagePeople,
            )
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
        title = { Text("Capture app notifications?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { Text(
                "Petu can read all app notifications. History stays on your device and in encrypted backups. " +
                    "Local AI keeps processing on-device; online AI sends transaction text to your selected provider. Foreign-currency spends also request Frankfurter exchange rates online using only the currency pair and date, not the amount or notification text.",
            ) }
        },
        confirmButton = { PetuActionButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Not now") } },
    )
}
