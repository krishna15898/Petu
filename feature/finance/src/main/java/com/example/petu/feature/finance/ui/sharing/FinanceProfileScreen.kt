package com.example.petu.feature.finance.ui.sharing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.ui.mvi.CollectEffects

@Composable
fun FinanceProfileScreen(
    onNavigateBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEffects(viewModel) { if (it == ProfileEffect.Saved) onNavigateBack() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(viewModel::choosePhoto)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PetuTopBar(title = "Your profile", onNavigateBack = onNavigateBack)

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PetuAvatar(state.nameDraft, state.photoDraft, size = 96.dp)
            Row {
                TextButton(onClick = { picker.launch("image/*") }, enabled = !state.busy) {
                    Text(if (state.photoDraft == null) "Add photo" else "Change photo")
                }
                if (state.photoDraft != null) {
                    TextButton(onClick = viewModel::removePhoto, enabled = !state.busy) { Text("Remove") }
                }
            }
            Text(
                "Used to identify you on shared expenses. No account or sign-in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = state.nameDraft,
            onValueChange = viewModel::onNameChanged,
            label = { Text("Username") },
            supportingText = { Text("${state.nameDraft.length}/40") },
            singleLine = true,
            enabled = state.loaded && !state.busy,
            modifier = Modifier.fillMaxWidth(),
        )

        PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Nearby sharing", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Find saved people and deliver queued splits on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.nearbyDraft,
                    onCheckedChange = viewModel::onNearbyChanged,
                    enabled = !state.busy,
                )
            }
        }

        if (state.profile.deviceId.isNotBlank()) {
            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                Text("This Petu installation", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${state.profile.deviceId.take(8)}…${state.profile.deviceId.takeLast(4)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    "This random installation ID—not your phone model or MAC address—is how saved people stay recognizable when IP addresses change.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        PetuPillButton(
            text = if (state.busy) "Saving…" else "Save profile",
            onClick = viewModel::save,
            enabled = state.loaded && !state.busy && state.nameDraft.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
