package com.mrperfectlyfine.petu.ui.profile

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.*
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects

@Composable
fun ProfileScreen(
    onNavigateBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
    firstRun: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BackHandler(enabled = firstRun) { if (!state.busy) onNavigateBack() }
    CollectEffects(viewModel) { if (it == ProfileEffect.Saved) onNavigateBack() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(viewModel::choosePhoto) }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PetuTopBar(title = "Your profile", onNavigateBack = {
            if (!firstRun || !state.busy) onNavigateBack()
        })
        if (firstRun) {
            Text("Add a name and an optional photo so people can recognize you when you split a spend or share period information with a partner.")
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PetuAvatar(state.nameDraft, state.photoDraft, size = 96.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PetuActionButton(onClick = { picker.launch("image/*") }, enabled = !state.busy) {
                    Text(if (state.photoDraft == null) "Add photo" else "Change photo")
                }
                if (state.photoDraft != null) PetuActionButton(onClick = viewModel::removePhoto, enabled = !state.busy, style = PetuActionStyle.Destructive) { Text("Remove") }
            }
            Text(
                "Shown to people you share with.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = state.nameDraft,
            onValueChange = viewModel::onNameChanged,
            label = { Text(if (firstRun) "Name" else "Username") },
            supportingText = { Text("${state.nameDraft.length}/40") },
            singleLine = true,
            enabled = state.loaded && !state.busy,
            modifier = Modifier.fillMaxWidth(),
        )

        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val canSave = state.loaded && !state.busy && state.nameDraft.isNotBlank() && state.hasChanges
        Box(Modifier.fillMaxWidth()) {
            PetuPillButton(
                text = if (state.busy) "Saving…" else "Save profile",
                onClick = viewModel::save,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.loaded && !state.busy && state.nameDraft.isNotBlank() && !state.hasChanges) {
                // Keep the button visually disabled while still explaining a tap on the
                // no-op state, as requested by the profile UX.
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(onClick = viewModel::save)
                        .semantics {
                            contentDescription = "Save profile"
                            stateDescription = "No changes to save"
                            role = Role.Button
                        },
                )
            }
        }
        if (firstRun) {
            PetuOutlinedPillButton(
                text = "Not now",
                onClick = onNavigateBack,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
