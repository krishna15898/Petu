package com.mrperfectlyfine.petu.feature.period.ui.sharing

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton

/** Hosted by the app shell so invitations can be answered from any screen. */
@Composable
fun PeriodInvitationPrompt(
    openFromNotification: Boolean,
    viewModel: PeriodPartnerViewModel = hiltViewModel(),
) {
    val pending by viewModel.invitation.collectAsStateWithLifecycle(initialValue = null)
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dismissedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(openFromNotification) {
        if (openFromNotification) dismissedId = null
    }
    val invitation = pending?.takeUnless { it.linkId == dismissedId } ?: return
    AlertDialog(
        onDismissRequest = {
            if (!state.busy) {
                dismissedId = invitation.linkId
                viewModel.clearActionError()
            }
        },
        title = { Text("Period sharing invitation") },
        text = {
            val name = state.people.firstOrNull { it.deviceId == invitation.peerDeviceId }?.displayName ?: invitation.peerName
            Text(state.actionError ?: "$name invited you to view their period history. Your own history stays private.",
                color = if (state.actionError == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
        },
        confirmButton = {
            PetuPillButton(text = "Accept", enabled = !state.busy, onClick = { viewModel.answerInvitation(invitation.linkId, true) })
        },
        dismissButton = {
            PetuOutlinedPillButton(text = "Decline", enabled = !state.busy, onClick = { viewModel.answerInvitation(invitation.linkId, false) })
        },
    )
}
