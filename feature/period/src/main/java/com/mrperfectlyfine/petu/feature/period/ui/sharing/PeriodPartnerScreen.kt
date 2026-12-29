package com.mrperfectlyfine.petu.feature.period.ui.sharing

import com.mrperfectlyfine.petu.core.sharing.data.model.deviceLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerLink
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodSharedRecord
import com.mrperfectlyfine.petu.feature.period.domain.sharing.periodPartnerJson
import com.mrperfectlyfine.petu.feature.period.ui.history.formatCycleHistoryDate
import com.mrperfectlyfine.petu.feature.period.ui.symptom.displayLabel

@Composable
fun PeriodPartnerScreen(
    onNavigateBack: () -> Unit,
    onNavigateToPeople: () -> Unit,
    viewModel: PeriodPartnerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val localDay by viewModel.localDay.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PetuTopBar(title = "Partner sharing", onNavigateBack = onNavigateBack)
        Text("Invite one partner to receive your period dates, symptoms and notes. After they accept, you choose when to start sharing.", style = MaterialTheme.typography.bodyMedium)
        Text(state.nearbyStatus, style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        PetuOutlinedPillButton(text = "People and Sharing", onClick = onNavigateToPeople)
        if (state.waitingForApproval) {
            Text("Both people need to save and approve each other in People and Sharing. With both apps updated, your invitation or pending change continues automatically after approval when you're nearby. You can also send it now after approval.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
            PetuOutlinedPillButton(text = "Send now", onClick = viewModel::retry, enabled = !state.busy)
        }
        state.actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.failure?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            PetuOutlinedPillButton(text = "Retry", onClick = viewModel::retry, enabled = !state.busy)
        }
        if (state.previousRemovalPending) {
            Text("A previous connection still has a removal waiting to sync.", style = MaterialTheme.typography.bodySmall)
        }
        if (state.removalPending) {
            Text("Removing your shared history when you reconnect nearby. The partner's offline copy remains until removal reaches them.", style = MaterialTheme.typography.bodySmall)
        } else if (state.pending && state.failure == null) {
            Text("Your changes will sync when you're nearby.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        }
        if ((state.pending || state.previousRemovalPending || state.removalPending) &&
            !state.waitingForApproval && state.failure == null) {
            PetuOutlinedPillButton(text = "Send now", onClick = viewModel::retry, enabled = !state.busy)
        }
        val link = state.active
        if (!state.loaded) {
            Text("Loading partner sharing…", color = PetuInkMuted)
        } else if (link == null) {
            SectionLabel("Invite a saved person")
            if (state.people.isEmpty()) Text("Save and approve a person in People and Sharing first.", color = PetuInkMuted)
            state.people.forEach { person ->
                PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(person.deviceLabel(state.people), style = MaterialTheme.typography.titleMedium)
                        PetuPillButton(text = "Invite", onClick = { viewModel.invite(person.deviceId) }, enabled = !state.busy && person.publicKey != null)
                    }
                }
            }
        } else {
            Text(state.people.firstOrNull { it.deviceId == link.peerDeviceId }?.deviceLabel(state.people) ?: link.peerName, style = MaterialTheme.typography.titleLarge)
            if (!state.trusted) Text("Connection needs approval. Reconnect in People and Sharing. A changed or restored device needs a new invitation.", color = MaterialTheme.colorScheme.error)
            when (link.status) {
                PeriodPartnerLink.INCOMING -> {
                    Text("This person invited you to view their period history. Accepting keeps your own history private.")
                    PetuPillButton(text = "Accept invitation", onClick = viewModel::accept, enabled = !state.busy && state.trusted)
                    PetuOutlinedPillButton(text = "Decline", onClick = viewModel::decline, enabled = !state.busy)
                }
                PeriodPartnerLink.OUTGOING -> Text("Waiting for your partner to accept. Your own history is not shared yet.")
                PeriodPartnerLink.ACCEPTED -> {
                    if (state.canShareHistory) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Share my saved history", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(checked = link.localSharing, onCheckedChange = viewModel::setSharing, enabled = !state.busy && (state.trusted || link.localSharing))
                        }
                        Text("Turning this on shares your saved dates, symptoms and notes, then future changes. Turning it off removes your history from your partner’s phone when you reconnect nearby.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
                    } else {
                        Text(if (link.remoteSharing) "Your partner is sharing their history with you." else "No shared history has reached this device yet.")
                    }
                }
                else -> Text("End this connection, then send a new invitation to share again.")
            }
            PetuOutlinedPillButton(text = if (link.status == PeriodPartnerLink.OUTGOING) "Cancel invitation" else "End partner connection", onClick = viewModel::end, enabled = !state.busy)
            Text(
                if (link.status == PeriodPartnerLink.DISCONNECTED) "Ending removes the restored partner history from this device. Ask your partner to end their old connection too."
                else "Ending removes received partner history on this device immediately and sends removal to your partner when you're nearby.",
                style = MaterialTheme.typography.bodySmall, color = PetuInkMuted,
            )
            if (state.records.isNotEmpty()) {
                SectionLabel("Partner history")
                Text("These are your partner's records. Your own calendar and estimates stay separate.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
                val records = state.records.mapNotNull { it.contentJson?.let { value -> periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), value) } }
                    .sortedByDescending { record -> when (record) { is PeriodSharedRecord.Cycle -> record.startDate; is PeriodSharedRecord.Symptoms -> record.date } }
                PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    records.forEachIndexed { index, record ->
                        when (record) {
                            is PeriodSharedRecord.Cycle -> PetuListRow(
                                title = "${formatCycleHistoryDate(record.startDate, localDay.date.year)} – ${record.endDate?.let { formatCycleHistoryDate(it, localDay.date.year) } ?: "end not logged"}",
                                subtitle = "Period",
                            )
                            is PeriodSharedRecord.Symptoms -> PetuListRow(
                                title = formatCycleHistoryDate(record.date, localDay.date.year),
                                subtitle = (listOf(record.tags.joinToString { it.displayLabel() }) + listOfNotNull(record.note) + record.additionalNotes).joinToString("\n"),
                            )
                        }
                        if (index < records.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}
