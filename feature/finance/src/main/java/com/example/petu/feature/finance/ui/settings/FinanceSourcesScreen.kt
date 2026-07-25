package com.example.petu.feature.finance.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
                        onClick = { NotificationListenerAccess.openSettings(context) },
                    )
                    if (uiState.smsScanAvailable) {
                        PetuListDivider()
                        PetuListRow(
                            title = "SMS scan",
                            subtitle = "Periodically scans your SMS inbox for transactions",
                            onClick = {
                                WorkManager.getInstance(context).enqueueUniqueWork(
                                    "finance.ingest-scan.manual",
                                    ExistingWorkPolicy.KEEP,
                                    OneTimeWorkRequestBuilder<FinanceIngestWorker>().build(),
                                )
                            },
                            trailing = { Text("Scan now") },
                        )
                    }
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
