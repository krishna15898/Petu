package com.example.petu.feature.finance.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    people: List<SavedPerson>,
    onlineIds: Set<String>,
    onDismiss: () -> Unit,
    onManagePeople: () -> Unit,
    onConfirm: (recipientIds: List<String>, percents: List<Int>?) -> Unit,
) {
    val saved = people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
    var selectedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var useCustom by remember { mutableStateOf(false) }
    var percentages by remember { mutableStateOf(mapOf(SELF_ID to "100")) }

    fun resetEqual(ids: List<String>) {
        val ordered = ids.sorted()
        val equal = equalSplitPercentages(ordered.size + 1)
        percentages = buildMap {
            put(SELF_ID, equal.first().toString())
            ordered.forEachIndexed { index, id -> put(id, equal[index + 1].toString()) }
        }
    }

    val selectedPeople = saved.filter { it.deviceId in selectedIds }.sortedBy { it.deviceId }
    val selfPercent = percentages[SELF_ID]?.toIntOrNull() ?: 0
    val peerPercents = selectedPeople.map { percentages[it.deviceId]?.toIntOrNull() ?: 0 }
    val total = selfPercent + peerPercents.sum()
    val customValid = selfPercent > 0 && peerPercents.all { it > 0 } && total == 100

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split expense") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Choose saved people. Equal split is the default; offline shares stay queued until both devices reconnect to the same Wi-Fi.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useCustom,
                        onClick = {
                            useCustom = false
                            resetEqual(selectedIds)
                        },
                        label = { Text("Equal") },
                    )
                    FilterChip(
                        selected = useCustom,
                        onClick = {
                            useCustom = true
                            resetEqual(selectedIds)
                        },
                        label = { Text("Custom %") },
                    )
                }

                PersonShareRow(
                    name = "You",
                    photo = null,
                    subtitle = "This device",
                    checked = true,
                    onCheckedChange = null,
                    percent = if (useCustom) percentages[SELF_ID].orEmpty() else null,
                    onPercentChanged = { value ->
                        percentages = percentages + (SELF_ID to value.filter(Char::isDigit).take(3))
                    },
                )

                if (saved.isEmpty()) {
                    Text(
                        "No saved people yet. Find someone nearby once and save a private nickname for them.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onManagePeople) { Text("Manage people") }
                } else {
                    saved.forEach { person ->
                        val checked = person.deviceId in selectedIds
                        PersonShareRow(
                            name = person.displayName,
                            photo = person.photoBase64,
                            subtitle = if (person.deviceId in onlineIds) "Nearby now" else "Offline · will queue",
                            checked = checked,
                            onCheckedChange = { newChecked ->
                                selectedIds = if (newChecked) {
                                    (selectedIds + person.deviceId).distinct()
                                } else {
                                    selectedIds - person.deviceId
                                }
                                resetEqual(selectedIds)
                            },
                            percent = if (useCustom && checked) percentages[person.deviceId].orEmpty() else null,
                            onPercentChanged = { value ->
                                percentages = percentages + (person.deviceId to value.filter(Char::isDigit).take(3))
                            },
                        )
                    }
                    TextButton(onClick = onManagePeople) { Text("Manage saved people") }
                }

                if (useCustom && selectedIds.isNotEmpty()) {
                    Text(
                        "Total: $total%",
                        color = if (total == 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    "The split is saved before delivery starts. Retries reuse the same transfer ID, so reconnecting does not duplicate a transaction.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedIds.isNotEmpty() && (!useCustom || customValid),
                onClick = {
                    val orderedIds = selectedPeople.map { it.deviceId }
                    val values = if (useCustom) listOf(selfPercent) + peerPercents else null
                    onConfirm(orderedIds, values)
                },
            ) {
                Text("Save split")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PersonShareRow(
    name: String,
    photo: String?,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    percent: String?,
    onPercentChanged: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        PetuAvatar(name = name, photoBase64 = photo, size = 36.dp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked && percent != null) {
            OutlinedTextField(
                value = percent,
                onValueChange = onPercentChanged,
                suffix = { Text("%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.widthIn(min = 86.dp, max = 104.dp),
            )
        }
    }
}
