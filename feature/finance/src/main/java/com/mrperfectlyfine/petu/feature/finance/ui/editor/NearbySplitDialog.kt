package com.mrperfectlyfine.petu.feature.finance.ui.editor

import com.mrperfectlyfine.petu.core.sharing.data.model.deviceLabel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.PetuAvatar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitInfo
import com.mrperfectlyfine.petu.feature.finance.domain.split.equalSplitAmounts
import com.mrperfectlyfine.petu.feature.finance.domain.split.equalSplitPercentages

private const val SELF_ID = "__self__"

private enum class SplitMode { EQUAL, PERCENT, AMOUNT }

@Composable
private fun SplitModeSelector(
    mode: SplitMode,
    onSelect: (SplitMode) -> Unit,
    options: List<SplitMode> = listOf(SplitMode.EQUAL, SplitMode.AMOUNT, SplitMode.PERCENT),
) {
    fun label(value: SplitMode) = when (value) {
        SplitMode.EQUAL -> "Equally"
        SplitMode.AMOUNT -> "Custom amounts"
        SplitMode.PERCENT -> "Percentages"
    }

    PetuSelectField(label = "Split by", value = label(mode), modifier = Modifier.fillMaxWidth()) { close ->
        options.forEach { option ->
            PetuSelectOption(
                text = label(option),
                selected = option == mode,
                onClick = { onSelect(option); close() },
            )
        }
    }
}

@Composable
fun NearbySplitDialog(
    people: List<SavedPerson>,
    onlineIds: Set<String>,
    totalAmountMinor: Long,
    onDismiss: () -> Unit,
    onManagePeople: () -> Unit,
    onConfirm: (recipientIds: List<String>, percents: List<Int>?, amountsMinor: List<Long>?) -> Unit,
) {
    val saved = people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var mode by remember { mutableStateOf(SplitMode.EQUAL) }
    var percentages by remember { mutableStateOf(mapOf(SELF_ID to "100")) }
    var amountTexts by remember(totalAmountMinor) {
        mutableStateOf(mapOf(SELF_ID to formatSplitAmountMinor(totalAmountMinor)))
    }

    fun reset(ids: Set<String>) {
        val orderedIds = saved.filter { it.deviceId in ids }.map { it.deviceId }
        val participantIds = listOf(SELF_ID) + orderedIds
        val equalPercents = equalSplitPercentages(participantIds.size)
        percentages = participantIds.zip(equalPercents.map(Int::toString)).toMap()

        val equalAmounts = if (participantIds.size >= 2) {
            equalSplitAmounts(totalAmountMinor, participantIds.size)
        } else {
            listOf(totalAmountMinor)
        }
        amountTexts = participantIds.zip(equalAmounts.map(::formatSplitAmountMinor)).toMap()
    }

    LaunchedEffect(saved.map { it.deviceId }, totalAmountMinor) {
        val available = selectedIds.intersect(saved.map { it.deviceId }.toSet())
        if (available != selectedIds) selectedIds = available
        reset(available)
    }

    val ordered = saved.filter { it.deviceId in selectedIds }
    val participantIds = listOf(SELF_ID) + ordered.map { it.deviceId }

    val selfPercent = percentages[SELF_ID]?.toIntOrNull() ?: 0
    val peerPercents = ordered.map { percentages[it.deviceId]?.toIntOrNull() ?: 0 }
    val percentTotal = selfPercent + peerPercents.sum()

    val customAmounts = splitEditorAmounts(totalAmountMinor, List(participantIds.size) { true }, participantIds.map { amountTexts[it].orEmpty() })
    val remainingAmount = customAmounts?.lastOrNull()

    val valid = when (mode) {
        SplitMode.EQUAL -> ordered.isNotEmpty() && totalAmountMinor > 0
        SplitMode.PERCENT ->
            ordered.isNotEmpty() &&
                participantIds.all { percentages[it]?.toIntOrNull() != null } &&
                selfPercent in 0..100 &&
                peerPercents.all { it in 0..100 } &&
                percentTotal == 100
        SplitMode.AMOUNT ->
            ordered.isNotEmpty() &&
                customAmounts?.size == participantIds.size &&
                customAmounts.all { it >= 0 } &&
                customAmounts.sum() == totalAmountMinor
    } && ordered.size <= 7

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split expense") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Choose saved people to split with. Pending shares send when both devices are nearby and connected.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                SplitModeSelector(mode = mode, onSelect = { selected ->
                    mode = selected
                    if (selected != SplitMode.EQUAL) reset(selectedIds)
                })

                val selfIsAuto = mode == SplitMode.AMOUNT && participantIds.lastOrNull() == SELF_ID
                ShareRow(
                    name = "You",
                    photo = null,
                    subtitle = "This device",
                    selected = true,
                    onSelect = null,
                    percentage = if (mode == SplitMode.PERCENT) percentages[SELF_ID].orEmpty() else null,
                    onPercentage = { percentages = percentages + (SELF_ID to it) },
                    amount = if (mode == SplitMode.AMOUNT) {
                        if (selfIsAuto) remainingAmount?.takeIf { it >= 0 }?.let(::formatSplitAmountMinor).orEmpty()
                        else amountTexts[SELF_ID].orEmpty()
                    } else {
                        null
                    },
                    amountReadOnly = selfIsAuto,
                    amountError = mode == SplitMode.AMOUNT && selfIsAuto && remainingAmount != null && remainingAmount < 0,
                    onAmount = { amountTexts = amountTexts + (SELF_ID to it) },
                )

                if (saved.isEmpty()) {
                    Text(
                        "No saved people yet. Open People & sharing to pair with someone first.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                saved.forEach { person ->
                    val selected = person.deviceId in selectedIds
                    val isAutoAmount =
                        mode == SplitMode.AMOUNT &&
                            selected &&
                            participantIds.lastOrNull() == person.deviceId
                    ShareRow(
                        name = person.deviceLabel(people),
                        photo = person.photoBase64,
                        subtitle = if (person.deviceId in onlineIds) "Nearby now" else "Offline · will send later",
                        selected = selected,
                        onSelect = { checked ->
                            if (!checked || selectedIds.size < 7) {
                                val next = if (checked) selectedIds + person.deviceId else selectedIds - person.deviceId
                                selectedIds = next
                                reset(next)
                            }
                        },
                        percentage = if (mode == SplitMode.PERCENT && selected) {
                            percentages[person.deviceId].orEmpty()
                        } else {
                            null
                        },
                        onPercentage = { percentages = percentages + (person.deviceId to it) },
                        amount = if (mode == SplitMode.AMOUNT && selected) {
                            if (isAutoAmount) remainingAmount?.takeIf { it >= 0 }?.let(::formatSplitAmountMinor).orEmpty()
                            else amountTexts[person.deviceId].orEmpty()
                        } else {
                            null
                        },
                        amountReadOnly = isAutoAmount,
                        amountError = isAutoAmount && remainingAmount != null && remainingAmount < 0,
                        onAmount = { amountTexts = amountTexts + (person.deviceId to it) },
                    )
                }

                PetuActionButton(onClick = onManagePeople) { Text("Manage saved people") }

                when {
                    mode == SplitMode.PERCENT && ordered.isNotEmpty() -> {
                        Text(
                            "Total: $percentTotal%",
                            color = if (percentTotal == 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    mode == SplitMode.AMOUNT && ordered.isNotEmpty() -> {
                        val message = if (remainingAmount != null && remainingAmount >= 0) {
                            "Last share auto-fills to ₹${formatSplitAmountMinor(remainingAmount)} · total ₹${formatSplitAmountMinor(totalAmountMinor)}"
                        } else {
                            "Shares must add up to the original total."
                        }
                        Text(
                            message,
                            color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Text(
                    "Selected people will see the split details and original transaction message. Your note and saved nicknames stay private. Petu does not transfer money.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            PetuActionButton(
                enabled = valid,
                onClick = {
                    onConfirm(
                        ordered.map { it.deviceId },
                        if (mode == SplitMode.PERCENT) listOf(selfPercent) + peerPercents else null,
                        if (mode == SplitMode.AMOUNT) customAmounts else null,
                    )
                }, style = PetuActionStyle.Primary) { Text("Save split") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ShareRow(
    name: String,
    photo: String?,
    subtitle: String,
    selected: Boolean,
    onSelect: ((Boolean) -> Unit)?,
    percentage: String? = null,
    onPercentage: (String) -> Unit = {},
    amount: String? = null,
    amountReadOnly: Boolean = false,
    amountError: Boolean = false,
    onAmount: (String) -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Checkbox(selected, onCheckedChange = onSelect,
                    modifier = Modifier.semantics { contentDescription = "Include $name in split" })
            }
            PetuAvatar(name, photo, size = 32.dp)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (percentage != null) {
            OutlinedTextField(
                value = percentage,
                onValueChange = { value -> onPercentage(value.filter(Char::isDigit).take(3)) },
                suffix = { Text("%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Percentage") },
            )
        } else if (amount != null) {
            OutlinedTextField(
                value = amount,
                onValueChange = { value ->
                    val next = value.take(24)
                    if (next.isEmpty() || Regex("[0-9]*(?:\\.[0-9]{0,2})?").matches(next)) {
                        onAmount(next)
                    }
                },
                prefix = { Text("₹") },
                readOnly = amountReadOnly,
                isError = amountError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Amount") },
            )
        }
    }
}

@Composable
fun EditSplitDialog(
    split: SplitInfo,
    people: List<SavedPerson> = emptyList(),
    onManagePeople: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (percents: List<Int>?, amountsMinor: List<Long>?, includedIds: Set<String>, participantIds: List<String>) -> Unit,
) {
    val candidates = remember(split.groupId, split.revision) {
        split.participants + people.filter { it.isSaved && it.deviceId != split.senderDeviceId && split.participants.none { p -> p.deviceId == it.deviceId } }
            .sortedBy { it.displayName.lowercase() }.map { com.mrperfectlyfine.petu.feature.finance.domain.split.SplitPerson(it.deviceId, it.profileName, it.photoBase64, 0, included = false) }
    }
    val initialPercents = remember(split.groupId, split.revision, candidates.map { it.deviceId }) {
        split.allocationPercents?.let { it + List(candidates.size - split.participants.size) { 0 } } ?: splitEditorInitialPercents(candidates.map { it.amountMinor }, split.originalAmountMinor)
    }
    val initialAmounts = remember(split.groupId, split.revision, candidates.map { it.deviceId }) { candidates.map { it.amountMinor } }
    val initialIncluded = remember(split.groupId, split.revision, candidates.map { it.deviceId }) { candidates.map { it.included && it.amountMinor > 0 } }
    var included by remember(split.groupId, split.revision, candidates.map { it.deviceId }) { mutableStateOf(initialIncluded) }
    var mode by remember(split.groupId, split.revision, candidates.map { it.deviceId }) {
        mutableStateOf(if (split.allocationPercents == null) SplitMode.AMOUNT else SplitMode.PERCENT)
    }
    var percentValues by remember(split.groupId, split.revision, candidates.map { it.deviceId }) { mutableStateOf(initialPercents.map(Int::toString)) }
    var amountValues by remember(split.groupId, split.revision, candidates.map { it.deviceId }) { mutableStateOf(initialAmounts.map(::formatSplitAmountMinor)) }

    fun select(index: Int, checked: Boolean) {
        if (checked && index != 0 && included.drop(1).count { it } >= 7) return
        included = included.toMutableList().also { it[index] = checked }
        val indices = included.indices.filter { included[it] }
        if (indices.isEmpty()) return
        val percents = equalSplitPercentages(indices.size)
        val amounts = if (indices.size == 1) listOf(split.originalAmountMinor)
            else equalSplitAmounts(split.originalAmountMinor, indices.size)
        percentValues = included.indices.map { i -> indices.indexOf(i).takeIf { it >= 0 }?.let { percents[it].toString() } ?: "0" }
        amountValues = included.indices.map { i -> formatSplitAmountMinor(indices.indexOf(i).takeIf { it >= 0 }?.let { amounts[it] } ?: 0L) }
    }

    val parsedPercents = splitEditorPercents(included, percentValues)
    val parsedAmounts = splitEditorAmounts(split.originalAmountMinor, included, amountValues)
    val lastIncluded = included.indexOfLast { it }
    val changed = included != initialIncluded || when (mode) {
        SplitMode.PERCENT -> split.allocationPercents == null || parsedPercents != initialPercents
        SplitMode.AMOUNT -> parsedAmounts != initialAmounts || split.allocationPercents != null
        SplitMode.EQUAL -> false
    }
    val valid = when (mode) {
        SplitMode.PERCENT -> parsedPercents != null
        SplitMode.AMOUNT -> parsedAmounts != null
        SplitMode.EQUAL -> false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit split") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Uncheck anyone to remove them, or enter a zero share. The last amount fills automatically.", style = MaterialTheme.typography.bodyMedium)
                SplitModeSelector(mode = mode, onSelect = { mode = it }, options = listOf(SplitMode.AMOUNT, SplitMode.PERCENT))
                candidates.forEachIndexed { index, person ->
                    val isLast = index == lastIncluded
                    ShareRow(
                        name = people.firstOrNull { it.deviceId == person.deviceId }?.deviceLabel(people) ?: person.name,
                        photo = person.photoBase64,
                        subtitle = if (!included[index]) "Not in split" else if (index == 0) "You" else "Shared participant",
                        selected = included[index],
                        onSelect = { select(index, it) },
                        percentage = if (mode == SplitMode.PERCENT && included[index]) percentValues[index] else null,
                        onPercentage = { next -> percentValues = percentValues.toMutableList().also { it[index] = next } },
                        amount = if (mode == SplitMode.AMOUNT && included[index]) {
                            if (isLast) parsedAmounts?.get(index)?.let(::formatSplitAmountMinor).orEmpty() else amountValues[index]
                        } else null,
                        amountReadOnly = mode == SplitMode.AMOUNT && isLast,
                        amountError = mode == SplitMode.AMOUNT && isLast && parsedAmounts == null,
                        onAmount = { next -> amountValues = amountValues.toMutableList().also { it[index] = next } },
                    )
                }
                PetuActionButton(onClick = onManagePeople) { Text("Manage people") }
                Text(
                    when {
                        included.drop(1).count { it } > 7 -> "Choose up to seven other people."
                        included.none { it } -> "Select at least one person."
                        mode == SplitMode.PERCENT -> "Total: ${included.indices.sumOf { if (included[it]) percentValues[it].toIntOrNull() ?: 0 else 0 }}%"
                        parsedAmounts != null -> "Last share ₹${formatSplitAmountMinor(parsedAmounts[lastIncluded])} · total ₹${formatSplitAmountMinor(split.originalAmountMinor)}"
                        else -> "Shares must add up to the original total."
                    },
                    color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            PetuActionButton(
                enabled = valid && changed && included.drop(1).count { it } <= 7,
                onClick = {
                    onConfirm(
                        if (mode == SplitMode.PERCENT) parsedPercents else null,
                        if (mode == SplitMode.AMOUNT) parsedAmounts else null,
                        candidates.filterIndexed { index, _ -> included[index] }.map { it.deviceId }.toSet(),
                        candidates.map { it.deviceId },
                    )
                }, style = PetuActionStyle.Primary,
            ) { Text("Save split") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
