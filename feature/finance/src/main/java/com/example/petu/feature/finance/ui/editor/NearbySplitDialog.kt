package com.example.petu.feature.finance.ui.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.domain.split.equalSplitPercentages

private const val SELF_ID = "__self__"

@Composable
fun NearbySplitDialog(
    people: List<SavedPerson>, onlineIds: Set<String>, onDismiss: () -> Unit,
    onManagePeople: () -> Unit, onConfirm: (recipientIds: List<String>, percents: List<Int>?) -> Unit,
) {
    val saved = people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var custom by remember { mutableStateOf(false) }
    var percentages by remember { mutableStateOf(mapOf(SELF_ID to "100")) }
    fun reset(ids: Set<String>) {
        val ordered = ids.sorted()
        val equal = equalSplitPercentages(ordered.size + 1)
        percentages = mapOf(SELF_ID to equal.first().toString()) + ordered.mapIndexed { index, id -> id to equal[index + 1].toString() }
    }
    LaunchedEffect(saved.map { it.deviceId }) {
        val available = selectedIds.intersect(saved.map { it.deviceId }.toSet())
        if (available != selectedIds) { selectedIds = available; reset(available) }
    }
    val ordered = saved.filter { it.deviceId in selectedIds }.sortedBy { it.deviceId }
    val self = percentages[SELF_ID]?.toIntOrNull() ?: 0
    val peers = ordered.map { percentages[it.deviceId]?.toIntOrNull() ?: 0 }
    val total = self + peers.sum()
    val valid = ordered.isNotEmpty() && ordered.size <= 7 && (!custom || (self in 1..100 && peers.all { it in 1..100 } && total == 100))
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Split expense") }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Select saved people. Equal shares are calculated to the last paise. Offline shares wait for the next Wi-Fi connection.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!custom, onClick = { custom = false }, label = { Text("Equally") })
                FilterChip(custom, onClick = { custom = true; reset(selectedIds) }, label = { Text("Custom %") })
            }
            ShareRow("You", null, "This device", true, null, if (custom) percentages[SELF_ID].orEmpty() else null,
                onPercentage = { percentages = percentages + (SELF_ID to it) })
            if (saved.isEmpty()) Text("No saved people yet. Open People to find someone nearby and save each other first.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            saved.forEach { person ->
                val selected = person.deviceId in selectedIds
                ShareRow(person.displayName, person.photoBase64, if (person.deviceId in onlineIds) "Nearby now" else "Offline · will queue", selected,
                    onSelect = { checked ->
                        if (!checked || selectedIds.size < 7) {
                            selectedIds = if (checked) selectedIds + person.deviceId else selectedIds - person.deviceId
                            reset(selectedIds)
                        }
                    }, percentage = if (custom && selected) percentages[person.deviceId].orEmpty() else null,
                    onPercentage = { percentages = percentages + (person.deviceId to it) })
            }
            TextButton(onClick = onManagePeople) { Text("Manage saved people") }
            if (custom && ordered.isNotEmpty()) Text("Total: $total%", color = if (total == 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            Text("Saving sends the participant names/photos, shares and original transaction message to the selected people. " +
                "Your private note and personal nicknames stay on this device. No money is transferred.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { TextButton(enabled = valid, onClick = { onConfirm(ordered.map { it.deviceId }, if (custom) listOf(self) + peers else null) }) { Text("Save split") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun ShareRow(name: String, photo: String?, subtitle: String, selected: Boolean, onSelect: ((Boolean) -> Unit)?,
    percentage: String?, onPercentage: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(selected, onCheckedChange = onSelect)
        PetuAvatar(name, photo, size = 32.dp)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (percentage != null) OutlinedTextField(percentage, { value -> onPercentage(value.filter(Char::isDigit).take(3)) },
            suffix = { Text("%") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(90.dp))
    }
}
